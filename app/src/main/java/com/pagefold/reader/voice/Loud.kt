package com.pagefold.reader.voice

/**
 * 句子响度的统一量法：20 毫秒一帧，取说话帧 RMS 的 90 分位。
 * 只用开口说话的那些帧，句首句尾的静音、句内气口都不影响这个数。
 */
internal object Loud {

    /** 归一化的目标电平。 */
    const val TARGET = 0.16f

    /** 说话帧的地板，低于它的帧当静音。 */
    private const val FLOOR = 0.004f

    /** 相对本句响度的门：比 90 分位低这么多的帧算前后空白。 */
    private const val EDGE = 0.10f

    /**
     * 量一段 16 位 PCM。
     *
     * @return 三格：[响度, 前导静音毫秒, 尾部静音毫秒]。没有说话帧时响度为 0
     */
    fun of(b: ByteArray, off: Int, len: Int, ch: Int, rate: Int): FloatArray {
        val c = ch.coerceIn(1, 2)
        val r = rate.coerceAtLeast(8000)
        val frame = (r * 20 / 1000) * c
        if (frame <= 0 || len < frame * 2) return floatArrayOf(0f, 0f, 0f)
        val n = len / (2 * frame)
        val all = FloatArray(n)
        val vals = FloatArray(n)
        var count = 0
        var f = 0
        while (f < n) {
            var sum = 0.0
            val base = off + f * frame * 2
            var i = 0
            while (i < frame) {
                val p = base + i * 2
                val v = ((b[p].toInt() and 0xFF) or (b[p + 1].toInt() shl 8)).toShort().toInt()
                sum += (v / 32768.0) * (v / 32768.0)
                i++
            }
            val rms = Math.sqrt(sum / frame).toFloat()
            all[f] = rms
            if (rms >= FLOOR) vals[count++] = rms
            f++
        }
        if (count == 0) return floatArrayOf(0f, 0f, 0f)
        vals.sort(0, count)
        val at = (count * 0.9f).toInt().coerceIn(0, count - 1)
        val p90 = vals[at]
        /* 前后空白按本句响度的十分之一算门，底噪不会把空白吃掉。 */
        val thr = Math.max(FLOOR, p90 * EDGE)
        var first = -1
        var last = -1
        f = 0
        while (f < n) {
            if (all[f] >= thr) {
                if (first < 0) first = f
                last = f
            }
            f++
        }
        if (first < 0) return floatArrayOf(p90, 0f, 0f)
        val lead = (first * 20 - 40).coerceAtLeast(0)
        val tail = ((n - 1 - last) * 20 - 20).coerceAtLeast(0)
        return floatArrayOf(p90, lead.toFloat(), tail.toFloat())
    }
}
