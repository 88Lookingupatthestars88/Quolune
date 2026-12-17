package com.pagefold.reader.play

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.widget.RemoteViews
import android.os.IBinder
import android.os.PowerManager
import com.pagefold.reader.App
import com.pagefold.reader.Main
import com.pagefold.reader.R
import com.pagefold.reader.book.Block
import com.pagefold.reader.book.Cadence
import com.pagefold.reader.book.Line
import com.pagefold.reader.book.Reading
import com.pagefold.reader.book.Sentence
import com.pagefold.reader.book.Sentences
import com.pagefold.reader.book.blockAt
import com.pagefold.reader.book.blocksOf
import com.pagefold.reader.book.lineAt
import com.pagefold.reader.book.lineEnd
import com.pagefold.reader.book.lineStart
import com.pagefold.reader.book.spanOf
import com.pagefold.reader.field.Caps
import com.pagefold.reader.field.Settings
import com.pagefold.reader.voice.Clip
import com.pagefold.reader.voice.Join
import com.pagefold.reader.voice.Mark
import com.pagefold.reader.voice.Synth
import com.pagefold.reader.voice.Voice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** 一本书的朗读源。整本的句子不进内存，要哪章给哪章。 */
class Feed(
    val book: String,
    /** 书架上那一本的 id。通知点回来时靠它认领是哪一本。 */
    val id: String = "",
    val count: Int,
    val titleOf: (Int) -> String,
    val linesOf: suspend (Int) -> List<Line>,
    /** 已经读到内存里的那一章的行表。切页按句界对齐时用，没有就 null。 */
    val linesNow: ((Int) -> List<Line>?)? = null,
    /** 这本书的念速 ×100。0 = 由调用方给的 settings.rate 决定。 */
    var rate: Int = 0,
    /** 念到哪儿了：章号、这一章里的第几个字。 */
    val onPos: ((chapter: Int, offset: Int) -> Unit)? = null,
)

/** 播放状态。UI 只读这一个对象。 */
data class PlayState(
    val playing: Boolean = false,
    val loading: Boolean = false,
    val index: Int = 0,
    val total: Int = 0,
    val title: String = "",
    val current: String = "",
    val error: String? = null,
    val chapter: Int = 0,
    /** 当前这句在本章正文里的字符区间。界面拿去高亮。 */
    val srcStart: Int = -1,
    val srcEnd: Int = -1,
    /** 睡眠定时还剩几秒。0 = 没开。 */
    val sleepLeft: Int = 0,
    /** 这一轮念的是哪本书。界面拿它认领高亮，念别人的书就别在自己身上画。 */
    val book: String = "",
    /** 这一场的念速。界面与通知都照这个显示，100 = 原速。 */
    val rate: Int = 100,
)

/** 朗读播放器。边播边攒：正在放第 i 块，后台按「先备多少字」在合成后面的块。 */
class BookPlayer : Service() {

