package com.pagefold.reader.voice

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File

/**
 * 一路 M4A（AAC-LC，24kHz 单声道 64kbps）编码，走系统自带的 MediaCodec 与 MediaMuxer。
 * 输入 16 位 PCM，采样率不一时就地重采样到 [RATE]。调用方 [Exporter]。
 */
internal class M4aWriter(private val file: File) {

    companion object {
        const val RATE = 24000
        const val KBPS = 64000
        /** 一帧塞给编码器的样本数。 */
        private const val CHUNK = 2048
    }

    private val codec: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private var track = -1
    private var started = false
    private var fed = 0L
    private var closed = false

    init {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 1)
        fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, KBPS)
        codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    /** 写进一段 16 位 PCM。[off] 与 [len] 是字节。 */
    fun write(pcm: ByteArray, off: Int, len: Int, rate: Int, channels: Int) {
        val ch = channels.coerceIn(1, 2)
        val step = 2 * ch
        val n = len / step
        if (n <= 0) return
        val src = ShortArray(n)
        if (ch == 1) {
            var i = 0
            while (i < n) {
                val p = off + i * 2
                src[i] = ((pcm[p].toInt() and 0xFF) or (pcm[p + 1].toInt() shl 8)).toShort()
                i++
            }
        } else {
            var i = 0
            while (i < n) {
                val p = off + i * 4
                val a = ((pcm[p].toInt() and 0xFF) or (pcm[p + 1].toInt() shl 8)).toShort().toInt()
                val b = ((pcm[p + 2].toInt() and 0xFF) or (pcm[p + 3].toInt() shl 8)).toShort().toInt()
                src[i] = ((a + b) / 2).toShort()
                i++
            }
        }
        feed(if (rate > 0 && rate != RATE) resample(src, rate, RATE) else src)
    }

    /** 补一段静音。 */
    fun silence(ms: Int) {
        val n = RATE * ms.coerceAtLeast(0) / 1000
        if (n <= 0) return
        feed(ShortArray(n))
    }

    /** 收尾并把文件封好。 */
    fun finish() {
        feed(ShortArray(RATE * 20 / 1000))
        pump(false)
        val ii = codec.dequeueInputBuffer(10_000)
        if (ii >= 0) {
            codec.queueInputBuffer(ii, 0, 0, fed * 1_000_000L / RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        }
        pump(true)
        close()
    }

    /** 半路失败时收场，把编解码器与封装器都放掉。 */
    fun close() {
        if (closed) return
        closed = true
        runCatching { codec.stop() }
        runCatching { codec.release() }
        if (started) runCatching { muxer.stop() }
        runCatching { muxer.release() }
    }

    private fun feed(src: ShortArray) {
        var i = 0
        while (i < src.size) {
            val ii = codec.dequeueInputBuffer(10_000)
            if (ii < 0) {
                pump(false)
                continue
            }
            val buf = codec.getInputBuffer(ii)
            if (buf == null) {
                pump(false)
                continue
            }
            buf.clear()
            val cap = buf.remaining() / 2
            val n = minOf(cap, src.size - i, CHUNK)
            var k = 0
            while (k < n) {
                val v = src[i + k].toInt()
                buf.put((v and 0xFF).toByte())
                buf.put(((v shr 8) and 0xFF).toByte())
                k++
            }
            buf.limit(n * 2)
            buf.position(0)
            codec.queueInputBuffer(ii, 0, n * 2, fed * 1_000_000L / RATE, 0)
            fed += n
            i += n
            pump(false)
        }
    }

    /** 把编码器里出来的都倒进封装器。[eos] 为真时一直等到尾帧。 */
    private fun pump(eos: Boolean) {
        val info = MediaCodec.BufferInfo()
        var guard = 0
        while (true) {
            val oi = codec.dequeueOutputBuffer(info, if (eos) 10_000 else 0)
            when {
                oi == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!eos || guard++ > 200) return
                }
                oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!started) {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        started = true
                    }
                }
                oi >= 0 -> {
                    val buf = codec.getOutputBuffer(oi)
                    val cfg = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (buf != null && info.size > 0 && !cfg) {
                        if (!started) {
                            track = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            started = true
                        }
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        muxer.writeSampleData(track, buf, info)
                    }
                    codec.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    /** 重采样：Hann 窗的 sinc 插值，16 抽头。降采样时截止降到输出奈奎斯特。 */
    private fun resample(x: ShortArray, from: Int, to: Int): ShortArray {
        if (from <= 0 || from == to || x.isEmpty()) return x
        val n = (x.size.toLong() * to / from).toInt().coerceAtLeast(1)
        val y = ShortArray(n)
        val step = from.toDouble() / to
        val half = 8
        val fc = 0.45 * minOf(1.0, to.toDouble() / from)
        val twoFc = 2.0 * fc
        val taps = 2 * half + 1
        val table = Array(taps) { DoubleArray(taps) }
        val sum = DoubleArray(taps)
        for (q in 0 until taps) {
            val frac = q.toDouble() / taps
            var acc = 0.0
            for (k in 0 until taps) {
                val t = (k - half) - frac
                val arg = twoFc * t
                val sinc = if (Math.abs(arg) < 1e-9) 1.0 else Math.sin(Math.PI * arg) / (Math.PI * arg)
                val w = if (Math.abs(t) <= half) 0.5 * (1.0 + Math.cos(Math.PI * t / half)) else 0.0
                val v = twoFc * sinc * w
                table[q][k] = v
                acc += v
            }
            sum[q] = if (Math.abs(acc) < 1e-9) 1.0 else acc
        }
        var i = 0
        while (i < n) {
            val pos = i * step
            val i0 = pos.toInt()
            val frac = pos - i0
            val q = (frac * taps).toInt().coerceIn(0, taps - 1)
            val row = table[q]
            val norm = sum[q]
            var acc = 0.0
            var k = 0
            while (k < taps) {
                val j = i0 + k - half
                if (j in x.indices) acc += x[j] * row[k]
                k++
            }
            y[i] = (acc / norm).toInt().coerceIn(-32768, 32767).toShort()
            i++
        }
        return y
    }
}
