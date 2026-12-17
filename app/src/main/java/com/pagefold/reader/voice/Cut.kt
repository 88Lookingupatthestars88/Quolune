package com.pagefold.reader.voice

import com.pagefold.reader.book.Line
import com.pagefold.reader.book.Sentences
import com.pagefold.reader.play.Pcm
import java.io.File
import java.io.FileOutputStream

/**
 * 把一块合成音频按句切分为多个独立文件。
 * 切点取自音频中的静音段，并结合各段字数与段末标点选择。
 */
internal object Cut {

    /** 音量分析窗口宽度，毫秒。 */
    private const val WIN = 10

    /** 相对整体峰值的静音判定比例。 */
    private const val QUIET = 0.03f

    /** 静音的振幅下限。 */
    private const val FLOOR = 180f

    /** 有效停顿的最短时长，毫秒。 */
    private const val MIN_GAP = 60L

    /** 停顿时长与段末标点不符时的罚分，单位毫秒。 */
    private const val CLASH = 250.0

    /** 不计入字数的标点。 */
    private const val MARKS = "，。！？：；、…—,.!?;:"

    private class Gap(val at: Long, val len: Long)

    /**
     * 按 [seams] 切分 [src]，输出到 [dir]，文件名为 `[prefix]#序号.qla`。
     * 音频解析失败时返回 null。
     *
     * @return 按序号排列的分段文件，数量比 [seams] 少一项
     */
    fun cut(
        src: File,
        text: String,
        seams: List<Int>,
        dir: File,
        prefix: String,
        msOut: MutableList<Long>? = null,
    ): List<File>? {
        if (seams.size < 2) return null
        val raw = runCatching { Pcm.read(src) }.getOrNull() ?: return null
        val rate = raw.rate.coerceAtLeast(1)
        val ch = raw.channels.coerceAtLeast(1)
        val pcm = raw.pcm
        val samples = pcm.size / 2 / ch
        if (samples <= 0) return null
        val edge = edges(pcm, rate, ch, samples, text, seams) ?: return null
        val out = if (wav(src)) cutWav(pcm, rate, ch, samples, edge, dir, prefix)
        else cutMp3(src, edge, dir, prefix)
        if (out == null) {
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.startsWith("$prefix#")) f.delete()
            }
        } else if (msOut != null) {
            msOut.clear()
            val at = LongArray(edge.size + 2)
            at[0] = 0
            for (i in edge.indices) at[i + 1] = edge[i]
            at[at.size - 1] = samples * 1000L / rate
            for (i in 0 until at.size - 1) msOut.add((at[i + 1] - at[i]).coerceAtLeast(1L))
        }
        return out
    }

    /**
     * 按句取切点，形如 [0, …, 文本长度]。切法跟 [Sentences.of] 同一套。
     * [lineSeams] 是块文本里每一行的起点；给了就按行切片再切句，句界与阅读页一致。
     */
    fun seamsOf(
        text: String,
        lineSeams: List<Int> = emptyList(),
        lineDialog: List<Boolean> = emptyList(),
    ): List<Int> {
        if (text.isEmpty()) return emptyList()
        val sents = if (lineSeams.size >= 2) {
            val ls = ArrayList<Line>(lineSeams.size - 1)
            for (k in 0 until lineSeams.size - 1) {
                val a = lineSeams[k].coerceIn(0, text.length)
                val b = lineSeams[k + 1].coerceIn(a, text.length)
                if (b <= a) continue
                val dlg = lineDialog.getOrElse(k) { false }
                ls.add(Line(text.substring(a, b), dlg, "", "", a, b, "", false))
            }
            runCatching { Sentences.of(ls) }.getOrNull().orEmpty()
        } else {
            val line = Line(text = text, isDialog = false, speaker = "", voice = "", srcStart = 0, srcEnd = text.length)
            runCatching { Sentences.of(listOf(line)) }.getOrNull().orEmpty()
        }
        val out = ArrayList<Int>(sents.size + 1)
        out.add(0)
        for (s in sents) {
            val b = s.srcEnd.coerceIn(0, text.length)
            if (b > out.last()) out.add(b)
        }
        if (out.last() != text.length) out.add(text.length)
        return if (out.size >= 2) out else emptyList()
    }

    /**
     * 块内切点对应的章内偏移。每行按起点平推，行长不超过章内这一行的跨度。
     * 缺行界表时整列填 −1。
     */
    fun mapOffs(cuts: List<Int>, seams: List<Int>, offs: List<Int>): List<Int> {
        if (seams.size < 2 || seams.size != offs.size) return List(cuts.size) { -1 }
        val end = offs.last()
        return cuts.map { p ->
            var i = 0
            while (i < seams.size - 2 && p >= seams[i + 1]) i++
            val d = (p - seams[i]).coerceAtLeast(0)
            val cap = (offs[i + 1] - offs[i]).coerceAtLeast(0)
            (offs[i] + d.coerceAtMost(cap)).coerceAtMost(end)
        }
    }

    /**
     * 计算各段之间的切点，毫秒。切点数为 [seams] 项数减一。
     * 没有可用的停顿候选时返回 null。
     */
    private fun edges(
        pcm: ByteArray,
        rate: Int,
        ch: Int,
        samples: Int,
        text: String,
        seams: List<Int>,
    ): LongArray? {
        val total = samples * 1000L / rate
        val segs = seams.size - 1
        if (segs < 2) return null

        val peaks = peaks(pcm, rate, ch, samples)
        var top = 0f
        for (v in peaks) if (v > top) top = v
        if (top <= 0f) return null
        val door = maxOf(FLOOR, top * QUIET)

        var head = 0
        while (head < peaks.size && peaks[head] <= door) head++
        var tail = peaks.size - 1
        while (tail > head && peaks[tail] <= door) tail--
        if (tail <= head) return null
        val start = head * WIN.toLong()
        val stop = (tail + 1) * WIN.toLong()

        /* 每处静音的中点与时长。 */
        val gaps = ArrayList<Gap>(32)
        var w = head + 1
        while (w < tail) {
            if (peaks[w] > door) { w++; continue }
            var e = w
            while (e < tail && peaks[e] <= door) e++
            val len = (e - w) * WIN.toLong()
            if (len >= MIN_GAP) gaps.add(Gap((w + e) / 2L * WIN, len))
            w = e
        }
        val m = gaps.size
        if (m == 0) return null

        /* 每段的汉字数，标点不计。 */
        val chars = IntArray(segs)
        for (i in 0 until segs) {
            var n = 0
            for (k in seams[i] until seams[i + 1]) {
                val c = text.getOrNull(k)
                if (c != null && c !in MARKS) n++
            }
            chars[i] = n.coerceAtLeast(1)
        }
        var quietAll = 0L
        for (g in gaps) quietAll += g.len
        val talk = (stop - start - quietAll).toDouble()
        val per = talk / chars.sum()
        if (per <= 0.0) return null

        /* 每字平均时长，用于给切点候选计分。 */
        val n = segs - 1
        val pref = LongArray(m + 1)
        for (i in 0 until m) pref[i + 1] = pref[i] + gaps[i].len
        val big = Double.MAX_VALUE / 8
        val dp = Array(n) { DoubleArray(m) { big } }
        val from = Array(n) { IntArray(m) { -1 } }
        for (i in 0 until m) {
            val talk0 = (gaps[i].at - gaps[i].len / 2) - start - pref[i]
            dp[0][i] = Math.abs(talk0 - chars[0] * per) + clash(text, seams[1], gaps[i])
        }
        for (j in 1 until n) {
            for (i in 0 until m) {
                var best = big
                var at = -1
                for (p in 0 until i) {
                    val was = dp[j - 1][p]
                    if (was >= big) continue
                    val talk1 = (gaps[i].at - gaps[i].len / 2) -
                        (gaps[p].at + gaps[p].len / 2) - (pref[i] - pref[p + 1])
                    val c = was + Math.abs(talk1 - chars[j] * per)
                    if (c < best) { best = c; at = p }
                }
                if (at >= 0) {
                    dp[j][i] = best + clash(text, seams[j + 1], gaps[i])
                    from[j][i] = at
                }
            }
        }

        var best = big
        var end = -1
        for (i in 0 until m) {
            val was = dp[n - 1][i]
            if (was >= big) continue
            val talk2 = stop - (gaps[i].at + gaps[i].len / 2) - (pref[m] - pref[i + 1])
            val c = was + Math.abs(talk2 - chars[n] * per)
            if (c < best) { best = c; end = i }
        }
        if (end < 0) return null

        val out = LongArray(n)
        var i = end
        for (j in n - 1 downTo 0) {
            out[j] = gaps[i].at
            i = from[j][i]
        }
        /* 保证切点递增。 */
        for (k in 1 until n) if (out[k] <= out[k - 1] + 40) out[k] = out[k - 1] + 40
        if (out[n - 1] >= total - 40) return null
        return out
    }

    /** 该处停顿与段末标点的匹配代价，单位毫秒。 */
    private fun clash(text: String, seam: Int, gap: Gap): Double {
        val c = text.getOrNull(seam - 1) ?: ' '
        val want = when (c) {
            '。', '！', '？', '…', '；', '!', '?', ';' -> 2
            '：', ':' -> 1
            else -> 0
        }
        val got = when {
            gap.len >= 250 -> 2
            gap.len >= 120 -> 1
            else -> 0
        }
        return Math.abs(want - got) * CLASH
    }

    /** 按 [WIN] 毫秒窗口计算峰值振幅。 */
    private fun peaks(pcm: ByteArray, rate: Int, ch: Int, samples: Int): FloatArray {
        val per = (rate * WIN / 1000).coerceAtLeast(1)
        val n = (samples + per - 1) / per
        val out = FloatArray(n)
        var base = 0
        for (w in 0 until n) {
            val stop = minOf(samples, base + per)
            var mx = 0
            var k = base
            while (k < stop) {
                val at = k * ch * 2
                val v = ((pcm[at].toInt() and 0xFF) or (pcm[at + 1].toInt() shl 8)).toShort().toInt()
                val a = if (v < 0) -v else v
                if (a > mx) mx = a
                k++
            }
            out[w] = mx.toFloat()
            base = stop
        }
        return out
    }

    private fun wav(f: File): Boolean = runCatching {
        f.inputStream().use { s ->
            val h = ByteArray(4)
            s.read(h) == 4 && String(h, Charsets.US_ASCII) == "RIFF"
        }
    }.getOrDefault(false)

    /** 输出 16 位 PCM 的 wav 分段文件。 */
    private fun cutWav(
        pcm: ByteArray,
        rate: Int,
        ch: Int,
        samples: Int,
        edge: LongArray,
        dir: File,
        prefix: String,
    ): List<File>? {
        val at = LongArray(edge.size + 2)
        at[0] = 0
        for (i in edge.indices) at[i + 1] = edge[i]
        at[at.size - 1] = samples * 1000L / rate
        dir.mkdirs()
        val out = ArrayList<File>(at.size - 1)
        for (i in 0 until at.size - 1) {
            val a = (at[i] * rate / 1000).toInt().coerceIn(0, samples)
            val z = (at[i + 1] * rate / 1000).toInt().coerceIn(a, samples)
            val body = (z - a) * ch * 2
            if (body < 1024) return null
            val f = File(dir, "$prefix#$i.qla")
            val ok = runCatching {
                FileOutputStream(f).use { o ->
                    o.write(wavHead(rate, ch, body))
                    o.write(pcm, a * ch * 2, body)
                }
            }.isSuccess
            if (!ok || f.length() < 512) return null
            out.add(f)
        }
        return out
    }

    /** 生成 44 字节的 RIFF 头。 */
    private fun wavHead(rate: Int, ch: Int, data: Int): ByteArray {
        val h = ByteArray(44)
        fun le32(at: Int, v: Int) {
            h[at] = (v and 0xFF).toByte()
            h[at + 1] = ((v ushr 8) and 0xFF).toByte()
            h[at + 2] = ((v ushr 16) and 0xFF).toByte()
            h[at + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        fun le16(at: Int, v: Int) {
            h[at] = (v and 0xFF).toByte()
            h[at + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        for ((i, c) in "RIFF".withIndex()) h[i] = c.code.toByte()
        le32(4, 36 + data)
        for ((i, c) in "WAVE".withIndex()) h[8 + i] = c.code.toByte()
        for ((i, c) in "fmt ".withIndex()) h[12 + i] = c.code.toByte()
        le32(16, 16)
        le16(20, 1)
        le16(22, ch)
        le32(24, rate)
        le32(28, rate * ch * 2)
        le16(32, ch * 2)
        le16(34, 16)
        for ((i, c) in "data".withIndex()) h[36 + i] = c.code.toByte()
        le32(40, data)
        return h
    }

    private class Frame(val at: Int, val len: Int)

    private class Track(val frames: List<Frame>, val rate: Int, val step: Int, val first: Int)

    /** 按帧边界切分 mp3，帧位置由帧长与采样数推算。 */
    private fun cutMp3(src: File, edge: LongArray, dir: File, prefix: String): List<File>? {
        val b = runCatching { src.readBytes() }.getOrNull() ?: return null
        val t = scan(b) ?: return null
        val fr = t.frames
        val each = t.step * 1000.0 / t.rate
        val cut = IntArray(edge.size + 2)
        cut[0] = t.first
        var was = t.first
        for (i in edge.indices) {
            val at = t.first + Math.round(edge[i] / each).toInt()
            val want = at.coerceIn(was + 1, fr.size - 1)
            cut[i + 1] = want
            was = want
        }
        cut[cut.size - 1] = fr.size
        dir.mkdirs()
        val out = ArrayList<File>(cut.size - 1)
        for (i in 0 until cut.size - 1) {
            val a = cut[i]
            val z = cut[i + 1]
            if (z <= a) return null
            val from = fr[a].at
            val to = fr[z - 1].at + fr[z - 1].len
            if (to - from < 512) return null
            val f = File(dir, "$prefix#$i.qla")
            val ok = runCatching {
                FileOutputStream(f).use { o -> o.write(b, from, to - from) }
            }.isSuccess
            if (!ok) return null
            out.add(f)
        }
        return out
    }

    /** 顺序解析帧头，返回帧表与采样参数。Xing / Info 索引帧不计入分段。 */
    private fun scan(b: ByteArray): Track? {
        var pos = 0
        if (b.size > 10 && String(b, 0, 3, Charsets.ISO_8859_1) == "ID3") {
            val size = ((b[6].toInt() and 0x7F) shl 21) or ((b[7].toInt() and 0x7F) shl 14) or
                ((b[8].toInt() and 0x7F) shl 7) or (b[9].toInt() and 0x7F)
            pos = 10 + size + if (b[5].toInt() and 0x10 != 0) 10 else 0
        }
        val frames = ArrayList<Frame>(512)
        var rate = 0
        var step = 0
        while (pos + 4 <= b.size) {
            val h = head(b, pos) ?: break
            if (pos + h[0] > b.size) break
            if (rate == 0) { rate = h[1]; step = h[2] } else if (rate != h[1] || step != h[2]) break
            frames.add(Frame(pos, h[0]))
            pos += h[0]
        }
        /* 帧序列之后仍有超过 256 字节的数据时视为无效。 */
        if (frames.isEmpty() || rate <= 0 || b.size - pos > 256) return null
        var first = 0
        val f0 = frames[0]
        val tag = String(b, f0.at, minOf(f0.len, 64), Charsets.ISO_8859_1)
        if (tag.contains("Xing") || tag.contains("Info")) first = 1
        if (frames.size - first < 2) return null
        return Track(frames, rate, step, first)
    }

    /** 解析 Layer 3 帧头，返回 [帧长, 采样率, 每帧采样数]。 */
    private fun head(b: ByteArray, p: Int): IntArray? {
        if ((b[p].toInt() and 0xFF) != 0xFF) return null
        val b1 = b[p + 1].toInt() and 0xFF
        if (b1 and 0xE0 != 0xE0) return null
        val ver = (b1 shr 3) and 3
        val layer = (b1 shr 1) and 3
        if (ver == 1 || layer != 1) return null
        val b2 = b[p + 2].toInt() and 0xFF
        val br = (b2 shr 4) and 0xF
        val sr = (b2 shr 2) and 3
        val pad = (b2 shr 1) and 1
        if (br == 0 || br == 15 || sr == 3) return null
        val rates = when (ver) {
            3 -> intArrayOf(44100, 48000, 32000)
            2 -> intArrayOf(22050, 24000, 16000)
            else -> intArrayOf(11025, 12000, 8000)
        }
        val rate = rates[sr]
        val kbps = when {
            ver == 3 -> intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)[br]
            else -> intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)[br]
        }
        val step = if (ver == 3) 1152 else 576
        val len = (if (ver == 3) 144 else 72) * kbps * 1000 / rate + pad
        if (len < 24) return null
        return intArrayOf(len, rate, step)
    }
}
