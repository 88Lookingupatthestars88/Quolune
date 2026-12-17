package com.pagefold.reader.voice

import android.content.Context
import com.pagefold.reader.book.Cue
import com.pagefold.reader.book.Reading
import com.pagefold.reader.field.EngineCfg
import com.pagefold.reader.field.Engines
import com.pagefold.reader.field.Settings
import com.pagefold.reader.field.VoiceSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** 一段合成结果：磁盘上的文件 + 容器格式。 */
data class Clip(val file: File, val ext: String)

/** 一段属于哪儿：书 id、书名快照、章号、章名、章内第几个字。外部应用递进来的字没有这些。 */
data class Mark(
    val book: String = "",
    val title: String = "",
    val chapter: Int = -1,
    val chapterTitle: String = "",
    val offset: Int = -1,
) {
    /** 落到盘上的一行。字段里不能带制表符与换行。 */
    fun line(): String = listOf(book, title, chapter.toString(), chapterTitle, offset.toString())
        .joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }

    companion object {
        /** 别的应用绑上来念的那一路。书名为空，但借这一格与「更早留下的段落」分开。 */
        const val OUTSIDE = "\u0001ext"

        /** 读回 [line] 写的那一行。缺项按默认。 */
        fun of(s: String): Mark {
            val p = s.split('\t')
            return Mark(
                book = p.getOrNull(0).orEmpty(),
                title = p.getOrNull(1).orEmpty(),
                chapter = p.getOrNull(2)?.trim()?.toIntOrNull() ?: -1,
                chapterTitle = p.getOrNull(3).orEmpty(),
                offset = p.getOrNull(4)?.trim()?.toIntOrNull() ?: -1,
            )
        }
    }
}

/** 一块音频里铺得出几段：账本留了切点就按切点数，没留就是一段。 */
fun segCountOf(e: LedgerEntry): Int {
    val t = e.text
    if (t.isEmpty()) return 1
    val cuts = e.seams.filter { it in 0..t.length }.distinct()
    var n = 0
    for (k in 0 until cuts.size - 1) {
        var a = cuts[k]
        var b = cuts[k + 1]
        while (b > a && (t[b - 1] == '，' || t[b - 1] == ' ')) b--
        if (b > a) n++
    }
    return n.coerceAtLeast(1)
}

/** 念过的一段：文件名、原文、音色、时间、属于哪儿。 */
data class LedgerEntry(
    val key: String,
    val text: String,
    val voice: String,
    val at: Long,
    val ext: String,
    /** 这一条由试听生成，不属于书中正文。 */
    val trial: Boolean = false,
    /** 合成出来了、还没念过。这种没有声源，只在「合成的段落」里出现。 */
    val pending: Boolean = false,
    val book: String = "",
    /** 书名快照。书从书架上没了以后，库房按它显示。 */
    val title: String = "",
    /** 章号，−1 = 不知道。 */
    val chapter: Int = -1,
    val chapterTitle: String = "",
    /** 章内字符位置，−1 = 不知道。 */
    val offset: Int = -1,
    /** 这一段里各小段在 [text] 里的起点，末项等于 [text] 的长度。空 = 没切开。 */
    val seams: List<Int> = emptyList(),
    /** 这一条是句子表里的一整句。按块记的条目没有这个标记。 */
    val sent: Boolean = false,
)

/** 合成调度。按音色所属的声源分流，几路声源可以同时开着。 */
class Synth(private val ctx: Context, private val sys: SysVoice) {

    private var mimo = MiMo()
    private var cfg: Settings? = null

    /** 每副音色自己那份调法。由 [com.pagefold.reader.App] 接进来。 */
    @Volatile var tunes: com.pagefold.reader.field.VoiceTune? = null

    /** 音频落盘的后缀。内容是 wav 或 mp3，真实格式记在账本的 ext 里。播放走 fd，不看后缀。 */
    private val DISK = "qla"

    /** 念过的段落放 files/clips。正式区：账本指着它，界面上看得见、删掉。 */
    val cacheDir: File get() = File(ctx.filesDir, "clips").apply { mkdirs() }

    /** 合成出来还没念的。念完那一刻才收进 [cacheDir]；留不留由用户在库房里定。 */
    val pendingDir: File get() = File(ctx.filesDir, "pending").apply { mkdirs() }

    /**
     * 一个目录里 key → 文件。目录的 mtime 没变就交上一份。
     *
     * 库房那一屏逐行问「这一段多大」，一行一次 listFiles 就是几百次目录扫描，
     * 整屏要几十秒。这里只扫一次。
     */
    private class DirIdx(val stamp: Long, val map: HashMap<String, File>)
    private val idxCache = HashMap<String, DirIdx>()

    private fun indexOf(dir: File): HashMap<String, File> {
        val stamp = dir.lastModified()
        idxCache[dir.path]?.let { if (it.stamp == stamp) return it.map }
        val m = HashMap<String, File>(256)
        runCatching {
            dir.listFiles()?.forEach { f ->
                if (!f.isFile) return@forEach
                val n = f.name
                val dot = n.lastIndexOf('.')
                if (dot <= 0) return@forEach
                if (n.substring(dot + 1).lowercase() != DISK) return@forEach
                m[n.substring(0, dot).lowercase()] = f
            }
        }
        idxCache[dir.path] = DirIdx(stamp, m)
        return m
    }

    /** 这一段的文件动过（新写、删掉），索引作废。 */
    private fun touch() {
        idxCache.clear()
    }

    /** 备下的音频：文件名 → 文件。 */
    private val offlineAt = java.util.concurrent.ConcurrentHashMap<String, File>()
    @Volatile private var offlineListed = false

    /** 扫一遍 offline 目录，填 [offlineAt]。 */
    private fun offlineIndex() {
        if (offlineListed) return
        offlineListed = true
        runCatching {
            Offline.root(ctx).listFiles()?.forEach { b ->
                if (!b.isDirectory) return@forEach
                b.listFiles()?.forEach { d ->
                    if (!d.isDirectory) return@forEach
                    d.listFiles()?.forEach { f ->
                        if (!f.isFile || f.name.endsWith(".jsonl")) return@forEach
                        if (f.name.endsWith(".met")) return@forEach
                        offlineAt[f.name.lowercase()] = f
                    }
                }
            }
        }
    }

    /**
     * 备下这一段：音频挪进这一章自己的目录，账写进 index.jsonl。
     *
     * 这一段要是「听过的那份」（在 [cacheDir]），就建一条硬链接过去、原文件留着：
     * 两边各删各的，删听过的那些不会把备下的连带删掉。
     */
    fun parkOffline(bookId: String, ch: Int, clip: Clip, text: String, voice: String) {
        if (bookId.isBlank()) return
        val f = clip.file
        if (!f.isFile) return
        /* 已经在这一章的目录里就不必再记一行账。 */
        val home = runCatching { Offline.dir(ctx, bookId, ch).canonicalPath }.getOrNull()
        if (home != null && runCatching { f.parentFile?.canonicalPath }.getOrNull() == home) {
            offlineListed = true
            offlineAt[f.name.lowercase()] = f
            return
        }
        val heard = runCatching { f.parentFile?.canonicalPath == cacheDir.canonicalPath }
            .getOrDefault(false)
        val dst = Offline.park(ctx, bookId, ch, f, text, voice, keep = heard) ?: return
        offlineListed = true
        offlineAt[dst.name.lowercase()] = dst
    }

    /* 账本文件声明在 init 上面。 */
    private val ledgerFile = File(ctx.filesDir, "clips.json")
    private val ledgerBak = File(ctx.filesDir, "clips.json.bak")
    private val gson = com.google.gson.Gson()
    private var ledgerMem: MutableList<LedgerEntry>? = null
    /** 账本读不出来的那一次。读坏和「本来就没有」要分开：当成空账本写回去，条目的原文就没了。 */
    private var ledgerBroken = false

    /** 正在按句切分的块，键 → 开始的时刻。切完之前库房不列它。 */
    private val cutting = java.util.concurrent.ConcurrentHashMap<String, Long>()


