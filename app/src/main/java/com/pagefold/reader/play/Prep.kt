package com.pagefold.reader.play

import com.pagefold.reader.App
import com.pagefold.reader.book.Reading
import com.pagefold.reader.book.Sentence
import com.pagefold.reader.book.Sentences
import com.pagefold.reader.field.Settings
import com.pagefold.reader.field.Tune
import com.pagefold.reader.voice.Catalog
import com.pagefold.reader.voice.Voice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

/** 相邻两句语气抹平的系数。太小跟不上换人，太大等于不平。 */
private const val SMOOTH = 0.6f

/**
 * 向同一家声源发请求的最小间隔。播放和预缓存共用一道闸：
 * 两边各算各的，实际速率就翻倍，碰上声源的限流一片 429。
 */
internal object Gate {
    private val lock = Mutex()
    private var nextAt = 0L

    /** 播放要的那一格。前面排着的只有它自己。 */
    suspend fun pass(ms: Long) {
        if (ms <= 0) return
        lock.withLock {
            val wait = nextAt - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            nextAt = System.currentTimeMillis() + ms
        }
    }

    /**
     * 预缓存要的那一格。上次那一格之后还要空出整整一格才算轮到它：
     * 播放一起来就一直占着，预缓存自然往后让。
     */
    suspend fun spare(ms: Long) {
        if (ms <= 0) return
        while (true) {
            val got = lock.withLock {
                val now = System.currentTimeMillis()
                if (nextAt + ms <= now) {
                    nextAt = now + ms
                    true
                } else false
            }
            if (got) return
            delay(ms.coerceAtLeast(20L))
        }
    }
}

/**
 * 一章里每一句怎么念。语气进合成缓存键，播放器和预缓存要算出同一份。
 *
 * @param texts   每句要念的字
 * @param dialogs 每句是不是对白
 * @param styles  每句自己的调门，空 = 按对白或旁白取默认
 */
internal class CuePlan(
    private val texts: List<String>,
    private val dialogs: List<Boolean>,
    private val styles: List<String>,
) {
    private val reads = arrayOfNulls<Reading>(texts.size)
    private var emaAt = -1
    private var emaRate = 0f
    private var emaPitch = 0f
    private var emaVol = 0f

    /** 第 [k] 句算过没有。拼接一条时只想看已经定下的那几句，不往前多算。 */
    fun peek(k: Int): Reading? = reads.getOrNull(k)

    /** 第 [k] 句怎么念。按句子先后算一次记住，前后两句要拿来比。 */
    fun at(k: Int, live: Settings): Reading {
        reads[k]?.let { return it }
        val text = texts[k]
        val prev = if (k > 0) texts[k - 1] else null
        val after = if (k + 1 < texts.size) texts[k + 1] else null
        val dialog = dialogs.getOrElse(k) { false }
        val style = styles.getOrElse(k) { "" }.ifBlank {
            if (dialog) live.dialogStyle.trim() else live.narratorStyle.trim()
        }
        val raw = runCatching {
            com.pagefold.reader.book.Cue.of(text, prev, after, live.style, !live.cue, style, dialog)
        }.getOrElse { Reading(Reading.Kind.NARRATE, 0, 0, 0, 300, style) }

        if (emaAt >= 0 && k == emaAt + 1) {
            emaRate = SMOOTH * raw.rate + (1f - SMOOTH) * emaRate
            emaPitch = SMOOTH * raw.pitch + (1f - SMOOTH) * emaPitch
            emaVol = SMOOTH * raw.volume + (1f - SMOOTH) * emaVol
        } else {
            emaRate = raw.rate.toFloat()
            emaPitch = raw.pitch.toFloat()
            emaVol = raw.volume.toFloat()
        }
        emaAt = k
        val out = raw.copy(
            rate = Math.round(emaRate).coerceIn(-45, 60),
            pitch = Math.round(emaPitch).coerceIn(-30, 30),
            volume = Math.round(emaVol).coerceIn(-18, 18),
        )
        reads[k] = out
        return out
    }
}

/**
 * 这一段由哪副音色念。播放器与预缓存共用。
 *
 * @param name   音色名，可为空
 * @param dialog 名字为空时用它决定取对白还是旁白那副
 * @return null = 现在一副都用不了，这一段念不出来
 */
internal fun voiceFor(name: String, dialog: Boolean, s: Settings, all: List<Voice>, app: App): Voice? {
    val named = name.ifBlank { if (dialog) s.defaultVoice else s.narratorVoice }
    Catalog.byName(all, named)?.let { return it }

    val now = runCatching { app.field.now }.getOrDefault(s)
    val fresh = runCatching { Catalog.ours(now.engines, app.box.custom()) }.getOrDefault(emptyList())
    return Catalog.byName(fresh, named)
}

/**
 * 预缓存：把一章一章的音频先合成到盘上。只写 [com.pagefold.reader.voice.Synth] 的缓存，不经过播放器。
 * 不占场、不动书架上的听到位置、不出通知。调用方是「这一本怎么读」里那颗「备下」键。
 */
object Prep {

    /** 备到哪儿了。[running] = false 时 [ch]/[at] 是上一次停下的地方。 */
    data class Now(
        val running: Boolean = false,
        val book: String = "",
        val ch: Int = -1,
        val at: Int = 0,
        val all: Int = 0,
        val from: Int = -1,
        val to: Int = -1,
        val note: String = "",
    )

