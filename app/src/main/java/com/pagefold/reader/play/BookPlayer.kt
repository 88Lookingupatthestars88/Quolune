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
import com.pagefold.reader.book.Line
import com.pagefold.reader.book.Sentences
import com.pagefold.reader.book.blockAt
import com.pagefold.reader.book.blocksOf
import com.pagefold.reader.book.trimTo
import com.pagefold.reader.field.Caps
import com.pagefold.reader.field.Settings
import com.pagefold.reader.voice.Clip
import com.pagefold.reader.voice.Join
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
         * 最后一次停下的位置。服务散了、状态清了，这一格还在 ——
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
        /* 上一本的声音先掐掉。只 gen++ 不够：那一段是 MediaPlayer 自己在走。
         * 摘监听要排在 stop 前面：stop 会触发完成回调，旧那场会当成「放完了」接着往下走。 */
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
     * 接着念。落点从 [PlayState] 的句坐标算，不拿块的行号配句的偏移 ——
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
        runCatching { player?.stop(); player?.release() }
        player = null
        state.value = PlayState()
    }

    /**
     * 上一句 / 下一句。基准取按下这一下时界面上那一句，再往前推一格。
     *
     * 连按几下时不能各算各的：每一下都从同一个旧位置起算，算出来的还是同一句，
     * 后一下还会把前一下刚起的 [play] 取消掉。所以新位置先落进 [state]，
     * 下一按以它为基准。
     */
    fun seekLine(delta: Int) {
        val f = feed ?: return
        val st = state.value
        val fromCh = st.chapter.coerceAtLeast(0)
        val fromAt = st.srcStart.coerceAtLeast(0)
        val speaking = st.playing
        scope.launch {
            var c = fromCh
            var lines = withContext(Dispatchers.IO) { f.linesOf(c) }
            if (lines.isEmpty()) return@launch
            var sents = withContext(Dispatchers.Default) { Sentences.of(lines) }
            var to = Sentences.at(sents, fromAt) + delta

            if (to < 0) {
                if (c <= 0) return@launch
                c -= 1
                lines = withContext(Dispatchers.IO) { f.linesOf(c) }
                sents = withContext(Dispatchers.Default) { Sentences.of(lines) }
                if (sents.isEmpty()) return@launch
                to = sents.size - 1
            } else if (to >= sents.size) {
                if (c + 1 >= f.count) return@launch
                c += 1
                lines = withContext(Dispatchers.IO) { f.linesOf(c) }
                sents = withContext(Dispatchers.Default) { Sentences.of(lines) }
                if (sents.isEmpty()) return@launch
                to = 0
            }

            val want = sents[to]

            if (!speaking) {
                /* 上一场还没散的那条循环要先掐掉：它挂在等播放上，位置一改它还会往下念。 */
                gen++
                loop?.cancel()
                loop = null
                paused = false
                runCatching { player?.release() }
                synchronized(lock) { player = null }
                pausedMidClip = false
                if (c != curCh) {
                    curCh = c
                    chapterTitle = f.titleOf(c)
                    onChapter?.invoke(c)
                }
                /* index 归零：它跟本章的块数配对，跨章之后那个数已经不是这一章的。 */
                state.value = state.value.copy(
                    playing = false, chapter = c,
                    srcStart = want.srcStart, srcEnd = want.srcEnd,
                    current = want.text, index = 0, loading = false,
                )
                noteText = want.text
                seat = Seat(f.id, c, want.srcStart)
                runCatching { f.onPos?.invoke(c, want.srcStart) }
                updateNote(want.text)
                return@launch
            }

            /* 位置先写进去：下一按要拿它当基准。等 [play] 把新的一场起起来才写就晚了，
             * 那一下读到的还是旧位置，连按几下只走一句。 */
            state.value = state.value.copy(
                chapter = c, srcStart = want.srcStart, srcEnd = want.srcEnd, current = want.text,
            )
            updateNote(want.text)
            val line = lines.indexOfLast { it.srcStart <= want.srcStart }.coerceAtLeast(0)
            cutAt = want.srcStart
            play(f, c, line, settings, voices)
        }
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
     * 把 [lines] 第 [at] 行从章内第 [from] 个字处截断，后面的行原样保留。
     * 越界或已经贴行首就不切，从行首念。
     */
    private fun cutFirst(lines: List<Line>, at: Int, from: Int): List<Line> {
        if (lines.isEmpty()) return lines
        val k = at.coerceIn(0, lines.size - 1)
        val head = lines[k]
        val base = if (head.srcStart >= 0) head.srcStart else 0
        val cut = (from - base).coerceIn(0, head.text.length)
        if (cut <= 0) return lines
        val rest = head.text.substring(cut)
        val lead = rest.length - rest.trimStart().length
        val body = rest.trimStart()
        if (body.isEmpty()) return lines
        return lines.toMutableList().also {
            it[k] = head.copy(text = body, srcStart = base + cut + lead)
        }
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

            /* 起播落在章中间时只重拼第一块的文字，块表本身按整章算 —— 与预缓存是同一份。 */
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
        /* 这本书自己的读法也要摊上来。块边界与预缓存必须是同一份。 */
        val s = runCatching { now(app) }.getOrDefault(settings)
        val synth = app.synth

        val conc = s.concurrency.coerceIn(1, 10)
        val gapMs = s.reqIntervalMs.coerceIn(0, 5000).toLong()
        val charBudget = s.prefetchChars.coerceIn(600, 12000)
        val retries = s.retry.coerceIn(0, 5)
        val holdMs = s.gapMs.coerceIn(0, 3000).toLong()

        /* 块表按整章算：预缓存用的是同一份，只有第一块的文字会因起播位置而变。 */
        val all = blocksOf(lines, s.leadChars, s.headFirst)
        if (all.isEmpty()) return true
        val k0 = blockAt(all, fromLine)
        /* 起播那一行可能被切掉前半截，显示用的那份单独做，不参与块边界。 */
        val body = if (cut >= 0) cutFirst(lines, fromLine, cut) else lines
        val blocks = ArrayList<Block>(all.size - k0)
        blocks.add(trimTo(all[k0], body, fromLine))
        for (k in k0 + 1 until all.size) blocks.add(all[k])
        /* 显示与跳转都按句子走。整章切一次，tracer 里二分定位。 */
        val sents = Sentences.of(body)
        var i = 0

        /* 起播前那句话留着。新状态整体替换时会清掉。 */
        val kept = state.value.error
        /* 合成未返回前，界面与通知停在起播这一句上。
         * 从中间起念时取那一行所在的句。 */
        val headOff = body.getOrNull(fromLine.coerceIn(0, body.size - 1))?.srcStart ?: 0
        val head = sents.getOrNull(Sentences.at(sents, headOff.coerceAtLeast(0)))
        state.value = PlayState(
            playing = true, loading = true, index = i, total = blocks.size,
            title = chapterTitle, current = head?.text.orEmpty(), chapter = curCh,
            srcStart = head?.srcStart ?: -1,
            srcEnd = head?.srcEnd ?: -1,
            book = feed?.book.orEmpty(),
            /* 新的一章照样按这一档念，界面与通知要跟着。 */
            rate = bookRate,
        ).copy(error = kept)
        updateNote(head?.text.orEmpty())

        val slots = ConcurrentHashMap<Int, CompletableDeferred<Clip?>>()
        /** 这一块是哪个音色念的。播完记账要用。 */
        val said = ConcurrentHashMap<Int, String>()
        val queue = Channel<Int>(Channel.UNLIMITED)
        /* 语气按块序一次算完，并发取用。 */
        val plan = CuePlan(blocks)
        val reads = List(blocks.size) { plan.at(it, s) }

        val workers = (0 until conc).map {
            scope.launch(Dispatchers.IO) {
                for (bi in queue) {
                    val slot = slots[bi] ?: continue
                    val block = blocks[bi]
                    val read = reads[bi]
                    var clip: Clip? = null
                    var who = ""
                    var err: Throwable? = null
                    for (round in 0..retries) {
                        if (my != gen) break
                        val live = runCatching { now(app) }.getOrDefault(s)
                        val v = runCatching {
                            voiceFor(block.voice, lines[block.from].isDialog, live, voices, app)
                        }.getOrNull()
                        if (v == null) { err = java.io.IOException("没有可用的音色"); break }
                        Gate.pass(gapMs)
                        if (my != gen) break
                        /* 同一段原样重发只会拿回同一段坏音频。第二趟起压温度。 */
                        val one = if (round == 0) null
                        else com.pagefold.reader.field.Vt(temp = (50 / (round + 1)).coerceAtLeast(10))
                        val r = runCatching { synth.make(live, v, block.text, read, one = one) }
                        if (r.isSuccess) { clip = r.getOrNull(); who = v.name; err = null; break }
                        err = r.exceptionOrNull()
                        if (round < retries) delay(s.retryDelayMs.toLong().coerceIn(200, 5000))
                    }
                    if (clip != null) {
                        if (who.isNotEmpty()) said[bi] = who
                        slot.complete(clip)
                    } else slot.completeExceptionally(err ?: java.io.IOException("合成失败"))
                }
            }
        }

        var windowEnd = i
        var skipped = 0
        var failStreak = 0
        var lastErr: Throwable? = null
        var aborted = false
        /** 接不起来的那一条整章只报一次。 */
        var joinWarned = false

        /* 开播一次发满，之后降到一半再补齐：请求成簇发出，不逐块去抢闸门。
         *
         * 窗口按字数算：「先备多少字」就是往后攒多少字的音频。换音色就切一块，
         * 对白密的那几章一块只剩一两秒，按字数算出来的窗口盖不住足够多的块，另设一条块数下限。
         */
        val minBlocks = 30
        fun fill() {
            var have = 0L
            for (k in i until windowEnd) have += blocks[k].text.length
            if (have > charBudget / 2 && windowEnd - i >= minBlocks) return
            var acc = have
            var to = windowEnd
            while (to < blocks.size && (acc < charBudget || to - i < minBlocks)) {
                if (to >= windowEnd) {
                    slots[to] = CompletableDeferred()
                    queue.trySend(to)
                }
                acc += blocks[to].text.length
                to++
            }
            windowEnd = to
        }

        try {
            while (my == gen && i < blocks.size) {
                if (paused) { delay(120); continue }
                val live = runCatching { now(app) }.getOrDefault(s)
                fill()

                val block = blocks[i]
                /* 块最长六百字，拿它当区间会先亮一整段，等声音起来才收窄到一句。 */
                val at0 = lines[block.from].srcStart.coerceAtLeast(0)
                val s0 = sents.getOrNull(Sentences.at(sents, at0))
                if (my != gen) return false
                state.value = state.value.copy(
                    index = i, current = s0?.text ?: block.text.take(60), loading = true,
                    srcStart = s0?.srcStart ?: lines[block.from].srcStart,
                    srcEnd = s0?.srcEnd ?: lines[block.to - 1].srcEnd,
                )
                savePos()

                /* 同一段正文被切了两遍时只念一次。 */
                if (i > 0 && block.text == blocks[i - 1].text &&
                    lines[block.from].srcStart == lines[blocks[i - 1].from].srcStart
                ) {
                    i++
                    nextIdx = if (i < blocks.size) blocks[i].from else lines.size
                    continue
                }

                val read = reads[i]

                val clip: Clip? = try {
                    slots[i]?.await()
                } catch (e: CancellationException) {
                    /* 这一场被取消了（换书、停止、换章）。不是「这块念不出来」，别记成失败。 */
                    throw e
                } catch (e: Exception) {
                    lastErr = e
                    null
                }
                if (my != gen) return false
                if (clip == null) {
                    skipped++
                    failStreak++
                    i++
                    nextIdx = if (i < blocks.size) blocks[i].from else lines.size
                    /* 连着两块都出不来，说明不是偶发。停下来说清楚，别一路跳过去。 */
                    if (failStreak >= 2) {
                        state.value = state.value.copy(
                            playing = false, loading = false,
                            error = "连着两段没合成，停了。" + Fail.read(lastErr)
                        )
                        aborted = true
                        break
                    }
                    state.value = state.value.copy(error = "这一块跳过去了：" + Fail.read(lastErr))
                    continue
                }
                failStreak = 0

                /* 往后接几块。已经好了就接，快好了等一小会儿，
                 * 好在一次起播里连着放完，中间不起第二个播放器。
                 * 不比音色：两个人一来一回，正是断得最厉害的地方。 */
                val group = ArrayList<Int>(Join.MAX_PARTS)
                group.add(i)
                var bytes = clip.file.length()
                var k = i + 1
                while (group.size < Join.MAX_PARTS && k < blocks.size) {
                    val d = slots[k] ?: break
                    /* 只等第一块后面的那一块：组里一块都没有时，等这一下不算白等；
                     * 组里已经有块就不再等，宁可这一组短些，也别让上一组播完了还干等。 */
                    val nc = runCatching {
                        when {
                            d.isCompleted -> d.getCompleted()
                            group.size == 1 -> withTimeoutOrNull(JOIN_WAIT) { d.await() }
                            else -> null
                        }
                    }.getOrNull() ?: break
                    if (bytes + nc.file.length() > Join.MAX_BYTES) break
                    if (!Join.same(clip, nc)) break
                    group.add(k)
                    bytes += nc.file.length()
                    k++
                }

                val marks = ArrayList<Long>()
                var joined = if (group.size > 1) {
                    val parts = ArrayList<Clip>(group.size)
                    for (g in group) {
                        val c = runCatching { slots[g]?.getCompleted() }.getOrNull()
                        if (c == null) { parts.clear(); break }
                        parts.add(c)
                    }
                    if (parts.size == group.size)
                        withContext(Dispatchers.IO) {
                            val home = File(app.cacheDir, "join").apply { mkdirs() }
                            Join.of(
                                parts,
                                File(home, System.nanoTime().toString(36) + ".qla"),
                                marks,
                            )
                        }
                    else null
                } else null

                /*
                 * 接不起来就只放第一块。整组算成已播的话，后面那几块的音频一次也不响，
                 * 游标却已经越过它们。
                 */
                if (joined == null && group.size > 1) {
                    while (group.size > 1) group.removeAt(group.size - 1)
                    marks.clear()
                    if (!joinWarned) {
                        joinWarned = true
                        state.value = state.value.copy(error = "这几段没接起来，改一段一段放。")
                    }
                }

                /* 拼接后按字节比例摊块边界，块内按字插值，推界面那一行。 */
                val marksAt = marks
                /* 表的末项是整条音频的总长。对不上就说明这份表不全，退回按块数均摊。 */
                var whole = joined != null && marksAt.size == group.size + 1
                /* 上一次推进界面的那一句。句没换就不写 state，一秒钟写五六遍整页跟着重画。 */
                var lastSi = -2
                val tracer: (Float) -> Unit = { f ->
                    var g = 0
                    var inner = f
                    when {
                        whole -> {
                            val total = marksAt.last().toFloat()
                            val at = f * total
                            while (g < group.size - 1 && at > marksAt[g]) g++
                            val lo = if (g == 0) 0f else marksAt[g - 1].toFloat()
                            val hi = marksAt[g].toFloat()
                            inner = if (hi > lo) ((at - lo) / (hi - lo)).coerceIn(0f, 1f) else 0f
                        }
                        /* 接成一条却没拿到段边界：整组当一段，按块数均摊。 */
                        group.size > 1 -> {
                            val x = (f * group.size).coerceIn(0f, group.size - 0.001f)
                            g = x.toInt()
                            inner = x - g
                        }
                    }
                    val b = blocks[group[g]]
                    val first = lines[b.from].srcStart.coerceAtLeast(0)
                    val last = lines[b.to - 1].srcEnd.coerceAtLeast(first + 1)
                    /* 一切夹在这一块自己的范围里。f 再怎么跑，高亮也不越过这一块。 */
                    val at = (first + (last - first) * inner).toInt().coerceIn(first, last - 1)
                    val si0 = Sentences.at(sents, first)
                    val si1 = Sentences.at(sents, last - 1).coerceAtLeast(si0)
                    val si = Sentences.at(sents, at).coerceIn(si0, si1)
                    /* 同一句里 f 抖一下会重复写 state，整页跟着重画。句换了才写。 */
                    if (si >= 0 && si != lastSi) {
                        lastSi = si
                        val sent = sents[si]
                        state.value = state.value.copy(
                            index = group[g],
                            srcStart = sent.srcStart,
                            srcEnd = sent.srcEnd,
                        )
                        /* 通知上那行字跟着这一句走。换句才换，不按秒刷。 */
                        if (sent.text != noteText) updateNote(sent.text)
                    }
                }

                /* 接起来的一条只能一个速度。取组内平均，别让第一块把整组带偏。 */
                val groupRate = if (group.size > 1) {
                    var sum = 0
                    for (g in group) sum += (plan.peek(g) ?: read).rate
                    sum / group.size
                } else read.rate

                val ok = withContext(Dispatchers.Main) {
                    awaitPlay((joined ?: clip.file).absolutePath, groupRate, tracer) { my == gen }
                }
                runCatching { joined?.delete() }
                if (my != gen) return false
                /*
                 * 接起来的那一条解不开：退回第一块单独放一次。
                 * 整组判成没过的话，那几段就一次也不响，而游标已经越过它们。
                 */
                var ok2 = ok
                if (!ok && joined != null && group.size > 1) {
                    group.subList(1, group.size).clear()
                    marks.clear()
                    whole = false
                    lastSi = -2
                    ok2 = withContext(Dispatchers.Main) {
                        awaitPlay(clip.file.absolutePath, read.rate, tracer) { my == gen }
                    }
                }
                if (!ok2) {
                    skipped++
                    failStreak++
                    state.value = state.value.copy(error = "这一块没声，跳过去了")
                    if (failStreak >= 2) {
                        state.value = state.value.copy(
                            playing = false, loading = false,
                            error = "连着两段没声，停了。",
                        )
                        aborted = true
                        break
                    }
                } else {
                    group.forEach { g ->
                        val c = runCatching { slots[g]?.getCompleted() }.getOrNull() ?: return@forEach
                        runCatching { synth.notePlayed(c, blocks[g].text, said[g].orEmpty()) }
                    }
                }

                /* 先推进游标再歇。反过来在歇的途中按暂停，记下的还是刚念完那一块，按播放会再念一遍。 */
                group.forEach { slots.remove(it) }
                i = group.last() + 1
                nextIdx = if (i < blocks.size) blocks[i].from else lines.size
                state.value = state.value.copy(index = i)
                val lastBlock = blocks[group.last()]
                onProgress?.invoke(lastBlock.from, lastBlock.text)

                /* 接起来那一条已经连着放完了，这里只补一点点，别让它整片黏死。
                 * 空隙按倍速缩：不缩的话，调快只快在字上，块与块之间的空一点没少。 */
                val gap = when {
                    !live.cue -> holdMs
                    i < blocks.size && blocks[i].voice == block.voice -> BREATH
                    else -> read.pauseMs.toLong() / 2
                }
                val hold = gap * 100 / live.rate.coerceIn(50, 300)
                if (hold > 0) delay(hold)
            }
        } finally {
            runCatching { queue.close() }
            workers.forEach { runCatching { it.cancel() } }
            slots.clear()
        }

        if (my != gen) return false
        if (aborted) return false
        return i >= blocks.size
    }
    /** 播放一个文件并等它播完。用 prepareAsync，不卡主线程。 */
    private suspend fun awaitPlay(
        path: String,
        extra: Int = 0,
        /**
         * 每 180 毫秒报一次放到了这一条的百分之几。拼接起来的几条要靠它推进界面上那一行。
         */
        tick: ((Float) -> Unit)? = null,
        /** 这一场还是不是当前的。服务换了场次之后，旧的那一条不该再往 [state] 里写。 */
        live: () -> Boolean = { true },
    ): Boolean {
        val mp = MediaPlayer()
        synchronized(lock) { player = mp }
        return try {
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
                state.value = state.value.copy(error = "这一块解不开", loading = false)
                return false
            }
            curExtra = extra
            if (paused) {
                runCatching { mp.release() }
                synchronized(lock) { if (player === mp) player = null }
                return true
            }
            pausedMidClip = false
            mp.start()
            /* start 之后再设：没开始放的时候设进去，有的机型不认，读回来还是原速。 */
            applyRate(mp, extra)
            if (live()) {
                state.value = state.value.copy(playing = true, loading = false)
                updateNote()
            }
            coroutineScope {
                val watch = if (tick == null) null else launch {
                    /* 文件头的时长不受倍速影响，拿它当分母。 */
                    val truth = com.pagefold.reader.voice.Wav.ms(java.io.File(path)) ?: -1L
                    while (isActive) {
                        if (!paused && live()) {
                            val d = runCatching { mp.duration }.getOrDefault(-1)
                            val at = runCatching { mp.currentPosition }.getOrDefault(0)
                            /*
                             * 播放器报的时长与文件头差得多，说明这个数已经被倍速缩过了。
                             * 分子还是媒体时间，分母换成文件头，两边才是同一把尺子。
                             */
                            val total =
                                if (truth > 0 && (d <= 0 || Math.abs(d - truth) > truth / 20)) truth
                                else d.toLong()
                            if (total > 0) {
                                runCatching { tick((at.toFloat() / total).coerceIn(0f, 1f)) }
                            }
                        }
                        delay(180)
                    }
                }
                try {
                    suspendWhilePlaying(mp)
                } finally {
                    watch?.cancel()
                }
            }
            runCatching { mp.reset(); mp.release() }
            synchronized(lock) { if (player === mp) player = null }
            true
        } catch (e: CancellationException) {
            runCatching { mp.release() }
            synchronized(lock) { if (player === mp) player = null }
            throw e
        } catch (e: Exception) {
            state.value = state.value.copy(error = "这一块放不出来：${e.message?.take(40)}", loading = false)
            runCatching { mp.release() }
            synchronized(lock) { if (player === mp) player = null }
            false
        }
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