    /** 账本只有一份。两三路合成同时记账、界面同时在读，读改写都要过这把锁。 */
    private val bookLock = Any()

    /** 记账用的线程。不占播放那条。 */
    private val house = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    /**
     * 合成规则的版本。
     *
     * 抬一格会清空 clips 目录与账本，只有「同一个 key 会产出不一样的声音」才抬。
     * 改参数（语速、音调、模型）不用抬：那些都进 key。
     */
    private val CLIP_REV = 3

    /** 电平归一化的版本。只有把声音改成另一个电平才抬。 */
    private val LEVEL = 1

    /** 本机引擎单句合成的等待上限。 */
    private val SYS_WAIT = 15_000L

    /** 账本里一条原文最多留这么多字。块本身不超过六百字，够用。 */
    private val TEXT_CAP = 600

    /** 旧账里由扫目录补出来的那一类条目写的字，认不出是哪一段。 */
    private val LEGACY_BLANK = "（早先念的一段，没留下字）"

    /** 把 rev 抬格前的音频清一次。 */
    private fun cleanOnce() = runCatching {
        val mark = File(ctx.filesDir, "clips.rev")
        val was = mark.takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull() ?: 0
        if (was >= CLIP_REV) return@runCatching
        cacheDir.listFiles()?.forEach { if (it.isFile) it.delete() }
        ledgerMem = mutableListOf()
        runCatching { ledgerFile.delete() }
        runCatching { ledgerBak.delete() }
        mark.writeText(CLIP_REV.toString())
    }

    /**
     * 清掉半截的本机引擎音频。引擎边合成边写，写的时候 wav 头里没有长度，
      * 正常音频都被 [Wav.fix] 补过，「头里没长度、文件又小」就是没写完的。只清一次。
     */
    private fun sweepHalf() = runCatching {
        val mark = File(ctx.filesDir, "clips.half")
        if (mark.exists()) return@runCatching
        listOf(cacheDir, pendingDir).forEach { dir ->
            dir.listFiles()?.forEach { f ->
                if (!f.isFile || !f.name.endsWith(".wav", true)) return@forEach
                if (f.length() >= 40_000L) return@forEach
                if (half(f)) f.delete()
            }
        }
        mark.writeText("1")
    }

    /** 这个 wav 头里 data 的长度没写：0、负数，或者比文件本身还长。 */
    private fun half(f: File): Boolean {
        val head = runCatching {
            f.inputStream().use { s -> ByteArray(minOf(64L, f.length()).toInt()).also { s.read(it) } }
        }.getOrNull() ?: return false
        if (head.size < 12) return true
        if (head[0] != 'R'.code.toByte() || head[1] != 'I'.code.toByte()) return false
        var i = 12
        var guard = 0
        while (i + 8 <= head.size && guard++ < 8) {
            val id = String(head, i, 4, Charsets.US_ASCII)
            val size = (head[i + 4].toInt() and 0xFF) or ((head[i + 5].toInt() and 0xFF) shl 8) or
                ((head[i + 6].toInt() and 0xFF) shl 16) or ((head[i + 7].toInt() and 0xFF) shl 24)
            if (id == "data") return size <= 0 || i + 8L + size > f.length()
            if (size < 0 || i + 8 + size > head.size) return false
            i += 8 + size + (size and 1)
        }
        return false
    }

    /**
     * 合成的段落过了这么多天就删。0 或负数 = 一直留。
     *
     * @return 删掉的条数。只是清缓存，书、句子、派角都不动
     */
    fun sweepKeep(days: Int): Int {
        if (days <= 0) return 0
        val now = System.currentTimeMillis()
        val cut = now - days * 24L * 3600 * 1000
        /* 没念过的那几条只是等着念的中间物，比念过的先清：留多久那是给听得到的段落定的。 */
        val cutHold = now - minOf(days, 3) * 24L * 3600 * 1000
        /* 按 ledger 算：念过的按记账时刻，还没念的按落盘时刻，一本书都不漏。 */
        val old = synchronized(bookLock) {
            ledger().filter { if (it.pending) it.at in 1 until cutHold else it.at in 1 until cut }
                .map { it.key }
        }
        if (old.isEmpty()) return 0
        /* 分批放锁：整批拿着锁删，播放那边要一直等它。 */
        old.chunked(64).forEach { part -> dropAll(part) }
        return old.size
    }