    private val _flow = MutableStateFlow(Now())
    val flow: StateFlow<Now> = _flow

    private var job: Job? = null

    /** 场次号。旧的一场收尾时不认自己。 */
    private var gen = 0

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * 开始备这一本的第 [from] 到 [to] 章。已经有一趟在跑就先停掉。
     *
     * @param tune 这本书自己的读法。语气按它算，跟播放时同一份。
     */
    fun start(app: App, feed: Feed, book: String, from: Int, to: Int, s: Settings, tune: String) {
        stop()
        val my = ++gen
        val voices = runCatching { Catalog.ours(s.engines, app.box.custom()) }.getOrDefault(emptyList())
        if (voices.isEmpty()) {
            _flow.value = Now(book = book, note = "还没开音色。去定音里开一路声源。")
            return
        }
        val live = if (tune.isBlank()) s else Tune.apply(s, tune)
        val conc = live.concurrency.coerceIn(1, 10)
        val gapMs = live.reqIntervalMs.coerceIn(0, 5000).toLong()
        val retries = live.retry.coerceIn(0, 5)
        val wait = live.retryDelayMs.coerceIn(200, 5000).toLong()

        val ok = AtomicInteger()
        val bad = AtomicInteger()
        val reused = AtomicInteger()
        _flow.value = Now(true, book, from, 0, 0, from, to, "")
        job = scope.launch {
            try {
                for (c in from..to) {
                    if (!isActive) break
                    val lines = withContext(Dispatchers.IO) { feed.linesOf(c) }
                    if (lines.isEmpty()) continue
                    val sents = withContext(Dispatchers.Default) { Sentences.of(lines) }
                    if (sents.isEmpty()) continue
                    val plan = CuePlan(
                        sents.map { it.text },
                        sents.map { it.dialog },
                        sents.map { it.style },
                    )
                    /* 语气必须按句子先后算一遍：平滑要看上一句，乱序算出来的和播放时不是同一份。 */
                    val reads = List(sents.size) { plan.at(it, live) }
                    val says = List(sents.size) { i ->
                        runCatching {
                            voiceFor(sents[i].voice, sents[i].dialog, live, voices, app)
                        }.getOrNull()
                    }

                    /* 盘上已有的先认出来，链接进这一章的目录；剩下的才排进队列。 */
                    val todo = Channel<Int>(Channel.UNLIMITED)
                    var hit = 0
                    for (i in sents.indices) {
                        val b = sents[i]
                        val v = says[i]
                        val got = if (v == null) null else runCatching {
                            app.synth.cached(app.synth.key(live, v, b.text, reads[i]))
                        }.getOrNull()
                        if (got != null) {
                            runCatching { app.synth.parkOffline(book, c, got, b.text, v?.name.orEmpty()) }
                            hit++
                        } else {
                            todo.trySend(i)
                        }
                    }
                    todo.close()
                    reused.addAndGet(hit)
                    _flow.value = Now(true, book, c, hit, sents.size, from, to, "")
                    val done = AtomicInteger()
                    val work = (0 until conc).map {
                        launch(Dispatchers.IO) {
                            for (i in todo) {
                                val b = sents[i]
                                val read = reads[i]
                                var got = false
                                for (round in 0..retries) {
                                    val v = says[i] ?: break
                                    Gate.spare(gapMs)
                                    if (!isActive) break
                                    /* 预缓存只要播放时会用的那个键，所以不压温度。 */
                                    val r = runCatching {
                                        app.synth.make(
                                            live, v, b.text, read,
                                            mark = com.pagefold.reader.voice.Mark(
                                                book = book, title = feed.book, chapter = c,
                                                chapterTitle = feed.titleOf(c),
                                                offset = b.srcStart.coerceAtLeast(0),
                                            ),
                                        )
                                    }
                                    if (r.isSuccess) {
                                        /* 备下的句子挪进这本书自己的目录，过了七天也不会被扫掉。 */
                                        r.getOrNull()?.let {
                                            runCatching { app.synth.parkOffline(book, c, it, b.text, v.name) }
                                        }
                                        got = true
                                        break
                                    }
                                    if (round < retries) delay(wait)
                                }
                                if (got) ok.incrementAndGet() else bad.incrementAndGet()
                                val n = done.incrementAndGet()
                                _flow.value = _flow.value.copy(at = hit + n)
                            }
                        }
                    }
                    work.forEach { it.join() }
                }
                val miss = bad.get()
                val had = reused.get()
                _flow.value = _flow.value.copy(
                    running = false,
                    note = buildString {
                        append("备好 ${ok.get() + had} 句")
                        if (had > 0) append("，其中 $had 句用了盘上已有的")
                        if (miss > 0) append("，$miss 句没成，播放时会重试。")
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                /* 异常退出时收尾。 */
                if (my == gen && _flow.value.running) {
                    _flow.value = _flow.value.copy(running = false, note = "停了")
                }
            }
        }
    }

    /** 停手。已经合好的句子留在盘上，下次接着用。 */
    fun stop(note: String = "不备了") {
        gen++
        val j = job
        job = null
        j?.cancel()
        if (_flow.value.running) _flow.value = _flow.value.copy(running = false, note = note)
    }
}
