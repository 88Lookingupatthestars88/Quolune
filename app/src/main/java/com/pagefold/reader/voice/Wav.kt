package com.pagefold.reader.voice

import java.io.File

/** 按句切段、把几段 wav 接成一条。DeepSeek 与百炼都是「一段一句、回来是 wav」的口。 */
internal object Wav {

    /**
     * 把 RIFF 与 data 的长度按实际字节数重写一遍。
     *
     * 边合成边回的那几家，头里的长度是占位（0 或 0xFFFFFFFF）；播放器按头解析，
     * 读到 0 直接当坏文件。这里只改头，不动一个音频字节。
     */
    fun fix(bytes: ByteArray): ByteArray {
        if (bytes.size < 44) return bytes
        if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
            bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()
        ) return bytes
        var i = 12
        var at = -1
        var guard = 0
        while (i + 8 <= bytes.size && guard++ < 64) {
            val id = String(bytes, i, 4, Charsets.US_ASCII)
            val size = le32(bytes, i + 4)
            if (id == "data") { at = i; break }
            if (size < 0 || i + 8 + size > bytes.size) return bytes
            i += 8 + size + (size and 1)
        }
        if (at < 0 || at + 8 >= bytes.size) return bytes
        val dataLen = bytes.size - (at + 8)
        val out = bytes.copyOf()
        putLe32(out, 4, out.size - 8)
        putLe32(out, at + 4, dataLen)
        return out
    }


    /** 峰值留的余量。顶到这儿就不再往上抬，免得削波。 */
    private const val CEIL = 0.97f

    /**
     * 把一段 16 位 PCM 的响度拉到同一个基准，再按 [pct] 增减。按均方根算增益，
     * 峰值顶到 [CEIL] 就不再抬。不是 16 位单/双声道 PCM 的原样返回。
     */
    fun level(bytes: ByteArray, pct: Int = 100): ByteArray {
        if (bytes.size < 64) return bytes
        if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte()) return bytes

        var i = 12
        var i2 = -1
        var dataAt = -1
        var dataLen = 0
        var channels = 0
        var bits = 0
        var format = -1
        var guard = 0
        while (i + 8 <= bytes.size && guard++ < 64) {
            val id = String(bytes, i, 4, Charsets.US_ASCII)
            val n = le32(bytes, i + 4)
            if (id == "fmt ") {
                i2 = i
                if (i + 8 + 16 > bytes.size) return bytes
                format = (bytes[i + 8].toInt() and 0xFF) or ((bytes[i + 9].toInt() and 0xFF) shl 8)
                channels = (bytes[i + 10].toInt() and 0xFF) or ((bytes[i + 11].toInt() and 0xFF) shl 8)
                bits = (bytes[i + 22].toInt() and 0xFF) or ((bytes[i + 23].toInt() and 0xFF) shl 8)
            }
            if (id == "data") {
                dataAt = i + 8
                dataLen = if (n <= 0 || dataAt + n > bytes.size) bytes.size - dataAt else n
                break
            }
            if (n < 0 || i + 8 + n > bytes.size) return bytes
            i += 8 + n + (n and 1)
        }
        if (dataAt < 0 || dataLen < 32) return bytes
        if (format != 1 || bits != 16 || channels !in 1..2) return bytes

        /* 响度按帧的 90 分位量，跟播放侧同一把尺子。限幅会吃掉一点响度，量完再补，两三轮到位。 */
        val rate = (bytes[i2 + 12].toInt() and 0xFF) or ((bytes[i2 + 13].toInt() and 0xFF) shl 8) or
            ((bytes[i2 + 14].toInt() and 0xFF) shl 16) or ((bytes[i2 + 15].toInt() and 0xFF) shl 24)
        val want = Loud.TARGET * pct.coerceIn(50, 200) / 100f
        val out = bytes.copyOf()
        val top = CEIL * 32768f
        val knee = top * 0.80f
        val span = top - knee
        var moved = false
        var round = 0
        while (round < 4) {
            val pl = Loud.of(out, dataAt, dataLen, channels, rate)[0]
            if (pl <= 1e-4f) break
            val g = (want / pl).coerceIn(0.05f, 8f)
            if (Math.abs(g - 1f) < 0.03f) break
            moved = true
            var p = dataAt
            while (p + 1 < dataAt + dataLen) {
                val v = ((out[p].toInt() and 0xFF) or (out[p + 1].toInt() shl 8)).toShort().toInt()
                var x = v * g
                val ax = if (x < 0f) -x else x
                if (ax > knee) {
                    val k = (ax - knee) / span
                    val lim = knee + span * (k / (1f + k))
                    x = if (x < 0f) -lim else lim
                }
                val s = x.toInt().coerceIn(-32768, 32767)
                out[p] = (s and 0xFF).toByte()
                out[p + 1] = ((s shr 8) and 0xFF).toByte()
                p += 2
            }
            round++
        }
        return if (moved) out else bytes
    }

    private fun le32(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or
            ((b[at + 2].toInt() and 0xFF) shl 16) or ((b[at + 3].toInt() and 0xFF) shl 24)

    private fun putLe32(b: ByteArray, at: Int, v: Int) {
        b[at] = (v and 0xFF).toByte()
        b[at + 1] = ((v ushr 8) and 0xFF).toByte()
        b[at + 2] = ((v ushr 16) and 0xFF).toByte()
        b[at + 3] = ((v ushr 24) and 0xFF).toByte()
    }

    /** 按句切成每段不超过 [max] 字。 */
    fun split(text: String, max: Int): List<String> {
        val s = text.trim()
        if (s.length <= max) return listOf(s)
        val out = ArrayList<String>(4)
        var from = 0
        while (from < s.length) {
            val room = s.length - from
            if (room <= max) { out.add(s.substring(from)); break }
            val end = from + max
            val floor = from + max / 3
            var cut = -1
            for (i in end downTo floor) {
                if (s[i - 1] in "。！？；…!?;") { cut = i; break }
            }
            if (cut < 0) {
                for (i in end downTo floor) {
                    if (s[i - 1] in "，、,：: ") { cut = i; break }
                }
            }
            if (cut < 0) cut = end
            out.add(s.substring(from, cut))
            from = cut
        }
        return out
    }

    /**
     * 几段 wav 接成一条。
     *
     * 任何一段认不出 fmt / data、或波形参数与第一段不同,就返回 null。少一段也当接不上：
     * 硬接出来是一条少了几段的音频，听着就是那句没念出来。
     *
     * @param marks 每段接完之后的音频字节数，末尾一补是总和。播放侧按它摊块边界。
     */
    fun join(parts: List<ByteArray>, marks: MutableList<Long>? = null): ByteArray? {
        if (parts.size < 2) return null
        val fmt = fmtChunk(parts[0]) ?: return null
        val body = java.io.ByteArrayOutputStream()
        marks?.clear()
        var acc = 0L
        for (p in parts) {
            if (p.size < 44 || p[0] != 'R'.code.toByte()) return null
            val f = fmtChunk(p) ?: return null
            /* 采样率、声道、位深不一样的两段接起来，后面那段放出来是噪声。 */
            if (!f.contentEquals(fmt)) return null
            val d = dataChunk(p) ?: return null
            if (d.size < 256) return null
            body.write(d)
            acc += d.size
            marks?.add(acc)
        }
        val data = body.toByteArray()
        if (data.isEmpty()) return null
        /* 末尾这一项是整条的音频字节数。播放侧要按「段数 + 1」判断这份表全不全。 */
        marks?.add(acc)

        // 44 = RIFF 头 12 + fmt 块 8+16 + data 头 8
        val total = 36 + fmt.size + 8 + data.size
        val head = java.io.ByteArrayOutputStream(fmt.size + 44)
        fun le32(v: Int) {
            head.write(v and 0xFF); head.write((v ushr 8) and 0xFF)
            head.write((v ushr 16) and 0xFF); head.write((v ushr 24) and 0xFF)
        }
        fun le16(v: Int) { head.write(v and 0xFF); head.write((v ushr 8) and 0xFF) }
        head.write("RIFF".toByteArray(Charsets.US_ASCII)); le32(total)
        head.write("WAVE".toByteArray(Charsets.US_ASCII))
        head.write("fmt ".toByteArray(Charsets.US_ASCII)); le32(fmt.size); head.write(fmt)
        head.write("data".toByteArray(Charsets.US_ASCII)); le32(data.size)
        val out = java.io.ByteArrayOutputStream(head.size() + data.size)
        out.write(head.toByteArray()); out.write(data)
        return out.toByteArray()
    }

    /** 从 16 位 PCM 封一个 wav。给解码后的 mp3 用。 */
    fun pcm(pcm: ByteArray, rate: Int, channels: Int): ByteArray {
        val ch = channels.coerceIn(1, 2)
        val r = rate.coerceAtLeast(8000)
        val fmt = ByteArray(16)
        fun le16(at: Int, v: Int) { fmt[at] = (v and 0xFF).toByte(); fmt[at + 1] = ((v ushr 8) and 0xFF).toByte() }
        fun le32(at: Int, v: Int) {
            fmt[at] = (v and 0xFF).toByte(); fmt[at + 1] = ((v ushr 8) and 0xFF).toByte()
            fmt[at + 2] = ((v ushr 16) and 0xFF).toByte(); fmt[at + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        le16(0, 1); le16(2, ch); le32(4, r); le32(8, r * ch * 2); le16(12, ch * 2); le16(14, 16)
        return build(fmt, pcm)
    }

    private fun build(fmt: ByteArray, data: ByteArray): ByteArray {
        val total = 36 + fmt.size + 8 + data.size
        val head = java.io.ByteArrayOutputStream(fmt.size + 44)
        fun le32(v: Int) {
            head.write(v and 0xFF); head.write((v ushr 8) and 0xFF)
            head.write((v ushr 16) and 0xFF); head.write((v ushr 24) and 0xFF)
        }
        head.write("RIFF".toByteArray(Charsets.US_ASCII)); le32(total)
        head.write("WAVE".toByteArray(Charsets.US_ASCII))
        head.write("fmt ".toByteArray(Charsets.US_ASCII)); le32(fmt.size); head.write(fmt)
        head.write("data".toByteArray(Charsets.US_ASCII)); le32(data.size)
        val out = java.io.ByteArrayOutputStream(head.size() + data.size)
        out.write(head.toByteArray()); out.write(data)
        return out.toByteArray()
    }

    /**
     * 裁掉这一段两头多余的静音。头裁掉 [leadMs]，尾只留 [keepTailMs]。
     * 不是 16 位 PCM wav 就原样返回。
     */
    fun trim(b: ByteArray, leadMs: Int, keepTailMs: Int): ByteArray {
        val fmt = fmtChunk(b) ?: return b
        val data = dataChunk(b) ?: return b
        if (fmt.size < 16) return b
        val ch = ((fmt[2].toInt() and 0xFF) or ((fmt[3].toInt() and 0xFF) shl 8)).coerceIn(1, 2)
        val rate = (fmt[4].toInt() and 0xFF) or ((fmt[5].toInt() and 0xFF) shl 8) or
            ((fmt[6].toInt() and 0xFF) shl 16) or ((fmt[7].toInt() and 0xFF) shl 24)
        if (rate <= 0) return b
        val perMs = (rate.toLong() * ch * 2 / 1000).coerceAtLeast(1).toInt()
        val from = (leadMs.coerceAtLeast(0) * perMs).coerceIn(0, data.size)
        val to = if (keepTailMs < 0) data.size
        else (data.size - keepTailMs * perMs).coerceAtLeast(from)
        if (from == 0 && to == data.size) return b
        val cut = data.copyOfRange(from, to)
        if (cut.size < 256) return b
        return build(fmt, cut)
    }

    private fun chunk(b: ByteArray, want: String): ByteArray? {
        var i = 12
        var guard = 0
        while (i + 8 <= b.size && guard++ < 64) {
            val id = String(b, i, 4, Charsets.US_ASCII)
            val size = (b[i + 4].toInt() and 0xFF) or ((b[i + 5].toInt() and 0xFF) shl 8) or
                ((b[i + 6].toInt() and 0xFF) shl 16) or ((b[i + 7].toInt() and 0xFF) shl 24)
            /* 边合成边回的那几家，头里的长度是占位。data 块一律截到文件末尾。 */
            if (id == want) {
                val end = if (size <= 0 || i + 8 + size > b.size) b.size else i + 8 + size
                return b.copyOfRange(i + 8, end)
            }
            if (size < 0 || i + 8 + size > b.size) return null
            i += 8 + size + (size and 1)
        }
        return null
    }

    private fun fmtChunk(b: ByteArray): ByteArray? = chunk(b, "fmt ")

    private fun dataChunk(b: ByteArray): ByteArray? = chunk(b, "data")

    /**
     * 这一段音频有多长，毫秒。按文件头算。
     *
     * 倍速下播放器报的 duration 不一定是媒体时长，两者一除高亮就跑到声音前面。
     * 文件头里 data 的长度除以字节率是唯一真相。不是 PCM wav 的回 null。
     */
    fun ms(f: File): Long? = runCatching {
        val n = f.length()
        if (n < 44) return null
        val head = f.inputStream().use { s -> ByteArray(minOf(4096L, n).toInt()).also { s.read(it) } }
        if (head.size < 44) return null
        if (head[0] != 'R'.code.toByte() || head[1] != 'I'.code.toByte()) return null
        var i = 12
        var byteRate = -1
        var dataAt = -1L
        var dataLen = -1L
        var guard = 0
        while (i + 8 <= head.size && guard++ < 64) {
            val id = String(head, i, 4, Charsets.US_ASCII)
            val size = le32(head, i + 4)
            if (id == "fmt ") {
                /* 字节率在 fmt 内容的第 8 格。 */
                if (i + 8 + 12 > head.size) return null
                byteRate = le32(head, i + 16)
            } else if (id == "data") {
                dataAt = i + 8L
                dataLen = size.toLong()
                break
            }
            if (size < 0 || i + 8 + size > head.size) return null
            i += 8 + size + (size and 1)
        }
        if (byteRate <= 0 || dataAt < 0) return null
        /* 头里的长度是占位时，按文件余下来的算。 */
        val real = if (dataLen <= 0 || dataAt + dataLen > n) n - dataAt else dataLen
        if (real <= 0) return null
        real * 1000 / byteRate
    }.getOrNull()
}