    companion object {
        /** 组里还只有一块时，最多等下一块这么久。 */
        private const val JOIN_WAIT = 220L

        /** 起播切出来的短块最多这么多字。一句到两三句，一两秒就能合成好。 */
        private const val OPEN_CHARS = 140

        /** 一次最多拼几句成一条播。 */
        private const val GROUP = 6

        /** 同一副音色接着念时补的那一点空。 */
        private const val BREATH = 50L

        const val CH = "reading"
        const val NID = 4711
        const val ACTION_STOP = "com.pagefold.reader.STOP"
        const val ACTION_TOGGLE = "com.pagefold.reader.TOGGLE"
        /* 这两条走的是「句」，名字里的 CH 是早先叫法的残留，别按字面读。 */
        const val ACTION_NEXT = "com.pagefold.reader.NEXT_CH"
        const val ACTION_PREV = "com.pagefold.reader.PREV_CH"
        const val ACTION_CH_NEXT = "com.pagefold.reader.CH_NEXT"
        const val ACTION_CH_PREV = "com.pagefold.reader.CH_PREV"
        const val ACTION_RATE = "com.pagefold.reader.RATE"

        /** 通知上那几档念速。与书里那张选速纸同一套，100 = 原速。 */
        private val RATES = Caps.SPEEDS

        const val EXTRA_RATE = "rate"
        const val EXTRA_STOP = "stop"

        val state = MutableStateFlow(PlayState())
        val flow: StateFlow<PlayState> get() = state

        @Volatile
        var holder: BookPlayer? = null
            private set

        /** 这一场停在哪。[src] 是章内字数偏移，跟 [PlayState.srcStart] 同一把尺子。 */
        data class Seat(val id: String, val chapter: Int, val src: Int)

        /**
         * 最后一次停下的位置。服务散了、状态清了，这一格还在：
         * 界面按播放时先问它，问不到才退回书架存档。
         */
        @Volatile
        var seat: Seat? = null
            private set

        fun forgetSeat() {
            seat = null
        }

        /** 整本读完或停下时回调。 */
        var onChapterEnd: (() -> Unit)? = null

        /** 换章时回调，参数是整本书里的章号。 */
        var onChapter: ((Int) -> Unit)? = null

        var onProgress: ((index: Int, line: String) -> Unit)? = null

        /** 从界面往播放器塞一句话。没有 Service 实例时也能用。 */
        fun say(msg: String) {
            state.value = state.value.copy(error = msg)
        }

        /** 清掉错误条那句话。不清，回这一页会重贴。 */
        fun forget() {
            val cur = state.value
            if (cur.error != null) state.value = cur.copy(error = null)
        }

        fun start(ctx: Context) {
            val i = Intent(ctx, BookPlayer::class.java)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        private var pending: ((BookPlayer) -> Unit)? = null

        fun run(ctx: Context, block: (BookPlayer) -> Unit) {
            val h = holder
            if (h != null) { block(h); return }
            pending = block
            start(ctx)
        }

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, BookPlayer::class.java).setAction(ACTION_STOP))
        }

        /** 界面上的「不听了」：连通知一起收掉。没有实例也要把状态清干净。 */
        fun quit() {
            val h = holder
            if (h != null) h.finish() else state.value = PlayState()
        }

        /** 手上这一场念的是哪本书。空串 = 没有这一场。 */
        private fun currentId(): String = holder?.feed?.id.orEmpty()

        /**
         * 这一场是不是这本书。
         *
         * 用书 id 比，不用书名：同名两本、改过名的书，按书名比会认错，
         * 界面就会去认领别人的高亮。
         */
        fun owns(id: String): Boolean =
            id.isNotEmpty() && currentId() == id && state.value.book.isNotEmpty()

        /**
         * 这一场是不是这本书，且真的有东西可放。
         *
         * 比 [owns] 严一层：服务被系统回收又起来时，状态还在、`feed` 是空的，
         * 那时调 `resumeNow()` 什么也不会发生，界面就停在书页上一动不动。
         */
        fun holds(id: String): Boolean =
            id.isNotEmpty() && currentId() == id && state.value.total > 0
    }

    private val job = SupervisorJob()

    /** 兜住合成线程里没接的异常。 */
    private val guard = CoroutineExceptionHandler { _, e ->
        /* 取消不是崩溃。换书、换章、点停止都会 cancel 掉这一场，正在 await 的地方会抛 CancellationException。 */
        if (e is CancellationException) return@CoroutineExceptionHandler
        val stack = android.util.Log.getStackTraceString(e)
        runCatching { File(filesDir, "last-crash-player.txt").writeText(stack) }
        state.value = state.value.copy(
            playing = false, loading = false,
            error = "念到一半断了：" + (e.message ?: e.javaClass.simpleName),
        )
    }

    private val scope = CoroutineScope(job + Dispatchers.Main.immediate + guard)
    private var player: MediaPlayer? = null

    /** 下一块提前 prepare 好的那个播放器。放完当前这一块直接 start，中间那一截就不等。 */
    private class Warm(val index: Int, val path: String, val mp: MediaPlayer)
    private var warm: Warm? = null

    /** 跳转按一下记一格，按完立刻往前走，不等章读回来。 */
    private val seekLock = Mutex()
    private var seekStep = 0

    /** 当前该从第几个字往下念。跳转的基准是它，不是界面上的高亮。 */
    @Volatile private var cursor = -1

    /** 本场要跳到本章第几句。−1 = 不跳。 */
    @Volatile private var jumpTo = -1
    @Volatile private var jumpCh = -1

    /** 正在放的那一组块：块本身、它在章块表里的下标、拼接后的份数边界（没拼则为空）。跳转在这里面找落点。 */
    @Volatile private var nowBlocks: List<Block> = emptyList()
    @Volatile private var nowIdx: List<Int> = emptyList()
    @Volatile private var nowMarks: List<Long> = emptyList()

    /** 手上这一组每块的句表，没切过的块为 null。 */
    @Volatile private var nowSegs: List<List<Synth.Seg>?> = emptyList()

    /** 跳转一次加一。块里的高亮靠它把基线清掉，往回跳才画得回去。 */
    @Volatile private var hlEpoch = 0

    /** 刚 seek 到这一成处。没落到之前，进度回调读到的是旧位置，别拿它画高亮。 */
    @Volatile private var seekHold = -1f

    /** 这一次 seek 是按在哪一刻按的。超过 [SEEK_SETTLE] 还读不到就别再等了。 */
    @Volatile private var seekHoldAt = 0L

    /** seek 落定最多等这么久。 */
    private val SEEK_SETTLE = 900L

    /** 跳转落点那一句的序号与章号。落定之前高亮不许显示到它前面。 */
    @Volatile private var seekAnchor = -1
    @Volatile private var seekAnchorCh = -1

    /** 正在放的这一条音频的真实时长，毫秒。−1 = 还没量到。不受倍速影响。 */
    @Volatile private var nowMs = -1L
    private var loop: Job? = null
    private val lock = Any()

    private var feed: Feed? = null

    /** 这一本书自己的读法，JSON。 */
    @Volatile
    private var tuneJson: String = ""

    /** 现在真正生效的那一套：定音为底，本书的改动盖上去。 */
    private fun now(app: App): Settings {
        val base = app.field.now
        val j = tuneJson
        return if (j.isBlank()) base else com.pagefold.reader.field.Tune.apply(base, j)
    }
    private var settings: Settings = Settings()
    private var voices: List<Voice> = emptyList()
    private var chapterTitle: String = ""

    /** 系统那一层（锁屏、线控、媒体卡片）。 */
    private var media: MediaSession? = null

    /** 通知上那行字：正在念的这一句。跟界面高亮同源，换行才换。 */
    private var noteText: String = ""

    /** 被电话或者别的声音打断过。断了就别自己回来。 */
    private var resumeOnGain = false
    @Volatile private var bookRate = 100


    /**
     * 起播的那一行要从章内第几个字开始念。−1 = 从行首。
     *
     * 一行是认人的单位：一段旁白、一句引号，可能有好几句话。
     * 光给行号，声音会从这一段的头开始，按「下一句」听起来就是重念一整段。
     */
    @Volatile private var cutAt = -1

    /** 念到这一章就停在章末。−1 = 一直听。章号是本场的绝对章号。 */
    @Volatile private var stopAt = -1
    /** 往后多备一章的那一趟。换场、停止时掐掉。 */
    private var warmJob: Job? = null

    /** 这一场念的是哪一本。换了书才按设置重算 [stopAt]，同一本里跳句不动它。 */
    private var stopFor = ""

    /** 这一次暂停是按在句子中间，还是两句之间。决定「播放」是续半句还是念下一句。 */
    @Volatile private var pausedMidClip = false

    /** 下一句该念第几句。歇气的时候指向下一句，不在念的那一句。 */
    @Volatile private var nextIdx = 0

    @Volatile private var curCh = 0
    @Volatile private var gen = 0
    @Volatile private var paused = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        holder = this
        /* 通知通道先于其它一切建好。 */
        ensureChannel()
        ensureMedia()
        runCatching {
            registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        }
        watchSleep()
        pending?.let { val act = it; pending = null; act(this) }
    }

    /**
     * 睡眠定时到点就掐断，不等这一块念完。
     * 一轮 250 毫秒，到点最多晚这么久。
     */
    private fun watchSleep() {
        scope.launch {
            while (isActive) {
                delay(250)
                if (!Sleep.fired()) continue
                Sleep.stop()
                state.value = state.value.copy(sleepLeft = 0)
                if (state.value.playing) pauseNow()
            }
        }
    }

    /** 保证通知通道存在。只在「没有」的时候建。 */
    private fun ensureChannel() {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java) ?: return@runCatching
            if (nm.getNotificationChannel(CH) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CH, "朗读播放", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "念书时的播放控制"
                        setShowBadge(false)
                        enableVibration(false)
                        setSound(null, null)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                )
            }
        }
    }

    /**
     * 系统那一层知道这一场在被控制：锁屏、耳机线控、控制中心的媒体卡片都靠它。
     * 没有它，通知就只是一条普通通知，系统不会画传输控件。
     */
    private fun ensureMedia() {
        if (media != null) return
        val m = runCatching {
            MediaSession(this, "Quolune").apply {
                setFlags(
                    MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                        MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
                )
                setSessionActivity(
                    PendingIntent.getActivity(
                        this@BookPlayer, 0, Intent(this@BookPlayer, Main::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() = resumeNow()
                    override fun onPause() = pauseNow()
                    override fun onSkipToNext() = seekLine(1)
                    override fun onSkipToPrevious() = seekLine(-1)
                    override fun onStop() = finish()
                })
                isActive = true
            }
        }.getOrNull() ?: return
        media = m
    }

    private fun syncMedia() {
        val m = media ?: return
        val st = state.value
        runCatching {
            m.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, feed?.book.orEmpty().ifBlank { "Quolune" })
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, chapterTitle.ifBlank { st.title })
                    .build()
            )
            val acts = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS
            val where = if (st.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            m.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(acts)
                    .setState(where, PlaybackState.PLAYBACK_POSITION_UNKNOWN, bookRate / 100f)
                    .build()
            )
        }
    }

    /** 拔耳机、蓝牙断线：声音不该从外放里接着念。 */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (i?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pauseNow()
        }
    }

    private var am: AudioManager? = null
    private var focusReq: AudioFocusRequest? = null

    /** 来电、别的应用开声时不叠着念。被压低就压低，声音回来再抬高。 */
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnGain = false
                pauseNow()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeOnGain = state.value.playing
                pauseNow()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                runCatching { player?.setVolume(0.3f, 0.3f) }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                runCatching { player?.setVolume(1f, 1f) }
                if (resumeOnGain) {
                    resumeOnGain = false
                    resumeNow()
                }
            }
        }
    }

    private fun askFocus(): Boolean {
        val a = am ?: runCatching { getSystemService(AudioManager::class.java) }.getOrNull() ?: return true
        am = a
        val req = focusReq ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
            .also { focusReq = it }
        return runCatching {
            a.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }.getOrDefault(true)
    }

    private fun dropFocus() {
        val a = am ?: return
        runCatching { focusReq?.let { a.abandonAudioFocusRequest(it) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) { finish(); return START_NOT_STICKY }
        when (intent.action) {
            ACTION_STOP -> { finish(); return START_NOT_STICKY }
            ACTION_TOGGLE -> {
                if (state.value.playing) pauseNow() else resumeNow()
                return START_STICKY
            }
            ACTION_NEXT -> { seekLine(1); return START_STICKY }
            ACTION_PREV -> { seekLine(-1); return START_STICKY }
            ACTION_CH_NEXT -> { jump(curCh + 1); return START_STICKY }
            ACTION_CH_PREV -> { jump(curCh - 1); return START_STICKY }
            ACTION_RATE -> {
                setRate(intent.getIntExtra(EXTRA_RATE, bookRate))
                return START_STICKY
            }
        }
        goForeground()
        return START_NOT_STICKY
    }

    private fun goForeground() {
        ensureChannel()
        runCatching {
            val note = runCatching { buildNote() }.getOrElse { plainNote() }
            if (Build.VERSION.SDK_INT >= 29) {
                // 带上类型：Android 10 起前台服务要跟清单里声明的类型对得上，
                // Android 14 起不带类型会直接抛异常。
                startForeground(NID, note, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NID, note)
            }
        }
    }

    private fun pi(action: String): PendingIntent = PendingIntent.getService(
        this, action.hashCode(),
        Intent(this, BookPlayer::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun rateText(r: Int = bookRate): String {
        val v = r / 100f
        return if (v == v.toInt().toFloat()) "${v.toInt()}.0×" else "${v}×"
    }

    private fun piRate(r: Int): PendingIntent = PendingIntent.getService(
        this, 9000 + r,
        Intent(this, BookPlayer::class.java)
            .setAction(ACTION_RATE)
            .putExtra(EXTRA_RATE, r),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /**
     * 收起态与锁屏共用一张版式：标题、章节、这一句、一排带字的键。
     * 锁屏只给一格高度，这张压在 100dp 以内，长按展开之前按键就在。
     */
    private fun compactView(
        res: android.content.res.Resources, title: String, ch: String, line: String, on: Boolean,
    ): RemoteViews {
        val ink = res.getColor(R.color.note_ink, theme)
        val dim = res.getColor(R.color.note_dim, theme)
        val paper = res.getColor(R.color.note_surface, theme)

        val v = RemoteViews(packageName, R.layout.note_compact)
        v.setTextViewText(R.id.nc_title, title)
        v.setTextColor(R.id.nc_title, ink)
        v.setTextViewText(R.id.nc_ch, ch)
        v.setTextColor(R.id.nc_ch, dim)
        v.setTextViewText(R.id.nc_line, line)
        v.setTextColor(R.id.nc_line, ink)

        v.setTextViewText(R.id.nc_ch_prev, "上一章")
        v.setTextColor(R.id.nc_ch_prev, ink)
        v.setTextViewText(R.id.nc_prev, "上一句")
        v.setTextColor(R.id.nc_prev, ink)
        v.setTextViewText(R.id.nc_next, "下一句")
        v.setTextColor(R.id.nc_next, ink)
        v.setTextViewText(R.id.nc_ch_next, "下一章")
        v.setTextColor(R.id.nc_ch_next, ink)
        v.setTextViewText(R.id.nc_close, "退出")
        v.setTextColor(R.id.nc_close, ink)
        v.setTextViewText(R.id.nc_toggle, if (on) "暂停" else "播放")
        v.setTextColor(R.id.nc_toggle, paper)

        v.setOnClickPendingIntent(R.id.nc_ch_prev, pi(ACTION_CH_PREV))
        v.setOnClickPendingIntent(R.id.nc_prev, pi(ACTION_PREV))
        v.setOnClickPendingIntent(R.id.nc_toggle, pi(ACTION_TOGGLE))
        v.setOnClickPendingIntent(R.id.nc_next, pi(ACTION_NEXT))
        v.setOnClickPendingIntent(R.id.nc_ch_next, pi(ACTION_CH_NEXT))
        v.setOnClickPendingIntent(R.id.nc_close, pi(ACTION_STOP))
        return v
    }

    private fun buildNote(): Notification {
        val back = Intent(this, Main::class.java)
            .setAction(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        feed?.id?.takeIf { it.isNotBlank() }?.let { back.putExtra(Main.EXTRA_BOOK, it) }
        val open = PendingIntent.getActivity(
            this, 0, back,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val on = state.value.playing
        val res = createConfigurationContext(resources.configuration).resources
        val ink = res.getColor(R.color.note_ink, theme)
        val dim = res.getColor(R.color.note_dim, theme)
        val paper = res.getColor(R.color.note_surface, theme)

        val title = feed?.book?.ifBlank { "Quolune" } ?: "Quolune"
        val ch = chapterTitle.ifBlank { "朗读中" }
        val line = noteText.ifBlank { "准备中…" }

        val small = compactView(res, title, ch, line, on)

        val full = RemoteViews(packageName, R.layout.note_full)
        full.setTextViewText(R.id.nf_title, title)
        full.setTextColor(R.id.nf_title, ink)
        full.setTextViewText(R.id.nf_ch, ch)
        full.setTextColor(R.id.nf_ch, dim)
        full.setTextViewText(R.id.nf_line, line)
        full.setTextColor(R.id.nf_line, ink)

        full.setTextViewText(R.id.nf_ch_prev, "上一章")
        full.setTextColor(R.id.nf_ch_prev, ink)
        full.setTextViewText(R.id.nf_prev, "上一句")
        full.setTextColor(R.id.nf_prev, ink)
        full.setTextViewText(R.id.nf_next, "下一句")
        full.setTextColor(R.id.nf_next, ink)
        full.setTextViewText(R.id.nf_ch_next, "下一章")
        full.setTextColor(R.id.nf_ch_next, ink)
        full.setTextViewText(R.id.nf_close, "退出")
        full.setTextColor(R.id.nf_close, ink)
        full.setTextViewText(R.id.nf_toggle, if (on) "暂停" else "播放")
        full.setTextColor(R.id.nf_toggle, paper)

        full.setOnClickPendingIntent(R.id.nf_ch_prev, pi(ACTION_CH_PREV))
        full.setOnClickPendingIntent(R.id.nf_prev, pi(ACTION_PREV))
        full.setOnClickPendingIntent(R.id.nf_toggle, pi(ACTION_TOGGLE))
        full.setOnClickPendingIntent(R.id.nf_next, pi(ACTION_NEXT))
        full.setOnClickPendingIntent(R.id.nf_ch_next, pi(ACTION_CH_NEXT))
        full.setOnClickPendingIntent(R.id.nf_close, pi(ACTION_STOP))

        /* 七档一字排开，点哪个是哪个。当前那档朱红实底、字取纸色。 */
        val slots = intArrayOf(
            R.id.nf_r1, R.id.nf_r2, R.id.nf_r3, R.id.nf_r4, R.id.nf_r5, R.id.nf_r6, R.id.nf_r7,
        )
        for ((i, id) in slots.withIndex()) {
            val r = RATES[i]
            full.setTextViewText(id, rateText(r))
            full.setInt(
                id, "setBackgroundResource",
                if (r == bookRate) R.drawable.note_rate_on else R.drawable.note_rate_off
            )
            full.setTextColor(id, if (r == bookRate) paper else dim)
            full.setOnClickPendingIntent(id, piRate(r))
        }

        /*
         * 锁屏那一份不能靠自绘：MIUI 只给锁屏几个行高，底下那排按键正好被裁掉。
          * 主通知挂 MediaStyle：锁屏与快捷设置的媒体区由系统画。
          * 下拉栏是自绘纸卡。
         */
        return Notification.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_stat_blank)
            .setContentTitle(title)
            .setContentText(if (ch.isBlank()) line else "$ch　$line")
            .setCustomContentView(small)
            .setCustomBigContentView(full)
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(media?.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            /* 通知整块染成当页纸色。自绘的那张不铺底，边上就不会留出一圈白。 */
            .setColor(paper)
            .setColorized(true)
            .setContentIntent(open)
            .setDeleteIntent(pi(ACTION_STOP))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setPriority(Notification.PRIORITY_LOW)
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_act_prev),
                    "上一句", pi(ACTION_PREV)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(
                        this, if (on) R.drawable.ic_act_pause else R.drawable.ic_act_play
                    ),
                    if (on) "暂停" else "继续", pi(ACTION_TOGGLE)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_act_next),
                    "下一句", pi(ACTION_NEXT)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_act_close),
                    "退出", pi(ACTION_STOP)
                ).build()
            )
            .build()
    }

    /**
     * 发通知只走这里。自绘版遇到 RemoteViews 不认的方法会抛 RemoteServiceException，
     * 系统直接杀进程。构造失败退回最朴素的版本。
     */
    private fun postNote() {
        val n = runCatching { buildNote() }.getOrElse { plainNote() }
        runCatching { getSystemService(NotificationManager::class.java).notify(NID, n) }
    }

    private fun plainNote(): Notification {
        val on = state.value.playing
        val title = feed?.book?.ifBlank { "Quolune" } ?: "Quolune"
        val b = Notification.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_stat_blank)
            .setContentTitle(title)
            .setContentText(noteText.ifBlank { chapterTitle })
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setPriority(Notification.PRIORITY_LOW)
        b.addAction(
            Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_act_prev),
                "上一句", pi(ACTION_PREV)
            ).build()
        )
        b.addAction(
            Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(
                    this, if (on) R.drawable.ic_act_pause else R.drawable.ic_act_play
                ),
                if (on) "暂停" else "继续", pi(ACTION_TOGGLE)
            ).build()
        )
        b.addAction(
            Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_act_next),
                "下一句", pi(ACTION_NEXT)
            ).build()
        )
        b.addAction(
            Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_act_close),
                "退出", pi(ACTION_STOP)
            ).build()
        )
        return b.build()
    }

    // ───────────────────────── 对外 ─────────────────────────

    /** 从整本书的第 chapter 章、第 from 句开始念。 */
    fun play(
        f: Feed,
        chapter: Int,
        from: Int,
        s: Settings,
        all: List<Voice>,
        tune: String = "",
    ) {
        gen++
        tuneJson = tune
        val my = gen
        feed = f
        curCh = chapter.coerceIn(0, (f.count - 1).coerceAtLeast(0))
        settings = s
        voices = all
        bookRate = when {
            f.rate in 50..300 -> f.rate
            s.rate in 50..300 -> s.rate
            else -> 100
        }
        state.value = state.value.copy(rate = bookRate)
        paused = false
        /* 换了书才重算「听几章」；同一本里跳章不动它。 */
        if (stopFor != f.id) {
            stopFor = f.id
            val n = s.stopChapters.coerceIn(0, 999)
            stopAt = if (n > 0) (curCh + n - 1).coerceAtLeast(curCh) else -1
        }
        loop?.cancel()
        warmJob?.cancel()
        warmJob = null
        /* 上一本的声音先掐掉。只 gen++ 不够：那一段是 MediaPlayer 自己在走。
         * 摘监听要排在 stop 前面：stop 会触发完成回调，旧那场会当成「放完了」接着往下走。 */
        dropWarm()
        runCatching { player?.setOnCompletionListener(null) }
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        // 一副音色都没开就别往下走了。硬拿写死的名字去念，只会静悄悄失败。
        if (voices.isEmpty()) {
            state.value = state.value.copy(
                playing = false, loading = false,
                error = "还没开音色。去定音里开一路声源。"
            )
            /* 上一场的通知还挂着，它的键指向已经散掉的那一场。 */
            runCatching { stopForeground(true) }
            return
        }
        nextIdx = from.coerceAtLeast(0)
        jumpTo = -1
        jumpCh = -1
        /* 起播截断只对这一次 play 有效，取走就清，免得下一次莫名其妙少一截。 */
        val cut = cutAt
        cutAt = -1
        // 备货跑完会撤掉通知；开讲前重新挂前台，不然锁屏就停。
        askFocus()
        goForeground()
        loop = scope.launch {
            runCatching { run(my, curCh, from.coerceAtLeast(0), cut) }.onFailure { e ->
                /* 取消不是崩溃，也不是「断了」。 */
                if (e is CancellationException) return@onFailure
                val stack = android.util.Log.getStackTraceString(e)
                runCatching { File(filesDir, "last-crash-player.txt").writeText(stack) }
                state.value = state.value.copy(
                    playing = false, loading = false,
                    error = "念到一半断了：" + (e.message ?: e.javaClass.simpleName),
                )
            }
        }
    }

    /** 换倍速。正在念的这一块也立刻跟着变，不用等下一块。写回书架，书里那张纸跟这一处同一份。 */
    fun setRate(r: Int) {
        val v = r.coerceIn(50, 300)
        bookRate = v
        feed?.rate = v
        state.value = state.value.copy(rate = v)
        val p = player
        if (p != null) runCatching { applyRate(p, curExtra) }
        syncMedia()
        postNote()
        val bid = feed?.id
        if (!bid.isNullOrBlank()) {
            runCatching { (applicationContext as App).shelf.setRate(bid, v) }
        }
    }

    /** 这一块自己那份语速增减，百分比。由块的语气定。 */
    @Volatile private var curExtra = 0

    /** 这台机器能放到多快。设不上去就往下退，退过之后不再回头试。 */
    private var topSpeed = 3f

    /** 设这一块的播放速度。设不上就这一块降一档。 */
    private fun applyRate(mp: MediaPlayer, extra: Int = 0) {
        val r = bookRate
        if (r !in 50..300) return
        /* 这一块自己的语气只在原速上下浮动一成，别盖过用户调的那一档。 */
        val mix = 100 + extra.coerceIn(-12, 12)
        val want = (r / 100f * mix / 100f).coerceIn(0.5f, 3f).coerceAtMost(topSpeed)

        /*
         * 设得上设不上只看抛不抛异常。读回 playbackParams.speed 不可信：
         * 短块刚 start 时读到的还是旧值，拿它判断会把好好的倍速当成设失败。
         */
        fun put(v: Float): Boolean = runCatching {
            mp.playbackParams = mp.playbackParams.setSpeed(v).setPitch(1f)
        }.isSuccess

        if (put(want)) return
        /* 这一块降一档。 */
        val back = (want * 0.75f).coerceAtLeast(0.5f)
        if (put(back)) return
        topSpeed = (want * 0.5f).coerceAtLeast(1f)
        put(topSpeed)
    }

    /** 把「停在哪一句」记进座位。服务散了这格还在，界面按播放靠它回到原处。 */
    private fun markSeat() {
        val f = feed ?: return
        val st = state.value
        if (st.srcStart < 0) return
        if (f.id.isBlank()) return
        seat = Seat(f.id, st.chapter, st.srcStart)
    }

    /** 把「念到哪儿」写出去。节流 4 秒（念一句写一次文件没必要），换章、暂停、停下、销毁时强制写。 */
    private var lastPosAt = 0L
    private fun savePos(force: Boolean = false) {
        val f = feed ?: return
        val st = state.value
        if (st.srcStart < 0 || st.total <= 0) return
        markSeat()
        val now = System.currentTimeMillis()
        if (!force && now - lastPosAt < 4000L) return
        lastPosAt = now
        val c = st.chapter
        val off = st.srcStart
        scope.launch(Dispatchers.IO) {
            runCatching { f.onPos?.invoke(c, off) }
            runCatching { Shortcuts.refresh(this@BookPlayer) }
        }
    }

    /** 同步写一次位置。调用方 [finish] / [onDestroy]，要赶在 `scope.cancel()` 之前。 */
    private fun savePosNow() {
        val f = feed ?: return
        val st = state.value
        if (st.srcStart < 0 || st.total <= 0) return
        markSeat()
        runCatching { f.onPos?.invoke(st.chapter, st.srcStart) }
    }

    fun pauseNow() {
        paused = true
        // 记住「是按在句子中间停的」。只有这种情况，按播放才是「接着这句的后半段」。
        // 一句已经念完、正等着下一句的时候按播放，得往前走，不能把上一句重念一遍。
        pausedMidClip = runCatching { player?.isPlaying == true }.getOrDefault(false)
        runCatching { player?.takeIf { it.isPlaying }?.pause() }
        state.value = state.value.copy(playing = false)
        updateNote()
        // 暂停这一下落档。睡眠定时走这条路停。
        savePos(force = true)
    }

    /**
     * 接着念。落点从 [PlayState] 的句坐标算，不拿块的行号配句的偏移：
     * 两者常常不在一行，拼起来就是从这一段的头重念。
     */
    fun resumeNow() {
        val f = feed
        val p = player
        if (p != null && runCatching { p.isPlaying }.getOrDefault(false)) {
            if (!state.value.playing) state.value = state.value.copy(playing = true)
            return
        }
        /* 按在句子中间：那一条音频还在，接着放就是了。 */
        if (p != null && pausedMidClip && runCatching { !p.isPlaying }.getOrDefault(false)) {
            paused = false
            pausedMidClip = false
            askFocus()
            runCatching { p.start() }
            state.value = state.value.copy(playing = true)
            updateNote()
            return
        }
        if (f == null) {
            /* 服务被系统收走了，这一场已经散掉。别说成「播了没声」，让界面重新起一场。 */
            state.value = state.value.copy(
                playing = false, loading = false,
                error = "这一场已经散了，回书房点一次接着听",
            )
            return
        }
        val st = state.value
        val over = st.total > 0 && st.index >= st.total
        val ch = if (over) (st.chapter + 1).coerceAtMost((f.count - 1).coerceAtLeast(0)) else st.chapter
        val off = if (over) 0 else st.srcStart.coerceAtLeast(0)
        runCatching { p?.release() }
        synchronized(lock) { if (player === p) player = null }
        paused = false
        pausedMidClip = false
        scope.launch {
            val lines = withContext(Dispatchers.IO) { f.linesOf(ch) }
            if (lines.isEmpty()) return@launch
            val sents = withContext(Dispatchers.Default) { Sentences.of(lines) }
            val at = sents.getOrNull(Sentences.at(sents, off))
            if (at == null) return@launch
            val line = lines.indexOfLast { it.srcStart <= at.srcStart }.coerceAtLeast(0)
            cutAt = at.srcStart
            play(f, ch, line, settings, voices)
        }
    }

    fun stopNow() {
        gen++
        paused = false
        loop?.cancel()
        loop = null
        warmJob?.cancel()
        warmJob = null
        dropWarm()
        runCatching { player?.stop(); player?.release() }
        player = null
        state.value = PlayState()
    }

    /**
     * 往前走 [delta] 句。基准取按下这一下时界面上那一句，再往前推一格。
     *
     * 按一下就把落点往前推一格，不等章读回来，连按三下就是走三句，不会因为读到的是同一处而原地打转。
     * 连按几下时不能各算各的：每一下都从同一个旧位置起算，算出来的还是同一句，
     * 后一下还会把前一下刚起的 [play] 取消掉。新位置先落进 [state]，下一按以它为基准。
     * 跳的是同一章、而且这一章还在念，就只把落点交给那边的循环，已合好的块一个都不丢。
     */
    fun seekLine(delta: Int) {
        scope.launch {
            seekLock.withLock {
                seekStep += delta
                val d = seekStep
                seekStep = 0
                if (d != 0) step(d)
            }
        }
    }

    /** 把落点挪 [d] 句，写进界面，再决定是交给这一章的循环还是重开一场。 */
    private suspend fun step(d: Int) {
        val f = feed ?: return
        var c = curCh
        var lines = withContext(Dispatchers.IO) { f.linesOf(c) }
        if (lines.isEmpty()) return
        var sents = withContext(Dispatchers.Default) { Sentences.of(lines) }
        if (sents.isEmpty()) return
        val base = (if (cursor >= 0) cursor else state.value.srcStart).coerceAtLeast(0)
        var to = Sentences.at(sents, base) + d

        if (to < 0) {
            if (c <= 0) to = 0 else {
                c -= 1
                lines = withContext(Dispatchers.IO) { f.linesOf(c) }
                sents = withContext(Dispatchers.Default) { Sentences.of(lines) }
                if (sents.isEmpty()) return
                to = sents.size - 1
            }
        } else if (to >= sents.size) {
            if (c + 1 >= f.count) to = sents.size - 1 else {
                c += 1
                lines = withContext(Dispatchers.IO) { f.linesOf(c) }
                sents = withContext(Dispatchers.Default) { Sentences.of(lines) }
                if (sents.isEmpty()) return
                to = 0
            }
        }

        val want = sents[to.coerceIn(0, sents.size - 1)]
        cursor = want.srcStart
        /* 位置先写进去：界面立刻跟着走，下一按也拿它当基准。 */
        state.value = state.value.copy(
            chapter = c, srcStart = want.srcStart, srcEnd = want.srcEnd, current = want.text,
        )
        updateNote(want.text)

        if (!state.value.playing) {
            /* 没在出声（停了，或者暂停着）：只挪位置，按播放再从这儿起。 */
            gen++
            loop?.cancel()
            loop = null
            dropWarm()
            runCatching { player?.setOnCompletionListener(null) }
            runCatching { player?.stop() }
            runCatching { player?.release() }
            synchronized(lock) { player = null }
            paused = false
            pausedMidClip = false
            if (c != curCh) {
                curCh = c
                chapterTitle = f.titleOf(c)
                onChapter?.invoke(c)
            }
            state.value = state.value.copy(index = 0, loading = false)
            seat = Seat(f.id, c, want.srcStart)
            runCatching { f.onPos?.invoke(c, want.srcStart) }
            return
        }
        /* 这一章还在念：只把落点交给那边的句子循环，已合好的句子一个都不丢。 */
        if (c == curCh && state.value.playing) {
            jumpCh = c
            jumpTo = to
            return
        }
        /* 换了章：从新落点重开这一场。正在放的那一条立刻被掐掉，声音跟界面一起过去。 */
        cutAt = want.srcStart
        play(f, c, lineAt(lines, want.srcStart), settings, voices)
    }

    /**
     * 换一章从头念。念着的时候声音直接过去；暂停着就停在新章章首，按播放才出声。
     *
     * @param chapter 整本书里的章号
     */
    fun jump(chapter: Int) {
        val f = feed ?: return
        if (chapter < 0 || chapter >= f.count) return
        val speaking = state.value.playing
        scope.launch {
            /* 旧位置先落盘：换完章 state 里已经是新章号，那时再存就把新章号配旧字位写下去了。 */
            savePosNow()
            if (!speaking) {
                loop?.cancel()
                loop = null
                runCatching { player?.release() }
                synchronized(lock) { player = null }
                pausedMidClip = false
                curCh = chapter
                chapterTitle = f.titleOf(chapter)
                onChapter?.invoke(chapter)
                /* index 归零：它跟本章块数配对，换了章那个数已经不是这一章的。 */
                state.value = state.value.copy(
                    chapter = chapter, srcStart = 0, srcEnd = 0,
                    current = "", index = 0, loading = false,
                )
                seat = Seat(f.id, chapter, 0)
                runCatching { f.onPos?.invoke(chapter, 0) }
                updateNote(f.titleOf(chapter))
                return@launch
            }
            /* 「听 N 章」的终点按绝对章号算。跳到它后面那个数就悬空了，清掉，退回一直听。 */
            stopAt = -1
            /* 从章首起，不带上一处没消费完的截断。 */
            cutAt = -1
            play(f, chapter, 0, settings, voices)
        }
    }

    /** 连听几章后停。[n] = 0 一直听，含此刻这一章：1 就是念完本章停。 */
    fun setStopChapters(n: Int) {
        stopAt = if (n > 0) (curCh + n - 1).coerceAtLeast(curCh) else -1
        postNote()
    }

    /**
     * 块文本里第 [p] 个字落在章内第几个字。按块的行界表折算；没有表就按字数摊。
     *
     * 按字节摊是匀速的，人声不是：一句完了那一停比一个字长得多，字按分量算。
     */
    private fun textToSrc(b: Block, p: Int): Int {
        val seams = b.seams
        val offs = b.offs
        val first = if (b.a0 >= 0) b.a0 else 0
        val last = if (b.b0 > b.a0) b.b0 else first + b.text.length.coerceAtLeast(1)
        if (seams.size < 2 || seams.size != offs.size || b.text.isEmpty()) {
            val rel = (p.toFloat() / b.text.length.coerceAtLeast(1) * (last - first)).toInt()
            return (first + rel).coerceIn(first, last - 1)
        }
        var i = 0
        while (i < seams.size - 2 && p >= seams[i + 1]) i++
        val d = (p - seams[i]).coerceAtLeast(0)
        val cap = (offs[i + 1] - offs[i]).coerceAtLeast(0)
        return (offs[i] + d.coerceAtMost(cap)).coerceIn(first, last - 1)
    }

    /** 从 [start] 往后截到 [limit] 为止的那一段，末端对齐到句尾；不越过 [blockEnd]。 */
    private fun sentenceEnd(sents: List<Sentence>, start: Int, limit: Int, blockEnd: Int): Int {
        if (limit >= blockEnd) return blockEnd
        var i = Sentences.at(sents, start).coerceAtLeast(0)
        while (i + 1 < sents.size && sents[i + 1].srcStart <= limit) i++
        val e = sents.getOrNull(i)?.srcEnd ?: return limit
        return if (e > start && e <= blockEnd) e else blockEnd
    }

    private fun innerAt(text: String, f: Float, first: Int, last: Int): Int {
        if (text.isEmpty() || last <= first) return first
        val k = Cadence.atOf(text, f)
        val rel = (k.toFloat() / text.length * (last - first)).toInt()
        return (first + rel).coerceIn(first, last - 1)
    }

    /**
     * 把正在放的这一条挪到 [sent] 那一句。不重开、不重合成。
     *
     * @return true = 挪好了；false = 这一句不在手上这条音频里，交给外面重开
     */
    private fun seekInPlace(sent: Sentence, si: Int): Boolean {
        val g = nowBlocks
        if (g.isEmpty()) return false
        val mp = player ?: return false
        val pos = sent.srcStart
        var idx = -1
        for (i in g.indices) {
            val a = g[i].a0
            if (a < 0) continue
            val b = if (g[i].b0 > a) g[i].b0 else a + 1
            if (pos >= a && pos < b) { idx = i; break }
        }
        if (idx < 0) return false
        val b = g[idx]
        val span = (if (b.b0 > b.a0) b.b0 - b.a0 else 1).coerceAtLeast(1)
        val k = ((pos - b.a0).toFloat() / span * b.text.length).toInt().coerceIn(0, b.text.length)
        val inner = Cadence.fracOf(b.text, k)
        /* 有句表就按每一句的真实时长定位，没有才退回按字重估。 */
        val segs = nowSegs.getOrNull(idx)
        val segF = if (segs != null && segs.isNotEmpty()) {
            var j = segs.indexOfLast { textToSrc(b, it.start) <= pos }
            if (j < 0) j = 0
            val msAt = if (j == 0) 0L else segs[j - 1].ms
            val total = segs.last().ms.coerceAtLeast(1L)
            (msAt.toFloat() / total).coerceIn(0f, 1f)
        } else -1f
        val inside = if (segF >= 0f) segF else inner
        val f = if (nowMarks.size == g.size + 1 && nowMarks.last() > 0) {
            val total = nowMarks.last().toFloat()
            /* 拼起来那一条的份数边界按「每块接完后的累计字节」记，本块的起点是上一块的终点。 */
            val lo = if (idx == 0) 0f else nowMarks[idx - 1].toFloat()
            val hi = nowMarks[idx].toFloat()
            ((lo + inside * (hi - lo)) / total).coerceIn(0f, 1f)
        } else inside
        /* 分母用文件头的时长。播放器报的 duration 会被倍速缩过，拿它算出来的毫秒偏前。 */
        val d = if (nowMs > 0) nowMs else runCatching { mp.duration }.getOrDefault(0).toLong()
        if (d <= 0) return false
        val msAt: Int = (d * f).toInt().coerceIn(0, (d - 1).toInt().coerceAtLeast(0))
        if (runCatching { mp.seekTo(msAt) }.isFailure) return false
        seekHold = f
        seekHoldAt = System.currentTimeMillis()
        seekAnchor = si
        seekAnchorCh = curCh
        hlEpoch++
        cursor = sent.srcStart
        state.value = state.value.copy(
            index = nowIdx.getOrElse(idx) { state.value.index },
            srcStart = sent.srcStart,
            srcEnd = sent.srcEnd,
            current = sent.text,
        )
        updateNote(sent.text)
        return true
    }

    private fun finish() {
        markSeat()
        savePosNow()
        /* 这一场收了，座位一并清掉。 */
        forgetSeat()
        stopNow()
        runCatching { stopForeground(true) }
        dropFocus()
        stopSelf()
    }

    override fun onDestroy() {
        savePosNow()
        stopNow()
        runCatching { unregisterReceiver(noisy) }
        runCatching { media?.isActive = false; media?.release() }
        media = null
        dropFocus()
        if (holder === this) holder = null
        scope.cancel()
        super.onDestroy()
    }

    // ───────────────────────── 整本串起来 ─────────────────────────

    private suspend fun run(my: Int, startCh: Int, from: Int, cut: Int) {
        val app = applicationContext as App
        val f = feed ?: return
        var c = startCh
        var at = from
        var note = "已停"
        var whole = false

        while (my == gen && c < f.count) {
            val lines = withContext(Dispatchers.IO) { f.linesOf(c) }
            if (my != gen) return
            if (lines.isEmpty()) { c++; at = 0; continue }

            curCh = c
            chapterTitle = f.titleOf(c)
            onChapter?.invoke(c)
            /* 起播那一章由 [chapterLoop] 一次写好整份状态，这儿不插一手，免得高亮先灭一下。
             * 换章要先把上一章的位置落盘，所以先清成 -1 再存。 */
            if (c != startCh) {
                state.value = state.value.copy(chapter = c, srcStart = -1)
                savePos(force = true)
            }

            /* 起播落在章中间时只重拼第一块的文字，块表本身按整章算，与预缓存是同一份。 */
            val done = chapterLoop(my, lines, at, if (c == startCh) cut else -1)
            if (my != gen) return
            if (!done) return

            if (c + 1 >= f.count) { note = "全书读完"; whole = true; break }

            val stop = stopAt
            if (stop >= 0 && c >= stop) { note = "听完这一章，停了"; break }
            c++
            at = 0
        }

        if (my != gen) return
        state.value = state.value.copy(playing = false, loading = false)
        updateNote(note)
        if (whole) state.value = state.value.copy(error = null)
        onChapterEnd?.invoke()
    }

    // ───────────────────────── 一章：边播边攒 ─────────────────────────

    /**
     * 返回 true = 这一章完整念完了。
     *
     * @param lines    这一章切好的原始行
     * @param fromLine 从第几行起念
     * @param cut      起播那一行从章内第几个字起。−1 = 行首
     */
    private suspend fun chapterLoop(
        my: Int,
        lines: List<Line>,
        fromLine: Int,
        cut: Int = -1,
    ): Boolean {
        val app = applicationContext as App
        /* 这本书自己的读法也要摊上来。句子表与预缓存必须是同一份。 */
        val s = runCatching { now(app) }.getOrDefault(settings)
        val synth = app.synth

        val conc = s.concurrency.coerceIn(1, 10)
        val gapMs = s.reqIntervalMs.coerceIn(0, 5000).toLong()
        val batch = s.playSentences.coerceIn(1, 60)
        val retries = s.retry.coerceIn(0, 5)
        val holdMs = s.gapMs.coerceIn(0, 1000).toLong()
        val retryWait = s.retryDelayMs.toLong().coerceIn(200, 5000)

        val sents = withContext(Dispatchers.Default) { Sentences.of(lines) }
        if (sents.isEmpty()) return true

        val chNow = curCh
        val chTitle = chapterTitle

        val rawStart = (if (cut >= 0) cut else lineStart(lines, fromLine)).coerceAtLeast(0)
        var i = Sentences.at(sents, rawStart).coerceIn(0, sents.size - 1)

        /* 语气按整章的句子序算一次，并发取用。 */
        val plan = withContext(Dispatchers.Default) {
            val p = CuePlan(
                sents.map { it.text },
                sents.map { it.dialog },
                sents.map { it.style },
            )
            List(sents.size) { p.at(it, s) }
        }
        fun readAt(k: Int): Reading = plan.getOrElse(k) { plan.last() }

        val slots = ConcurrentHashMap<Int, CompletableDeferred<Clip?>>()
        val keys = ConcurrentHashMap<Int, String>()
        val said = ConcurrentHashMap<Int, String>()
        val queue = Channel<Int>(Channel.UNLIMITED)

        fun ensure(k: Int): CompletableDeferred<Clip?> {
            slots[k]?.let { return it }
            val d = CompletableDeferred<Clip?>()
            val old = slots.putIfAbsent(k, d)
            if (old != null) return old
            queue.trySend(k)
            return d
        }

        val workers = (0 until conc).map {
            scope.launch(Dispatchers.IO) {
                for (bi in queue) {
                    val slot = slots[bi] ?: continue
                    val sent = sents.getOrNull(bi) ?: continue
                    val read = readAt(bi)
                    var clip: Clip? = null
                    var who = ""
                    var err: Throwable? = null
                    for (round in 0..retries) {
                        if (my != gen) break
                        val live = runCatching { now(app) }.getOrDefault(s)
                        val v = runCatching {
                            voiceFor(sent.voice, sent.dialog, live, voices, app)
                        }.getOrNull()
                        if (v == null) {
                            err = java.io.IOException("没有可用的音色")
                            break
                        }
                        val kkey = runCatching { synth.key(live, v, sent.text, read) }.getOrNull()
                        if (kkey != null) keys[bi] = kkey
                        val had = if (round == 0 && kkey != null)
                            runCatching { synth.cached(kkey!!) }.getOrNull() else null
                        if (had != null) {
                            clip = had; who = v.name; err = null
                            break
                        }
                        Gate.pass(gapMs)
                        if (my != gen) break
                        /* 同一段原样重发只会拿回同一段坏音频。第二趟起压温度。 */
                        val one = if (round == 0) null
                        else com.pagefold.reader.field.Vt(temp = (50 / (round + 1)).coerceAtLeast(10))
                        val r = runCatching {
                            synth.make(
                                live, v, sent.text, read, one = one,
                                mark = Mark(
                                    book = feed?.id.orEmpty(),
                                    title = feed?.book.orEmpty(),
                                    chapter = chNow,
                                    chapterTitle = chTitle,
                                    offset = sent.srcStart.coerceAtLeast(0),
                                ),
                            )
                        }
                        if (r.isSuccess) {
                            clip = r.getOrNull(); who = v.name; err = null
                            break
                        }
                        err = r.exceptionOrNull()
                        if (round < retries) delay(retryWait)
                    }
                    if (clip != null) {
                        if (who.isNotEmpty()) said[bi] = who
                        /* 响度与两端静音在后台量好，起播时不用现解码。 */
                        runCatching { com.pagefold.reader.voice.Gain.of(clip.file) }
                        slot.complete(clip)
                    } else {
                        slot.completeExceptionally(err ?: java.io.IOException("合成失败"))
                    }
                }
            }
        }

        var planned = 0
        var nextWarm = false
        var aborted = false

        /** 已经发出去的句数剩到一半，就再发一批。 */
        fun planMore() {
            if (planned < i) {
                val to = minOf(sents.size, i + batch)
                for (k in i until to) ensure(k)
                planned = to
                return
            }
            if (planned >= sents.size) return
            if (planned - i > batch / 2) return
            val to = minOf(sents.size, planned + batch)
            for (k in planned until to) ensure(k)
            planned = to
        }

        /** 跳走时别等当前这一句合完或放完。 */
        fun jumped(): Boolean = jumpTo >= 0 && jumpCh == chNow

        val kept = state.value.error
        state.value = PlayState(
            playing = true, loading = true, index = i, total = sents.size,
            title = chTitle, current = sents[i].text, chapter = chNow,
            srcStart = sents[i].srcStart, srcEnd = sents[i].srcEnd,
            book = feed?.book.orEmpty(),
            rate = bookRate,
        ).copy(error = kept)
        updateNote(sents[i].text)
        cursor = sents[i].srcStart

        try {
            while (my == gen && i < sents.size) {
                if (jumped()) {
                    i = jumpTo.coerceIn(0, sents.size - 1)
                    jumpTo = -1
                    jumpCh = -1
                }
                if (paused) { delay(60); continue }
                val live = runCatching { now(app) }.getOrDefault(s)
                planMore()

                /* 这一章后面的句子都合好了，就先把下一章备上。 */
                if (!nextWarm && planned >= sents.size) {
                    var readyAll = true
                    for (k in i until sents.size) {
                        if (slots[k]?.isCompleted != true) { readyAll = false; break }
                    }
                    if (readyAll) {
                        nextWarm = true
                        kickWarm(my, live, voices)
                    }
                }

                val sent = sents[i]
                state.value = state.value.copy(
                    index = i, total = sents.size, current = sent.text, loading = true,
                    srcStart = sent.srcStart, srcEnd = sent.srcEnd,
                )
                if (noteText != sent.text) updateNote(sent.text)
                cursor = sent.srcStart
                savePos()

                val d = ensure(i)
                var clip: Clip? = null
                var cutNow = false
                while (true) {
                    if (jumped()) { cutNow = true; break }
                    if (my != gen) return false
                    if (d.isCompleted) {
                        clip = runCatching { d.await() }.getOrNull()
                        break
                    }
                    if (paused) { delay(20); continue }
                    withTimeoutOrNull(25) { d.await() }
                }
                if (cutNow) continue
                if (my != gen) return false

                if (clip == null) {
                    state.value = state.value.copy(
                        playing = false, loading = false,
                        error = "第 ${i + 1} 句没合出来，停在这儿。按播放再试一次。",
                    )
                    aborted = true
                    break
                }

                /* 连着几句都合好了就拼成一条播：句与句中间不起第二个播放器，也没有换句那一截空。 */
                val clips = ArrayList<Clip>(GROUP)
                clips.add(clip)
                var gk = i + 1
                while (clips.size < GROUP && gk < sents.size) {
                    val d2 = slots[gk] ?: break
                    val c2 = runCatching {
                        when {
                            d2.isCompleted -> d2.getCompleted()
                            clips.size == 1 -> withTimeoutOrNull(120) { d2.await() }
                            else -> null
                        }
                    }.getOrNull() ?: break
                    if (!com.pagefold.reader.voice.Join.same(clip, c2)) break
                    clips.add(c2)
                    gk++
                }
                var playPath = clip.file.absolutePath
                var joined: File? = null
                val marks = ArrayList<Long>()
                if (clips.size > 1) {
                    val bodies = ArrayList<ByteArray>(clips.size)
                    for (c0 in clips) {
                        val b = runCatching { c0.file.readBytes() }.getOrNull() ?: break
                        val t0 = runCatching { com.pagefold.reader.voice.Gain.of(c0.file) }.getOrNull()
                        val lead = ((t0?.leadMs ?: 0) - 40).coerceAtLeast(0)
                        bodies.add(com.pagefold.reader.voice.Wav.trim(b, lead, -1))
                    }
                    if (bodies.size == clips.size) {
                        val merged = runCatching { com.pagefold.reader.voice.Wav.join(bodies, marks) }.getOrNull()
                        if (merged != null) {
                            val home = File(app.cacheDir, "join").apply { mkdirs() }
                            val f = File(home, System.nanoTime().toString(36) + ".qla")
                            if (runCatching { f.writeBytes(merged); true }.getOrDefault(false)) {
                                joined = f
                                playPath = f.absolutePath
                            }
                        }
                    }
                }
                val read = readAt(i)
                var curSent = i
                val res = withContext(Dispatchers.Main) {
                    awaitPlay(
                        i,
                        playPath,
                        read.rate,
                        { my == gen },
                        next = {
                            /* 只接单句时的下一句；拼好的这一条里已经排好了。 */
                            if (joined == null) {
                                slots[i + 1]?.takeIf { it.isCompleted }
                                    ?.let { runCatching { it.getCompleted() }.getOrNull() }
                                    ?.let { (i + 1) to it.file.absolutePath }
                            } else null
                        },
                        stop = { jumped() },
                        talk = 0,
                        tick = { f ->
                            if (clips.size > 1 && marks.size == clips.size + 1) {
                                val total = marks.last().toFloat()
                                val at = f * total
                                var gi = 0
                                while (gi < clips.size - 1 && at >= marks[gi]) gi++
                                val k = i + gi
                                if (k != curSent) {
                                    curSent = k
                                    cursor = sents[k].srcStart
                                    state.value = state.value.copy(
                                        index = k, current = sents[k].text,
                                        srcStart = sents[k].srcStart, srcEnd = sents[k].srcEnd,
                                    )
                                    updateNote(sents[k].text)
                                }
                            }
                        },
                    )
                }
                runCatching { joined?.delete() }
                if (my != gen) return false
                if (res < 0) continue
                if (res == 0) {
                    state.value = state.value.copy(
                        playing = false, loading = false,
                        error = "第 ${i + 1} 句没声，停在这儿。",
                    )
                    aborted = true
                    break
                }
                /* 念完这一组才进账。 */
                for (gi in clips.indices) {
                    val k = i + gi
                    if (k >= sents.size) break
                    val s1 = sents[k]
                    val c1 = clips[gi]
                    runCatching {
                        synth.notePlayed(
                            c1, s1.text, said[k].orEmpty(),
                            mark = Mark(
                                book = feed?.id.orEmpty(),
                                title = feed?.book.orEmpty(),
                                chapter = chNow,
                                chapterTitle = chTitle,
                                offset = s1.srcStart.coerceAtLeast(0),
                            ),
                        )
                    }
                    slots.remove(k)
                }
                state.value = state.value.copy(playing = true, loading = false, index = i)
                i += clips.size
                if (i < sents.size) {
                    state.value = state.value.copy(
                        index = i, current = sents[i].text,
                        srcStart = sents[i].srcStart, srcEnd = sents[i].srcEnd,
                    )
                    cursor = sents[i].srcStart
                }
                /* 拼成一条时句间停顿已经留在音频里了，这里只在单句之间补。 */
                val hold = if (clips.size > 1) 0L else holdMs * 100 / live.rate.coerceIn(50, 300)
                var left = hold
                while (left > 0 && my == gen && !jumped() && !paused) {
                    val step = minOf(left, 10L)
                    delay(step)
                    left -= step
                }
            }
        } finally {
            runCatching { queue.close() }
            workers.forEach { runCatching { it.cancel() } }
            slots.clear()
            if (jumpCh == chNow) { jumpTo = -1; jumpCh = -1 }
        }

        if (my != gen) return false
        if (aborted) return false
        return i >= sents.size
    }

    /** 起一趟往后备章的活。已经有一趟在跑就不重复起。 */
    private fun kickWarm(my: Int, s0: Settings, all: List<Voice>) {
        if (warmJob?.isActive == true) return
        warmJob = scope.launch { runCatching { warmAhead(my, s0, all) } }
    }

    /**
     * 当前这一章都合好了，就把下一章备上。
     * 备完这一章，若已经念到它，再往后多备一章；念到的章盖过了备好的章就停。
     */
    private suspend fun warmAhead(my: Int, s0: Settings, all: List<Voice>) {
        val app = applicationContext as App
        while (my == gen) {
            val f = feed ?: return
            val here = curCh
            val ch = here + 1
            if (ch >= f.count) return
            val stop0 = stopAt
            if (stop0 >= 0 && here >= stop0) return
            val lines = withContext(Dispatchers.IO) { f.linesOf(ch) }
            if (lines.isEmpty()) return
            val sents = withContext(Dispatchers.Default) { Sentences.of(lines) }
            if (sents.isEmpty()) return
            val reads = withContext(Dispatchers.Default) {
                val p = CuePlan(
                    sents.map { it.text },
                    sents.map { it.dialog },
                    sents.map { it.style },
                )
                List(sents.size) { p.at(it, s0) }
            }
            val conc = s0.concurrency.coerceIn(1, 10)
            val gapMs = s0.reqIntervalMs.coerceIn(0, 5000).toLong()
            val retries = s0.retry.coerceIn(0, 5)
            val wait = s0.retryDelayMs.toLong().coerceIn(200, 5000)
            val title = withContext(Dispatchers.IO) { runCatching { f.titleOf(ch) }.getOrNull().orEmpty() }
            val queue = Channel<Int>(Channel.UNLIMITED)
            sents.indices.forEach { queue.trySend(it) }
            queue.close()
            val workers = (0 until conc).map {
                scope.launch(Dispatchers.IO) {
                    for (k in queue) {
                        if (my != gen) break
                        val sent = sents[k]
                        val live = runCatching { now(app) }.getOrDefault(s0)
                        val v = runCatching {
                            voiceFor(sent.voice, sent.dialog, live, all, app)
                        }.getOrNull() ?: continue
                        val kkey = runCatching { app.synth.key(live, v, sent.text, reads[k]) }.getOrNull()
                        if (kkey != null && runCatching { app.synth.cached(kkey) }.getOrNull() != null) continue
                        for (round in 0..retries) {
                            if (my != gen) break
                            Gate.spare(gapMs)
                            if (my != gen) break
                            val r = runCatching {
                                app.synth.make(
                                    live, v, sent.text, reads[k],
                                    mark = Mark(
                                        book = f.id,
                                        title = f.book,
                                        chapter = ch,
                                        chapterTitle = title,
                                        offset = sent.srcStart.coerceAtLeast(0),
                                    ),
                                )
                            }
                            if (r.isSuccess) break
                            if (round < retries) delay(wait)
                        }
                    }
                }
            }
            workers.forEach { runCatching { it.join() } }
            /* 念的还是这一章：这一章已经备完，等它换章再接着往后备。 */
            if (curCh == here) return
            /* 已经念到刚备好的这一章：接着往后备下一章。 */
            if (curCh > ch) return
        }
    }

    /**
     * 播放一个文件并等它播完。用 prepareAsync，不卡主线程。
     *
     * @param index 这是第几句。上一句挂过来的播放器靠它认领
     * @param next  下一句已经合好了就报上来。这一句还在响的时候先把它备好
     * @param live  这一场还是不是当前的。服务换了场次之后，旧的那一条不该再往 [state] 里写
     * @param stop  跳走了就不要再等这一句放完
     * @return 1 = 放完，0 = 放不出声，−1 = 被打断
     */
    private suspend fun awaitPlay(
        index: Int,
        path: String,
        extra: Int = 0,
        live: () -> Boolean = { true },
        next: (() -> Pair<Int, String>?)? = null,
        stop: () -> Boolean = { false },
        talk: Int = 0,
        tick: ((Float) -> Unit)? = null,
    ): Int {
        /* 上一句放着的时候已经把这一句 prepare 好了，直接 start，省掉那一截空。 */
        val carried = synchronized(lock) {
            val w = warm
            warm = null
            when {
                w == null -> null
                w.index == index && w.path == path -> w.mp
                else -> { runCatching { w.mp.release() }; null }
            }
        }
        val mp = carried ?: MediaPlayer()
        synchronized(lock) { player = mp }
        val clipFile = java.io.File(path)
        val tone = com.pagefold.reader.voice.Gain.of(clipFile)
        /* 音量超过 1 由它来抬，setVolume 只管压低。 */
        var fx: android.media.audiofx.LoudnessEnhancer? = null
        return try {
            if (carried == null) {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                mp.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                /* 交文件描述符，不交路径：文件后缀不是格式名，播放器只能靠内容嗅探。 */
                java.io.FileInputStream(path).use { mp.setDataSource(it.fd) }
                val ready = suspendCancellableCoroutine<Boolean> { cont ->
                    var settled = false
                    fun settle(ok: Boolean) {
                        if (settled) return
                        settled = true
                        runCatching { cont.resume(ok) }
                    }
                    mp.setOnPreparedListener { settle(true) }
                    mp.setOnErrorListener { _, _, _ -> settle(false); true }
                    runCatching { mp.prepareAsync() }.onFailure { settle(false) }
                }
                if (!ready) {
                    state.value = state.value.copy(error = "这一句解不开", loading = false)
                    runCatching { mp.reset(); mp.release() }
                    synchronized(lock) { if (player === mp) player = null }
                    return 0
                }
            }
            curExtra = extra
            if (paused) {
                runCatching { mp.reset(); mp.release() }
                synchronized(lock) { if (player === mp) player = null }
                return -1
            }
            pausedMidClip = false
            val truth0 = com.pagefold.reader.voice.Wav.ms(clipFile) ?: -1L
            val dur0 = runCatching { mp.duration }.getOrDefault(0).toLong()
            val whole0 = if (truth0 > 0 && (dur0 <= 0 || Math.abs(dur0 - truth0) > truth0 / 20)) truth0 else dur0
            nowMs = if (whole0 > 0) whole0 else -1L
            /* 每一句按自己测出来的响度拉到同一个基准，再说调门给的那一点增减。 */
            val gain = (tone.gain * (1f + talk.coerceIn(-30, 30) / 100f)).coerceIn(0.05f, 4.0f)
            runCatching { mp.setVolume(minOf(gain, 1f), minOf(gain, 1f)) }
            if (gain > 1.03f) {
                fx = runCatching {
                    val e = android.media.audiofx.LoudnessEnhancer(mp.audioSessionId)
                    val mb = Math.round(20.0 * Math.log10(gain.toDouble()) * 100).toInt()
                    e.setTargetGain(mb.coerceIn(0, 1500))
                    e.enabled = true
                    e
                }.getOrNull()
            }
            /* 两头的静音裁掉：头从第一个字起，尾提前一点收。整句很短时不裁。 */
            val leadMs = (tone.leadMs - 40).coerceAtLeast(0)
                .coerceIn(0, minOf(180, ((whole0.coerceAtLeast(0)) / 5).toInt()))
            if (leadMs > 15) runCatching { mp.seekTo(leadMs) }
            /* 不裁尾：尾字常是轻声，按能量裁会把它吃掉。 */
            val endMs = -1L
            if (carried != null) {
                /* 还没开始放的播放器上设倍速，有的机型不认，start 之后再补一次。 */
                runCatching { mp.start() }
            } else {
                mp.start()
            }
            applyRate(mp, extra)
            /* 设倍速可能把音量打回原值，再设一遍。 */
            runCatching { mp.setVolume(minOf(gain, 1f), minOf(gain, 1f)) }
            if (live()) {
                state.value = state.value.copy(playing = true, loading = false)
                updateNote()
            }

            val done = java.util.concurrent.atomic.AtomicBoolean(false)
            val failed = java.util.concurrent.atomic.AtomicBoolean(false)
            mp.setOnCompletionListener { done.set(true) }
            mp.setOnErrorListener { _, _, _ -> failed.set(true); done.set(true); true }
            var cut = false
            var warmed = false
            while (!done.get()) {
                if (stop() || !live()) { cut = true; break }
                val posNow = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                if (tick != null && whole0 > 0) {
                    runCatching { tick((posNow.toFloat() / whole0).coerceIn(0f, 1f)) }
                }
                if (endMs > 0 && posNow >= endMs) break
                /* 下一句一合好就 prepare，放完这一句直接接，中间不等。 */
                if (!warmed && live()) {
                    val nx = runCatching { next?.invoke() }.getOrNull()
                    if (nx != null) {
                        warm(nx.first, nx.second)
                        warmed = true
                    }
                }
                delay(8)
            }
            if (cut) {
                runCatching { mp.stop() }
                runCatching { mp.reset(); mp.release() }
                synchronized(lock) { if (player === mp) player = null }
                return -1
            }
            runCatching { mp.reset(); mp.release() }
            synchronized(lock) { if (player === mp) player = null }
            if (failed.get()) {
                state.value = state.value.copy(error = "这一句放不出来", loading = false)
                return 0
            }
            return 1
        } catch (e: CancellationException) {
            runCatching { mp.release() }
            synchronized(lock) { if (player === mp) player = null }
            throw e
        } catch (e: Exception) {
            state.value = state.value.copy(error = "这一句放不出来：${e.message?.take(40)}", loading = false)
            runCatching { mp.release() }
            synchronized(lock) { if (player === mp) player = null }
            return 0
        } finally {
            runCatching { fx?.enabled = false }
            runCatching { fx?.release() }
        }
    }

    /** 先把下一块 prepare 好。放完这一块直接 start，中间那一截就不等了。 */
    private fun warm(index: Int, path: String) {
        val mp = MediaPlayer()
        runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            java.io.FileInputStream(path).use { mp.setDataSource(it.fd) }
            mp.setOnErrorListener { _, _, _ -> runCatching { mp.release() }; true }
            mp.setOnPreparedListener {
                val old = synchronized(lock) { warm.also { warm = Warm(index, path, mp) } }
                old?.let { runCatching { it.mp.release() } }
            }
            mp.prepareAsync()
        }.onFailure { runCatching { mp.release() } }
    }

    /** 丢掉备好的那一块。换书、停下、换章都要清，不然它会一直占着一个播放器。 */
    private fun dropWarm() {
        val w = synchronized(lock) { warm.also { warm = null } }
        w?.let { runCatching { it.mp.release() } }
    }

    private suspend fun suspendWhilePlaying(mp: MediaPlayer) =
        suspendCancellableCoroutine<Unit> { cont ->
            var done = false
            fun finishOnce() {
                if (!done) { done = true; runCatching { cont.resume(Unit) } }
            }
            mp.setOnCompletionListener { finishOnce() }
            mp.setOnErrorListener { _, _, _ -> finishOnce(); true }
            cont.invokeOnCancellation { runCatching { mp.stop() } }
        }

    // ───────────────────────── 音色 ─────────────────────────

    /** 这一句交给谁念。关键：all 是开播那一刻抓的音色表。 */
    private fun updateNote(text: String? = null) {
        if (text != null) noteText = text
        postNote()
        syncMedia()
    }
}
