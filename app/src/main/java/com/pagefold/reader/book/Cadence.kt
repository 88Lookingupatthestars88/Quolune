package com.pagefold.reader.book

/**
 * 按字的轻重估时间：句末停顿最长，逗号次之。
 * 播放器块内插值与库房跳段共用这一把尺子。
 */
object Cadence {

    /** 一个字占几份时间。 */
    fun weight(c: Char): Float = when (c) {
        '。', '！', '？', '…', '；', '!', '?', ';' -> 8f
        '，', '、', '：', ',', ':' -> 3f
        '」', '』', '”', '）', '》' -> 2f
        else -> 1f
    }

    /** 前 [at] 个字占整段的几成，0..1。 */
    fun fracOf(text: String, at: Int): Float {
        if (text.isEmpty()) return 0f
        val k = at.coerceIn(0, text.length)
        var sum = 0f
        var total = 0f
        for (i in text.indices) {
            val w = weight(text[i])
            total += w
            if (i < k) sum += w
        }
        return if (total > 0f) (sum / total).coerceIn(0f, 1f) else 0f
    }

    /** 份数 [f] 落到第几个字。 */
    fun atOf(text: String, f: Float): Int {
        if (text.isEmpty()) return 0
        var total = 0f
        for (c in text) total += weight(c)
        if (total <= 0f) return 0
        val want = f.coerceIn(0f, 1f) * total
        var acc = 0f
        var k = 0
        while (k < text.length && acc < want) {
            acc += weight(text[k])
            k++
        }
        return k
    }
}