    /** 清掉一小时前还没写完的临时文件。进程被杀、断电会留下这些半截货。 */
    private fun sweepParts() = runCatching {
        val cut = System.currentTimeMillis() - 3600_000L
        listOf(cacheDir, pendingDir).forEach { dir ->
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.contains(".part") && f.lastModified() < cut) f.delete()
            }
        }
        /* 拼接件播完就删，漏下的在这儿收掉；它不该待在账本目录里。 */
        File(ctx.cacheDir, "join").listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < cut) f.delete()
        }
        File(ctx.cacheDir, "asm").listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < cut) f.delete()
        }
        pendingDir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.startsWith("join-")) f.delete()
        }
    }

    init {
        cleanOnce()
        sweepParts()
        sweepHalf()
    }

    fun sync(s: Settings) {
        // 播放时每一句都会走到这儿。设置没换过就直接回头。
        if (cfg === s) return
        val m = Engines.first(s.engines, VoiceSource.MIMO)
        val base = m?.base?.ifBlank { null } ?: s.mimoBase
        val key = if (m?.key?.isNotBlank() == true) m.key else s.mimoKey
        val old = cfg
        if (old == null || old.mimoKey != key || old.mimoBase != base) {
            mimo = MiMo(base, key)
        }
        mimo.appCtx = ctx
        mimo.extra = emptyList()
        cfg = s
    }

    /** 这一段走哪副声源：先按音色的 engine 找声源 id，再按声源类型找，最后取第一路开着的。 */
    private fun route(s: Settings, v: Voice): EngineCfg? {
        s.engines.firstOrNull { it.id == v.engine }?.let { return it }
        val src = runCatching { VoiceSource.valueOf(v.engine.uppercase()) }.getOrNull()
        if (src != null) Engines.first(s.engines, src)?.let { return it }
        return Engines.open(s.engines).firstOrNull()
    }

    /** 这一句该走哪套协议。 */
    private fun protocolOf(s: Settings, v: Voice): String =
        route(s, v)?.protocol ?: when (v.engine.lowercase()) {
            "system" -> "system"
            else -> "mimo"
        }

    /**
     * 不同音色、不同段落判定分开，换音色或调子要换音频。
     *
     * 语速和音调不进指纹，它们由播放器设，同一段音频能按任何速度放。
     * [bakeSpeed] / [bakePitch] 是烘进声音里的那一份（对外当朗读引擎时才有），它得进。
     */
    private fun fingerprint(
        s: Settings,
        v: Voice,
        r: Reading?,
        bakeSpeed: Int,
        bakePitch: Int,
    ): String = buildString {
        append(v.engine).append('/').append(v.kind).append('/').append(v.param)
        // 模型进指纹，换模型要另起一条缓存。
        append('/').append(route(s, v)?.modelOr().orEmpty())
        append("/b=").append(bakeSpeed).append(',').append(bakePitch)
        val vt = tunes?.of(v.id) ?: com.pagefold.reader.field.Vt()
        if (tunes?.has(v.id) == true) {
            append("/v=").append(vt.volume).append(',').append(vt.mood).append(',').append(vt.lang)
            append(',').append(vt.bright).append(',').append(vt.soft).append(',').append(vt.clear)
            append(',').append(vt.fx).append(',').append(vt.dialect).append(',').append(vt.silence)
            append(',').append(vt.temp).append(',').append(vt.boost).append(',').append(vt.norm)
        }
        if (r != null) {
            /* 语速不进指纹：它在播放器上设，同一段音频能按任何速度放。 */
            append('/').append(r.pitch).append(',').append(r.volume)
            append('/').append(r.style)
        }
    }

    fun key(
        s: Settings,
        v: Voice,
        text: String,
        r: Reading?,
        bakeSpeed: Int = 100,
        bakePitch: Int = 100,
        extra: String = "",
    ): String {
        /* rev 与 LEVEL 都进 key，抬了就换用新音频。抬 CLIP_REV 会连账本一起清掉，
         * 那是另一件事。 */
        val raw = fingerprint(s, v, r, bakeSpeed, bakePitch) + "|" + text + "|r=$CLIP_REV|l=$LEVEL|" + extra
        val md = MessageDigest.getInstance("MD5").digest(raw.toByteArray())
        return md.joinToString("") { "%02x".format(it) }
    }

    fun cached(key: String): Clip? {
        offlineIndex()
        /* 先认备下的那一份。 */
        val name = "$key.$DISK".lowercase()
        val off = offlineAt[name]
        if (off != null) {
            if (sound(off)) return Clip(off, DISK)
            offlineAt.remove(name)
            runCatching { off.delete() }
        }
        /* 再看还没念的那一份：命中就省一次合成。 */
        for (dir in listOf(pendingDir, cacheDir)) {
            val f = File(dir, "$key.$DISK")
            if (!f.exists()) continue
            if (sound(f)) return Clip(f, DISK)
            /* 坏文件当场烧掉，让调用方重新合成，不留着反复播。 */
            runCatching { f.delete() }
        }
        return null
    }

    /** 返回该块的全部分段文件，按序号排列；缺段时返回 null。 */
    private fun pieceFiles(key: String): List<File>? {
        val pre = "${key.lowercase()}#"
        val got = HashMap<Int, File>()
        for (dir in listOf(cacheDir, pendingDir)) {
            indexOf(dir).forEach { (k, f) ->
                if (!k.startsWith(pre)) return@forEach
                val i = k.substring(pre.length).toIntOrNull() ?: return@forEach
                if (i !in got) got[i] = f
            }
        }
        if (got.isEmpty()) return null
        val out = ArrayList<File>(got.size)
        for (i in 0 until got.size) out.add(got[i] ?: return null)
        return out
    }

    /**
     * 将分段文件拼接为播放用文件，缓存于 cacheDir/asm。
     * 分段的增删由 [dropAsm] 作废该缓存。
     */
    private fun assemble(key: String, parts: List<File>): File? {
        val dir = File(ctx.cacheDir, "asm").apply { mkdirs() }
        val dst = File(dir, "${key.lowercase()}.$DISK")
        if (dst.isFile && dst.length() > 512) return dst
        return runCatching {
            val head = parts[0].inputStream().use { s -> ByteArray(4).also { s.read(it) } }
            val wav = String(head, Charsets.US_ASCII) == "RIFF"
            val tmp = File(dir, dst.name + "." + System.nanoTime().toString(36) + ".part")
            if (wav) {
                val bytes = Wav.join(parts.map { it.readBytes() }, null) ?: return null
                tmp.writeBytes(bytes)
            } else {
                tmp.outputStream().use { o ->
                    parts.forEach { p -> p.inputStream().use { it.copyTo(o) } }
                }
            }
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, true)
                tmp.delete()
            }
            dst.takeIf { it.length() > 512 }
        }.getOrNull()
    }

    /** 删除该块的整块拼接缓存。 */
    private fun dropAsm(key: String) {
        val k = key.lowercase().substringBeforeLast('#')
        runCatching { File(File(ctx.cacheDir, "asm"), "$k.$DISK").delete() }
    }

    /** 判断这个文件是不是一段完整、能播的音频。 */
    private fun sound(f: File): Boolean {
        if (!f.isFile) return false
        val n = f.length()
        if (n < 512) return false
        val head = runCatching { f.inputStream().use { s -> ByteArray(12).also { s.read(it) } } }
            .getOrNull() ?: return false
        if (head.size < 12) return false

        val riff = head[0] == 'R'.code.toByte() && head[1] == 'I'.code.toByte() &&
            head[2] == 'F'.code.toByte() && head[3] == 'F'.code.toByte()

        // mp3 / 其它容器：只认「不像一段人声」的明显坏法（错误页、空壳）。
        if (!riff) {
            if (head[0] == '<'.code.toByte()) return false          // 回了一段 HTML
            if (head[0] == '{'.code.toByte()) return false          // 回了一段 JSON
            return true
        }
        if (head[8] != 'W'.code.toByte() || head[9] != 'A'.code.toByte()) return false

        val b = runCatching { f.readBytes() }.getOrNull() ?: return false
        var i = 12
        var at = -1
        var len = -1
        var guard = 0
        while (i + 8 <= b.size && guard++ < 64) {
            val id = String(b, i, 4, Charsets.US_ASCII)
            val size = (b[i + 4].toInt() and 0xFF) or ((b[i + 5].toInt() and 0xFF) shl 8) or
                ((b[i + 6].toInt() and 0xFF) shl 16) or ((b[i + 7].toInt() and 0xFF) shl 24)
            /* data 的长短写在头里，边合成边回的服务写的时候还不知道有多长，填的是占位。 */
            if (id == "data") { at = i + 8; len = size; break }
            if (size < 0) return false
            i += 8 + size + (size and 1)
        }
        if (at < 0) return false
        // 没长度可用时（占位 0、负数、比文件还长），按文件余下来的算。
        val claim = at.toLong() + maxOf(0, len)
        val real = if (len <= 0 || claim > n) n - at else len.toLong()
        if (real <= 256L) return false
        // 声称的长度与实际对得上时，多出来的尾巴不能太长，那是后面被塞了别的东西。
        if (len > 0 && claim <= n && n - claim > 32L * 1024) return false
        return true
    }

    /**
     * 把一段字节落成缓存文件。六个服务分支都走这里。
     *
     * @param gain wav 的电平，百分数。各家回来的响度差得远，这里拉齐到同一个基准再按它增减。
     */
    private fun land(k: String, ext: String, bytes: ByteArray, gain: Int = 100): File {
        /* wav 的头补齐：边合成边回的那几家，data 长度是占位，播放器按它解析会判坏。 */
        val body = if (ext == "wav") Wav.fix(bytes) else bytes
        if (body.size < 512) throw java.io.IOException("只回了 ${body.size} 字节，不像一段声音")
        val dst = File(pendingDir, "$k.$DISK")
        val tmp = File(pendingDir, "$k." + System.nanoTime().toString(36) + ".part")
        try {
            tmp.writeBytes(body)
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, true)
                tmp.delete()
            }
        } catch (e: Throwable) {
            runCatching { tmp.delete() }
            throw e
        }
        if (!sound(dst)) {
            runCatching { dst.delete() }
            throw java.io.IOException("这一段没合成完整，重来")
        }
        touch()
        return dst
    }

    /**
     * 把落盘的这一段归一成 16 位 PCM wav：响度拉到同一基准，mp3 先解码。
     * 失败就原样返回，不拦住这一段。
     */
    private fun normal(f: File, ext: String, pct: Int): File? {
        if (ext == "wav") {
            val b = f.readBytes()
            val out = Wav.level(Wav.fix(b), pct)
            if (out !== b) f.writeBytes(out)
            return f
        }
        val raw = runCatching { com.pagefold.reader.play.Pcm.read(f) }.getOrNull() ?: return null
        if (raw.pcm.isEmpty()) return null
        val out = Wav.level(Wav.pcm(raw.pcm, raw.rate, raw.channels), pct)
        f.writeBytes(out)
        return f
    }

    /**
* 合成一段。先查缓存。
*
* @param r     这段怎么念（旁白/对白/耳语…）
* @param one   一次性的调法。试听传这个：听到的是手上还没存的数，不是上一次存下的。
* @param bakeSpeed 把快慢烘进声音里，给「Quolune 当手机朗读引擎」那条路用。
*/
    suspend fun make(
        s: Settings,
        v: Voice,
        text: String,
        r: Reading?,
        force: Boolean = false,
        /* 一次性的调法。试听传这个：听到的是手上还没存的数，不是上一次存下的。 */
        one: com.pagefold.reader.field.Vt? = null,
        /* 把快慢烘进声音里，给「Quolune 当手机朗读引擎」那条路用。播放时由播放器设，不烘。 */
        bakeSpeed: Int = 100,
        bakePitch: Int = 100,
        /* 这一段属于哪儿。传给下一句、库房分组都用它。 */
        mark: Mark = Mark(),
        /* 各段在 text 中的起点（seams）与章内偏移（offs）。 */
        seams: List<Int> = emptyList(),
        offs: List<Int> = emptyList(),
        /* 每一段是不是对白，传给切句用。 */
        dlg: List<Boolean> = emptyList(),
    ): Clip {
        sync(s)
        val k = key(s, v, text, r, bakeSpeed, bakePitch,
            one?.let { "u=${it.volume},${it.mood},${it.temp}" }.orEmpty())
        /* force = 试听时用：绕开缓存，逼它真去问一次。 */
        if (!force) cached(k)?.let { return it }

        /* 语速不进合成：播放器放的时候设，换速度不必重念。音高改不了，只能进合成。 */
        val mine = one ?: tunes?.let { t -> if (t.has(v.id)) t.of(v.id) else null }
        val own = mine ?: com.pagefold.reader.field.Vt(volume = 100, mood = "")
        val sp = bakeSpeed.coerceIn(50, 300)
        /* 这一块的语气音高叠在声源自己那一格上。播放器改不了音高，只能烘进声音里。 */
        val pitchPct = (bakePitch + (r?.pitch ?: 0)).coerceIn(50, 200)
        val volPct = own.volume.coerceIn(50, 200)

        var ext: String
        val file: File
        // 按协议分流，不按 engine 字符串。engine 可能是某一副声源的 id。
        val proto = protocolOf(s, v)
        /* 模型不对就不发请求。小米那套口收到不认识的 model 不报错。 */
        val eng = route(s, v)
        if (proto != "system") {
            // 拦截用真正会发的那个名字，不是声源格子上那个。
            // 设计、克隆音色各走各的模型，三者可能都不同。
            val used = if (proto == "mimo") MiMo.modelFor(v, eng) else eng?.modelOr().orEmpty()
            val role = if (proto == "mimo" && (v.kind == "design" || v.kind == "clone")) v.kind else ""
            /* 拦下来的理由原样带出去，别在这一层再压成一句话。 */
            Why.check(used, proto, role)?.let { throw IllegalStateException("不能合成：$it") }
        }
        when (proto) {
            "volc" -> {
                // 火山豆包：自己的口，自己的 resource id，自己的 speaker。
                // 音调在这一家的 post_process 里，不在 audio_params 里。
                val e = route(s, v) ?: throw java.io.IOException("这个声源不在了，去定音里重新挑一副")
                val bytes = Volc.mp3(
                    base = e.base ?: "",
                    key = e.key ?: "",
                    model = e.modelOr(),
                    text = text,
                    speaker = v.param.ifBlank { v.name },
                    speed = (sp / 100f).coerceIn(0.5f, 2f),
                    loudness = (volPct / 100f).coerceIn(0.5f, 2f),
                    pitch = grade(pitchPct, 12),
                    mood = moodOf(s, v, r),
                    dialect = own.dialect,
                    silenceMs = own.silence,
                )
                file = land(k, "mp3", bytes)
                ext = "mp3"
            }
            "minimax" -> {
                // MiniMax：自己的口，音频回来是十六进制。
                // voice_setting 里四格都是它真认的：speed / vol / pitch / emotion。
                val e = route(s, v) ?: throw java.io.IOException("这个声源不在了，去定音里重新挑一副")
                val bytes = MiniMax.mp3(
                    base = e.base ?: "",
                    key = e.key ?: "",
                    model = e.modelOr(),
                    text = text,
                    voiceId = v.param.ifBlank { v.name },
                    speed = (sp / 100f).coerceIn(0.5f, 2f),
                    style = moodOf(s, v, r),
                    pitch = grade(pitchPct, 12),
                    vol = (volPct / 100f).coerceIn(0.1f, 10f),
                    // 三根效果器：界面上是 0–200、100 不动；这家要 −100…100、0 不动。
                    bright = own.bright.coerceIn(0, 200) - 100,
                    soft = own.soft.coerceIn(0, 200) - 100,
                    clear = own.clear.coerceIn(0, 200) - 100,
                    fx = own.fx,
                    boost = own.boost,
                    norm = own.norm,
                )
                file = land(k, "mp3", bytes)
                ext = "mp3"
            }
            "bailian" -> {
                // 阿里百炼：JSON 里给一个音频地址，要再下一次。
                // 这家的 input 只有文字、音色、语种三样，快慢和音调只能交给播放器。
                val e = route(s, v) ?: throw java.io.IOException("这个声源不在了，去定音里重新挑一副")
                val bytes = Bailian.mp3(
                    base = e.base ?: "",
                    key = e.key ?: "",
                    model = e.modelOr(),
                    text = text,
                    voice = v.param.ifBlank { v.name },
                    speed = (sp / 100f).coerceIn(0.5f, 2f),
                    lang = own.lang,
                )
                file = land(k, "mp3", bytes)
                ext = "mp3"
            }
            "system" -> {
                /* 引擎往临时名里写，写完才改名。param 空会落回系统默认引擎，[SysVoice.file] 拦自环。 */
                val tmp = File(pendingDir, "$k." + System.nanoTime().toString(36) + ".part.wav")
                val target = v.param.ifBlank { s.sysVoice }
                sys.file(text, target, sp, pitchPct, tmp, waitMs = SYS_WAIT)
                val bytes = runCatching { tmp.readBytes() }.getOrDefault(ByteArray(0))
                runCatching { tmp.delete() }
                file = land(k, "wav", bytes, volPct)
                ext = "wav"
            }
            "deepseek" -> {
                // DeepSeek：自己的口，回来是 24 kHz 单声道 wav。没有语速这一格，快慢交给播放器。
                val e = route(s, v) ?: throw java.io.IOException("这个声源不在了，去定音里重新挑一副")
                val bytes = Deepseek.wav(
                    base = e.base ?: "",
                    key = e.key ?: "",
                    text = text,
                    voice = v.param.ifBlank { v.name },
                )
                file = land(k, "wav", bytes, volPct)
                ext = "wav"
            }
            "speech" -> {
                // 标准口：POST /v1/audio/speech，直接回音频。没有这一支，填 OpenAI 的地址也念不出声。
                val e = route(s, v) ?: throw java.io.IOException("这个声源不在了，去定音里重新挑一副")
                val model = e.modelOr()
                val silicon = com.pagefold.reader.field.Caps.isSilicon(model)
                val bytes = Speak.mp3(
                    base = e.base ?: "",
                    key = e.key ?: "",
                    model = model,
                    text = text,
                    voice = v.param.ifBlank { v.name },
                    speed = (sp / 100f).coerceIn(0.25f, 4f),
                    extra = emptyList(),
                    // 增益是硅基独有的一格，-10…10 dB。界面上是百分数，这里折算。
                    gain = if (silicon) (volPct - 100) / 5f else null,
                    // instructions 只有 gpt-4o 那几个认，别家发过去是废字段。
                    instructions = if (model.lowercase().contains("gpt-4o")) moodOf(s, v, r) else null,
                )
                file = land(k, "mp3", bytes)
                ext = "mp3"
            }
            else -> {
                // MiMo：音频在 chat/completions 的 message.audio 里
                val bytes = mimo.wav(
                    text = text,
                    voice = v,
                    instruction = null,
                    // 采样温度 0.00–1.00。超过 1 对面直接 400。
                    temperature = (own.temp.coerceIn(0, 100) / 100f),
                    cfg = eng,
                    /* 这一家没有数值的 speed / pitch 字段。 */
                    speed = sp,
                    pitch = pitchPct,
                    mood = moodOf(s, v, r),
                )
                file = land(k, "wav", bytes, volPct)
                ext = "wav"
            }
        }
        /* 每句音频都拉到同一个响度，统一存成 wav，播放时同格式才拼得起来。 */
        val tuned = runCatching { normal(file, ext, volPct) }.getOrNull()
        if (tuned != null) ext = "wav"

        /* 原文、这一段的音色、属于哪儿各留一份：文件名是哈希，反推不回来，列出来要用它们。 */
        runCatching {
            File(pendingDir, "$k.txt").writeText(text.take(TEXT_CAP))
            File(pendingDir, "$k.who").writeText(v.name)
            if (mark.book.isNotEmpty()) {
                File(pendingDir, "$k.at").writeText(mark.line())
            }
        }
        /* 合成成功就入账：库房看的就是这本账，不等念到它。 */
        if (mark.book.isNotEmpty()) {
            /* 按块合成（带 seams）时按句切成条；别的应用递进来的短句整条记。 */
            val cuts = if (mark.chapter >= 0 && seams.size >= 2) {
                runCatching { Cut.seamsOf(text, seams, dlg) }.getOrNull().orEmpty()
            } else emptyList()
            val rows = when {
                cuts.size > 1 -> cuts
                mark.chapter >= 0 && text.isNotEmpty() -> listOf(0, text.length)
                else -> seams
            }
            val willCut = mark.chapter >= 0 && cuts.size > 2
            if (willCut) cutting[k] = System.currentTimeMillis()
            runCatching {
                synchronized(bookLock) {
                    note(k, text, v.name, ext, mark, false, rows)
                }
            }
            if (willCut) {
                house.launch {
                    try {
                        runCatching { cutLater(k, file, text, v.name, ext, mark, seams, offs, cuts) }
                    } finally {
                        cutting.remove(k)
                    }
                }
            }
        }
        return Clip(file, ext)
    }

    /**
     * 合成之后在后台按句切分：切出来的每句一份文件，账本按句记。
     * 切不开就留着整块那一条，播放不受影响。
     */
    private fun cutLater(
        key: String,
        file: File,
        text: String,
        voice: String,
        ext: String,
        mark: Mark,
        seams: List<Int>,
        offs: List<Int>,
        cuts: List<Int>,
    ) {
        if (cuts.size < 3) return
        val k = key.lowercase()
        /* 源可能还在待念区，也可能被搬到正式区或备下的目录。 */
        offlineIndex()
        val src = listOf(
            file,
            File(pendingDir, "$k.$DISK"),
            File(cacheDir, "$k.$DISK"),
        ).firstOrNull { it.isFile }
            ?: offlineAt["$k.$DISK"]?.takeIf { it.isFile }
            ?: return
        val ms = ArrayList<Long>(cuts.size)
        val parts = runCatching { Cut.cut(src, text, cuts, pendingDir, key, ms) }.getOrNull() ?: return
        if (parts.size != cuts.size - 1) return
        val offList = Cut.mapOffs(cuts, seams, offs)
        runCatching {
            File(pendingDir, "$key.segs").writeText(
                buildString {
                    var at = 0L
                    for (i in 0 until cuts.size - 1) {
                        at += ms.getOrElse(i) { 1L }
                        append(cuts[i]).append('\t').append(cuts[i + 1]).append('\t').append(at).append('\n')
                    }
                }
            )
        }
        synchronized(bookLock) {
            notePieces(key, text, voice, ext, mark, parts, cuts, offList)
        }
        /* 备下的整块源不参与播放，直接清掉；待念区与正式区的留着，念完由 keepPieces 收。 */
        val off = offlineAt.remove("$k.$DISK")
        if (off != null && off.absolutePath == src.absolutePath) runCatching { off.delete() }
        dropAsm(key)
        touch()
    }

    /**
     * 一块切成了几段：每段各记一条，键是「块 key#序号」，各自一份文件。
     * 整块那一条和旧的分段从账上摘掉；旧分段的文件删掉，整块文件留给正在播的那一场。
     */
    private fun notePieces(
        key: String,
        text: String,
        voice: String,
        ext: String,
        mark: Mark,
        parts: List<File>,
        seams: List<Int>,
        offs: List<Int>,
    ) {
        val list = ledgerLoad()
        val dead = ArrayList<String>(4)
        val fresh = HashSet<String>(parts.size * 2)
        val at = System.currentTimeMillis()
        val n = minOf(parts.size, seams.size - 1)
        for (i in 0 until n) {
            val a = seams[i]
            val b = seams[i + 1]
            val raw = text.substring(a, b)
            /* 段落间补入的逗号不在段文本中显示。 */
            val body = raw.trimEnd('，', ' ').ifBlank { raw }.ifBlank { "（空）" }
            val pk = "$key#$i"
            list.removeAll { it.key == pk }
            val off = offs.getOrNull(i) ?: -1
            if (mark.chapter >= 0 && off >= 0) {
                val end = off + (b - a)
                list.removeAll { old ->
                    if (old.book != mark.book || old.chapter != mark.chapter || old.trial) {
                        return@removeAll false
                    }
                    if (old.offset < 0) return@removeAll false
                    if (old.key in fresh) return@removeAll false
                    val oldEnd = old.offset + old.text.length
                    /* 只清被这一句完整盖住、原文也在这块里的旧条。 */
                    val hit = old.offset >= off && oldEnd <= end &&
                        old.text.isNotBlank() && text.contains(old.text)
                    if (hit) dead += old.key
                    hit
                }
            }
            fresh += pk
            list.add(
                0,
                LedgerEntry(
                    key = pk,
                    text = body.take(TEXT_CAP),
                    voice = voice,
                    at = at,
                    ext = ext,
                    book = mark.book,
                    title = mark.title,
                    chapter = mark.chapter,
                    chapterTitle = mark.chapterTitle,
                    offset = off,
                )
            )
        }
        /* 整块条目和这一块旧的分段都不再单独存在。 */
        val stale = list.filter { e ->
            e.key == key || (e.key.startsWith("$key#") && e.key !in fresh)
        }
        if (stale.isNotEmpty()) {
            list.removeAll(stale)
            stale.forEach { e -> if (e.key != key) runCatching { purge(e.key) } }
        }
        dead.forEach { k -> runCatching { purge(k) } }
        ledgerSave(list)
    }


    /** 这一句的调门词。三层往下掉：这一副自己调的 → 这一段判定出来的 → 全局那一档。 */
    private fun moodOf(s: Settings, v: Voice, r: Reading?): String {
        val own = tunes?.let { t -> if (t.has(v.id)) t.of(v.id).mood else null }
        if (!own.isNullOrBlank()) return own
        if (r == null) {
            val t = s.style.trim()
            return if (t == "平静" || t == "无") "" else t.take(4)
        }
        return Cue.say(r.style.ifBlank { s.style })
    }

    /** 百分数的音调 → 各家那个整数刻度。MiniMax 和火山都是 −12…12，0 是原调。 */
    private fun grade(pct: Int, span: Int): Int =
        Math.round((pct.coerceIn(50, 200) - 100) / 100f * span).coerceIn(-span, span)

    // ── 账本 ────────────────────────────────────────────────

    /** 把账本里不能用的行剔掉。 */
    private fun ledgerClean(raw: List<LedgerEntry?>?): MutableList<LedgerEntry> {
        val out = ArrayList<LedgerEntry>((raw?.size ?: 0).coerceAtLeast(8))
        raw?.forEach { e ->
            if (e == null) return@forEach
            // 没有 key 的条目指不到任何文件，留着只会崩。key 里带分隔符的也不能要。
            val key = e.key.orEmpty()
            if (key.isBlank() || key.contains('/') || key.contains('\\')) return@forEach
            /* 没有字的条目不上账：认不出是哪一段，也没法让他知道自己删的是什么。 */
            if (e.text.isNullOrBlank()) return@forEach
            /* 早年扫目录补进来的条目一并清掉，不看 voice。 */
            if (e.text == LEGACY_BLANK) return@forEach
            val ext = e.ext.orEmpty().lowercase().ifBlank { DISK }
            if (ext != "wav" && ext != "mp3" && ext != DISK) return@forEach
            out.add(
                e.copy(
                    key = key,
                    text = e.text.orEmpty(),
                    voice = e.voice.orEmpty(),
                    ext = ext,
                    at = if (e.at > 0L) e.at else 0L,
                )
            )
        }
        return out
    }

    /** 把 JSON 原文读成条目。 */
    private fun ledgerParse(raw: String): List<LedgerEntry>? {
        val arr = runCatching {
            com.google.gson.JsonParser.parseString(raw).asJsonArray
        }.getOrNull() ?: return null
        val out = ArrayList<LedgerEntry>(arr.size())
        arr.forEach { el ->
            val o = runCatching { el.asJsonObject }.getOrNull() ?: return@forEach
            fun str(k: String): String {
                val v = o.get(k) ?: return ""
                if (v.isJsonNull) return ""
                return runCatching { v.asString }.getOrDefault("")
            }
            fun num(k: String): Long {
                val v = o.get(k) ?: return 0L
                if (v.isJsonNull) return 0L
                return runCatching { v.asLong }.getOrDefault(0L)
            }
            val key = str("key")
            if (key.isBlank()) return@forEach
            out.add(
                LedgerEntry(
                    key = key,
                    text = str("text"),
                    voice = str("voice"),
                    at = num("at"),
                    ext = str("ext").ifBlank { "wav" },
                    trial = runCatching {
                        val v = o.get("trial")
                        v != null && !v.isJsonNull && v.asBoolean
                    }.getOrDefault(false),
                    book = str("book"),
                    title = str("title"),
                    chapter = num("chapter").toInt(),
                    chapterTitle = str("chTitle"),
                    offset = num("offset").toInt(),
                    seams = runCatching {
                        val v = o.get("seams")
                        if (v == null || v.isJsonNull || !v.isJsonArray) emptyList()
                        else v.asJsonArray.map { it.asInt }
                    }.getOrDefault(emptyList()),
                    sent = runCatching {
                        val v = o.get("sent")
                        v != null && !v.isJsonNull && v.asBoolean
                    }.getOrDefault(false),
                )
            )
        }
        return out
    }

    private fun ledgerLoad(): MutableList<LedgerEntry> {
        ledgerMem?.let { return it }
        if (!ledgerFile.exists()) {
            val empty = mutableListOf<LedgerEntry>()
            ledgerMem = empty
            return empty
        }
        val raw = runCatching { ledgerFile.readText() }.getOrNull()
        var parsed = raw?.let { ledgerParse(it) }
        /* 正文那份读不出来，就试备份。 */
        if (parsed == null) {
            parsed = runCatching { ledgerBak.readText() }.getOrNull()?.let { ledgerParse(it) }
        }
        if (parsed == null) {
            val save = File(ctx.filesDir, "clips.broken." + System.currentTimeMillis() + ".json")
            runCatching { ledgerFile.copyTo(save, overwrite = true) }
            ledgerBroken = true
            val empty = mutableListOf<LedgerEntry>()
            ledgerMem = empty
            return empty
        }
        /* 先挪文件，再剔条目，剔完就不知道是哪几个文件了。 */
        val list = ledgerClean(parsed)
        ledgerMem = list
        // 剔掉过东西就立刻写回：坏行留在盘上，每开一次应用都要再洗一遍。
        if (parsed.size != list.size) ledgerWrite(list)
        return list
    }

    /** 落盘那一份归它管，两次写不同时进临时文件。 */
    private val writeLock = Any()

    /** 先写临时文件再改名。写到一半断电，也不会留下半截 JSON。 */
    private fun ledgerWrite(list: List<LedgerEntry>) {
        val json = gson.toJson(list)
        synchronized(writeLock) {
            runCatching {
                val tmp = File(ctx.filesDir, "clips.json.tmp")
                tmp.writeText(json)
                if (ledgerFile.exists()) runCatching { ledgerFile.copyTo(ledgerBak, overwrite = true) }
                if (!tmp.renameTo(ledgerFile)) {
                    ledgerFile.writeText(json)
                    tmp.delete()
                }
            }
        }
    }

    /** 待落盘的那一份。合成一句写一次整本账本太频，攒一会儿再写。 */
    private var savePending: List<LedgerEntry>? = null
    private var saveJob: kotlinx.coroutines.Job? = null

    private fun ledgerSave(list: List<LedgerEntry>) {
        synchronized(bookLock) {
            // 写进去的也过一遍：坏行不该有机会落到盘上。
            val safe = ledgerClean(list)
            ledgerMem = safe
            savePending = ArrayList(safe)
            if (saveJob?.isActive == true) return
            saveJob = house.launch {
                while (true) {
                    delay(1200)
                    val s = synchronized(bookLock) { savePending.also { savePending = null } } ?: break
                    ledgerWrite(s)
                    if (synchronized(bookLock) { savePending == null }) break
                }
            }
        }
    }

    /**
     * 一段念完了，记账。
     *
     * 合成出来还没念的不进「念过的段落」，预取的几段、缓存备下的整本，
     * 都不该出现在他念过的那本账里。
     *
     * @param mark  这一段属于哪儿。外部应用递进来的字用 [Mark.OUTSIDE]
     * @param trial 这一条是试听留下的，不算书里的正文
     */
    fun notePlayed(
        clip: Clip,
        text: String,
        voice: String,
        mark: Mark = Mark(),
        trial: Boolean = false,
        seams: List<Int> = emptyList(),
    ) {
        val ext = clip.ext
        house.launch {
            /* 搬与记账在同一把锁里：中间被人当成「盘上有、账上没有」搬去缓存就错了。 */
            synchronized(bookLock) {
                val k = clip.file.nameWithoutExtension.lowercase()
                val kept = keep(clip) ?: return@launch
                note(kept.file.nameWithoutExtension.lowercase(), text, voice, ext, mark, trial, seams)
            }
        }
    }

    /** 将该块的分段文件从 [pendingDir] 移入 [cacheDir]，整块源文件与伴生文件删掉。 */
    private fun keepPieces(key: String) {
        val k = key.lowercase()
        val pre = "$k#"
        indexOf(pendingDir).forEach { (n, f) ->
            if (!n.startsWith(pre)) return@forEach
            runCatching {
                f.copyTo(File(cacheDir, f.name), true)
                f.delete()
            }
        }
        runCatching {
            val sg = File(pendingDir, "$k.segs")
            if (sg.isFile) {
                sg.copyTo(File(cacheDir, "$k.segs"), true)
                sg.delete()
            }
        }
        listOf("$k.txt", "$k.who", "$k.at").forEach { n ->
            runCatching { File(pendingDir, n).delete() }
        }
        /* 整块那份已经用不着：分段与拼接缓存够播。备下的那份也一起清掉。 */
        runCatching { File(pendingDir, "$k.$DISK").delete() }
        runCatching { File(cacheDir, "$k.$DISK").delete() }
        offlineIndex()
        offlineAt.remove("$k.$DISK")?.let { runCatching { it.delete() } }
        dropAsm(k)
        val list = ledgerLoad()
        if (list.removeAll { it.key.equals(k, ignoreCase = true) }) ledgerSave(list)
        touch()
    }

    /** 这一块各句的起止与累计时长。[Seg.ms] 是这一句结束处的毫秒。 */
    class Seg(val start: Int, val end: Int, val ms: Long)

    /** 读某一块的句子表。没切过的块返回 null。 */
    fun segsOf(key: String): List<Seg>? {
        val k = key.lowercase()
        val f = File(cacheDir, "$k.segs").takeIf { it.isFile } ?: File(pendingDir, "$k.segs")
        if (!f.isFile) return null
        val out = ArrayList<Seg>(16)
        runCatching {
            f.forEachLine { ln ->
                val p = ln.split('\t')
                if (p.size < 3) return@forEachLine
                val a = p[0].toIntOrNull() ?: return@forEachLine
                val b = p[1].toIntOrNull() ?: return@forEachLine
                val ms = p[2].toLongOrNull() ?: return@forEachLine
                out.add(Seg(a, b, ms))
            }
        }
        return out.ifEmpty { null }
    }

    /**
     * 把念完的音频从缓存区收进正式区。
     *
     * 文件已经不在（系统清了缓存）就返回 null，那一段不记账，账上有字、盘上没声的条目
     * 点开只会是空的。
     */
    private fun keep(clip: Clip): Clip? {
        val f = clip.file
        if (!f.isFile) return null
        val here = runCatching { f.parentFile?.canonicalPath == cacheDir.canonicalPath }
            .getOrDefault(false)
        if (here) return clip
        /* 备下的那一份要留着：往正式区建一条硬链接，两边各删各的。
           搬走等于把用户备好的章吃掉了。 */
        val parked = runCatching { f.absolutePath.startsWith(Offline.root(ctx).absolutePath) }
            .getOrDefault(false)
        if (parked) {
            val dst = File(cacheDir, f.name)
            if (!dst.isFile) {
                val linked = runCatching {
                    android.system.Os.link(f.absolutePath, dst.absolutePath)
                    true
                }.getOrDefault(false)
                if (!linked) runCatching { f.copyTo(dst, true) }
            }
            return if (dst.isFile) Clip(dst, clip.ext) else clip
        }
        /* 搬走之后，offline 索引里不再认它。 */
        offlineAt.remove(f.name.lowercase())
        val dst = File(cacheDir, f.name)
        if (!dst.isFile && !f.renameTo(dst)) {
            runCatching {
                f.copyTo(dst, true)
                f.delete()
            }
        }
        if (!dst.isFile) return null
        runCatching {
            val met = File(pendingDir, f.nameWithoutExtension + ".met")
            if (met.isFile) {
                met.copyTo(File(cacheDir, met.name), true)
                met.delete()
            }
        }
        runCatching { if (f.exists()) f.delete() }
        touch()
        return Clip(dst, clip.ext)
    }

    /** 记一段念过的。同一段重念只挪到最前、换时间，属于哪儿以这一次为准。 */
    private fun note(
        key: String,
        text: String,
        voice: String,
        ext: String,
        mark: Mark,
        trial: Boolean,
        seams: List<Int>,
    ) {
        val list = ledgerLoad()
        list.removeAll { it.key == key }
        val isSent = mark.book.isNotEmpty() && mark.book != Mark.OUTSIDE && mark.chapter >= 0
        /* 同一段正文录了两遍：只清被这一条完整盖住的旧条，按块记的条目不动。 */
        val dead = ArrayList<String>(2)
        if (!trial && isSent && mark.offset >= 0) {
            val a0 = mark.offset
            val a1 = mark.offset + text.length
            list.removeAll { old ->
                if (!old.sent) return@removeAll false
                if (old.book != mark.book || old.chapter != mark.chapter || old.trial) return@removeAll false
                if (old.offset < 0) return@removeAll false
                val oldEnd = old.offset + old.text.length
                val hit = old.offset >= a0 && oldEnd <= a1 &&
                    old.text.isNotBlank() && text.contains(old.text)
                if (hit) dead += old.key
                hit
            }
        }
        list.add(
            0,
            LedgerEntry(
                key = key,
                text = text.take(TEXT_CAP),
                voice = voice,
                at = System.currentTimeMillis(),
                ext = ext,
                trial = trial,
                book = mark.book,
                title = mark.title,
                chapter = mark.chapter,
                chapterTitle = mark.chapterTitle,
                offset = mark.offset,
                seams = seams.filter { it in 0..text.length },
                sent = isSent,
            )
        )
        dead.forEach { k -> runCatching { purge(k) } }
        /* 账本不截断。页面上列不出来的条目删不掉。 */
        ledgerSave(list)
    }

    /**
     * 合成出来的段落，新的在前。
     *
     * 账上有字的那几条是念过的；盘上有、账上没有的是合成出来还没念的，[pending] 为 true，
     * 没有正文也没有音色。账上有、盘上没有的销掉。
     */
    fun ledger(): List<LedgerEntry> = synchronized(bookLock) {
        val list = ledgerLoad()
        val onDisk = indexOf(cacheDir)
        val onHold = indexOf(pendingDir)
        offlineIndex()
        val alive0 = list.mapNotNull { e ->
            val k = e.key.lowercase()
            val hit = onDisk[k]
            val hold = if (hit == null) onHold[k] else null
            val f = hit ?: hold ?: offlineAt["$k.$DISK"] ?: return@mapNotNull null
            if (f.length() <= 512) return@mapNotNull null
            if (hold != null) e.copy(pending = true) else e
        }
        /* 已经按句切开的块：整块那一条不再单列。 */
        val parents = HashSet<String>(alive0.size)
        alive0.forEach { e ->
            val k = e.key.lowercase()
            val cut = k.lastIndexOf('#')
            if (cut > 0) parents += k.substring(0, cut)
        }
        val alive = alive0.filterNot { it.key.lowercase() in parents }
        /* 账本读坏过就不写回：那时手里这份是空的，写回去会盖掉原文。 */
        if (!ledgerBroken && alive.size != list.size) ledgerSave(alive)
        val cutNow = System.currentTimeMillis()
        cutting.entries.removeIf { cutNow - it.value > 180_000L }
        val visible = if (cutting.isEmpty()) alive else alive.filterNot { it.key.lowercase() in cutting.keys }
        /*
         * 盘上有、账上没有的也要列出来：不列就既看不见也删不掉，白占地方。
         * 认得出属于哪本书哪一章的照原样归位；认不出的才落「先前的段落」。
         */
        val booked = HashSet<String>(alive.size * 2)
        alive.forEach { booked += it.key.lowercase() }
        val ghosts = ArrayList<LedgerEntry>(16)
        val now = System.currentTimeMillis()
        fun dropLost(k: String) {
            val f = onDisk[k] ?: onHold[k] ?: return
            /* 刚写出来的可能正等着播，隔一阵再清。 */
            if (now - f.lastModified() < 5 * 60_000L) return
            runCatching { f.delete() }
            runCatching { File(pendingDir, "$k.txt").delete() }
            runCatching { File(pendingDir, "$k.who").delete() }
            runCatching { File(pendingDir, "$k.at").delete() }
        }
        onDisk.forEach { (k, f) ->
            if (!booked.add(k)) return@forEach
            if (f.length() <= 512) return@forEach
            if (k in parents || '#' in k) { dropLost(k); return@forEach }
            ghosts += LedgerEntry(k, "", "", f.lastModified(), DISK, pending = true)
        }
        onHold.forEach { (k, f) ->
            if (!booked.add(k)) return@forEach
            if (f.length() <= 512) return@forEach
            if (k in parents || '#' in k) { dropLost(k); return@forEach }
            val said = runCatching { File(pendingDir, "$k.txt").readText() }.getOrNull().orEmpty()
            val who = runCatching { File(pendingDir, "$k.who").readText() }.getOrNull().orEmpty()
            val mark = runCatching { File(pendingDir, "$k.at").readText() }.getOrNull()
                ?.let { Mark.of(it.trim()) }
            /* 没字、没音色、没归属的是临时文件，不列。 */
            if (said.isBlank() && who.isBlank() && mark == null) { dropLost(k); return@forEach }
            ghosts += LedgerEntry(
                k, said, who, f.lastModified(), DISK,
                pending = true,
                book = mark?.book.orEmpty(),
                title = mark?.title.orEmpty(),
                chapter = mark?.chapter ?: -1,
                chapterTitle = mark?.chapterTitle.orEmpty(),
                offset = mark?.offset ?: -1,
            )
        }
        sweepOrphans()
        (visible + ghosts).sortedWith(
            compareBy<LedgerEntry> { it.book }
                .thenBy { if (it.chapter < 0) Int.MAX_VALUE else it.chapter }
                .thenBy { if (it.offset < 0) Int.MAX_VALUE else it.offset }
        )
    }

    /** 这一段在盘上哪儿。念过的在 [cacheDir]，还没念的在 [pendingDir]，备下的在 offline。 */
    fun fileOf(key: String, ext: String): File? {
        val k = key.lowercase()
        indexOf(cacheDir)[k]?.let { if (it.length() > 512) return it }
        indexOf(pendingDir)[k]?.let { if (it.length() > 512) return it }
        offlineIndex()
        return offlineAt["$k.$DISK"]?.takeIf { it.isFile }
    }

    fun sizeOf(key: String, ext: String): Long = fileOf(key, ext)?.length() ?: 0L

    /**
     * 这一段在盘上的那几个文件。文件名后缀只用来落盘，不认扩展名。
     */
    private fun filesOf(key: String): List<File> {
        val k = key.lowercase()
        val out = ArrayList<File>(6)
        indexOf(cacheDir)[k]?.let { out += it }
        indexOf(pendingDir)[k]?.let { out += it }
        offlineIndex()
        offlineAt["$k.$DISK"]?.takeIf { it.isFile }?.let { out += it }
        File(pendingDir, "$k.txt").takeIf { it.isFile }?.let { out += it }
        File(pendingDir, "$k.who").takeIf { it.isFile }?.let { out += it }
        File(pendingDir, "$k.at").takeIf { it.isFile }?.let { out += it }
        /* .segs 跟整块走，属于这一块的句段表。 */
        if ('#' !in k) {
            File(pendingDir, "$k.segs").takeIf { it.isFile }?.let { out += it }
            File(cacheDir, "$k.segs").takeIf { it.isFile }?.let { out += it }
        }
        return out
    }

    /** 按 key 删掉它的文件与那几份伴生小文件。账本由调用方管。 */
    private fun purge(key: String) {
        val k = key.lowercase()
        filesOf(k).forEach { if (it.exists()) it.delete() }
        offlineIndex()
        offlineAt.remove("$k.$DISK")?.let { runCatching { it.delete() } }
        dropAsm(k)
        touch()
    }

    /** 删掉一段。文件先走，账随后销。删不掉的不销账。 */
    fun drop(key: String): Boolean = synchronized(bookLock) {
        dropAll(listOf(key)) > 0
    }

    /**
     * 一次删一批：文件逐个删，账本只落一次。
     * 句段连到整块：同块的最后一句删掉时，整块源文件、句段表和伴生文件一起清掉。
     *
     * @param onTick 每删一批报一次「删到第几条」。给界面画进度用；回调在调用线程上跑。
     * @return 真删掉的条数
     */
    fun dropAll(keys: Collection<String>, onTick: ((Int) -> Unit)? = null): Int =
        synchronized(bookLock) {
            if (keys.isEmpty()) return 0
            val asked = keys.mapTo(LinkedHashSet(keys.size * 2)) { it.lowercase() }
            val list = ledgerLoad()
            /* 删整块时把它的句段一起算上；删单句只动这一句。 */
            val want = HashSet<String>(asked.size * 2)
            asked.forEach { k ->
                want += k
                if ('#' !in k) {
                    list.forEach { e ->
                        val ek = e.key.lowercase()
                        if (ek.startsWith("$k#")) want += ek
                    }
                }
            }
            val hit = HashMap<String, MutableList<File>>(want.size * 2)
            listOf(cacheDir, pendingDir).forEach { dir ->
                indexOf(dir).forEach { (k, f) ->
                    if (k in want) hit.getOrPut(k) { ArrayList<File>(1) } += f
                }
            }
            offlineIndex()
            want.forEach { k ->
                offlineAt["$k.$DISK"]?.let { hit.getOrPut(k) { ArrayList<File>(1) } += it }
            }
            var n = 0
            val removed = HashSet<String>(want.size * 2)
            want.forEach { k ->
                n++
                var ok = true
                hit[k]?.forEach { if (it.exists() && !it.delete()) ok = false }
                if (ok) {
                    removed += k
                    offlineAt.remove("$k.$DISK")
                }
                if (onTick != null && n % 64 == 0) onTick(n)
            }
            var next = list.filterNot { it.key.lowercase() in removed }
            /* 没有句段剩下的整块，把源文件、句段表和伴生文件一起删掉。 */
            val parents = HashSet<String>(removed.size)
            removed.forEach { k ->
                if ('#' in k) parents += k.substringBeforeLast('#') else parents += k
            }
            val goneParent = HashSet<String>(parents.size)
            parents.forEach { pk ->
                val left = next.any { it.key.lowercase().startsWith("$pk#") }
                if (left) return@forEach
                var ok = true
                filesOf(pk).forEach { if (it.exists() && !it.delete()) ok = false }
                if (ok) {
                    offlineAt.remove("$pk.$DISK")
                    dropAsm(pk)
                    goneParent += pk
                }
            }
            if (removed.isNotEmpty() || goneParent.isNotEmpty()) {
                next = next.filterNot {
                    val k = it.key.lowercase()
                    k in removed || k in goneParent
                }
                touch()
                ledgerSave(next)
            }
            onTick?.invoke(n)
            asked.count { it in removed || it in goneParent }
        }

    /** 盘上实际占用的音频字节。账本看不见的残片也算进来，库里显示的总数和系统对得上。 */
    fun diskUsage(exclude: Set<String> = emptySet()): Pair<Long, Int> {
        var total = 0L
        var n = 0
        listOf(cacheDir, pendingDir).forEach { dir ->
            dir.listFiles()?.forEach { f ->
                if (!f.isFile || !f.name.endsWith(".$DISK", true)) return@forEach
                val dot = f.name.lastIndexOf('.')
                if (dot > 0 && f.name.substring(0, dot).lowercase() in exclude) return@forEach
                total += f.length()
                n++
            }
        }
        return total to n
    }

    /**
     * 清掉已经不在账上的残片：句段文件、句段表、伴生文件。
     * 只动没主的，账上有的不碰；刚写出来的留两分钟。
     */
    fun sweepOrphans() = synchronized(bookLock) {
        /* 账本读坏时不能扫：所有文件都会被当成没主的。 */
        if (ledgerBroken) return@synchronized
        val now = System.currentTimeMillis()
        val old = now - 120_000L
        val list = ledgerLoad()
        val live = HashSet<String>(list.size * 2)
        val parent = HashSet<String>(list.size)
        list.forEach { e ->
            val k = e.key.lowercase()
            live += k
            val cut = k.lastIndexOf('#')
            if (cut > 0) parent += k.substring(0, cut)
        }
        listOf(cacheDir, pendingDir).forEach { dir ->
            indexOf(dir).forEach { (k, f) ->
                if (k in live) return@forEach
                if ('#' in k) {
                    /* 没有账的句段文件就是残片。 */
                    if (f.lastModified() <= old && f.delete()) touch()
                }
            }
        }
        listOf(cacheDir, pendingDir).forEach { dir ->
            dir.listFiles()?.forEach { f ->
                if (!f.isFile) return@forEach
                if (f.name.endsWith(".segs") && f.lastModified() <= old) {
                    val p = f.name.removeSuffix(".segs").lowercase()
                    if (p !in live && p !in parent && f.delete()) touch()
                }
            }
        }
        pendingDir.listFiles()?.forEach { f ->
            if (!f.isFile) return@forEach
            val n = f.name
            val cut = when {
                n.endsWith(".txt") -> ".txt"
                n.endsWith(".who") -> ".who"
                n.endsWith(".at") -> ".at"
                else -> return@forEach
            }
            val k = n.removeSuffix(cut).lowercase()
            if (k !in live && k !in parent && f.lastModified() <= old) f.delete()
        }
    }

    fun usage(): Pair<Long, Int> {
        val files = cacheDir.listFiles() ?: return 0L to 0
        var total = 0L
        var n = 0
        files.forEach { if (it.isFile) { total += it.length(); n++ } }
        return total to n
    }

    fun clearAll(): Int = synchronized(bookLock) {
        touch()
        ledgerSave(emptyList())
        val files = cacheDir.listFiles() ?: return 0
        var n = 0
        files.forEach { if (it.isFile && it.delete()) n++ }
        n
    }

}
