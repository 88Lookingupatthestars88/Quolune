package com.pagefold.reader.voice

import com.pagefold.reader.play.Pcm
import java.io.File

/**
 * 一句音频的响度增益与两头静音长度。写在与音频同目录的 `.met` 里，
 * 播放时按它调音量、裁掉前导空白。调用方 [com.pagefold.reader.play.BookPlayer]。
 */
data class Tone(val gain: Float, val leadMs: Int, val tailMs: Int)

/**
 * 测一句音频的响度并把它拉到同一基准。结果按路径记在内存里，同一句不重复解码。
 * 没拉平过的 mp3、旧量法拉过的 wav 在第一次取时就地转成 16 位 wav 重拉一遍。
 */
object Gain {

    /** 这份 `.met` 的量法版本。量法换了就换这个字，旧值作废重测。 */
    private const val VER = "v2"

    private val mem = HashMap<String, Tone>()

    fun of(f: File): Tone {
        val key = f.absolutePath
        mem[key]?.let { return it }
        val t = read(f) ?: run {
            normalize(f)
            measure(f)?.also { write(f, it) } ?: Tone(1f, 0, 0)
        }
        mem[key] = t
        return t
    }

    fun forget(f: File) {
        mem.remove(f.absolutePath)
    }

    private fun met(f: File) = File(f.parentFile, f.nameWithoutExtension + ".met")

    private fun read(f: File): Tone? = runCatching {
        val m = met(f)
        if (!m.isFile) return null
        val p = m.readText().trim().split('\t')
        if (p.size < 4 || p[0] != VER) return null
        Tone(p[1].toFloat(), p[2].toInt(), p[3].toInt())
    }.getOrNull()

    private fun write(f: File, t: Tone) {
        runCatching { met(f).writeText("$VER\t${t.gain}\t${t.leadMs}\t${t.tailMs}") }
    }

    /**
     * 把一句音频拉平：mp3 先解码，统一存成 16 位 wav，响度按 [Loud] 的量法落到 [Loud.TARGET]。
     * 失败就不动原文件。
     */
    fun normalize(f: File): Boolean {
        val b = runCatching { f.readBytes() }.getOrNull() ?: return false
        val wav = if (b.size >= 12 && b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte()) b
        else {
            val raw = runCatching { Pcm.read(f) }.getOrNull() ?: return false
            if (raw.pcm.isEmpty()) return false
            Wav.pcm(raw.pcm, raw.rate, raw.channels)
        }
        val lv = runCatching { Wav.level(Wav.fix(wav), 100) }.getOrNull() ?: return false
        val ok = runCatching { f.writeBytes(lv); true }.getOrDefault(false)
        mem.remove(f.absolutePath)
        return ok
    }

    private fun measure(f: File): Tone? {
        val raw = runCatching { Pcm.read(f) }.getOrNull() ?: return null
        val a = Loud.of(raw.pcm, 0, raw.pcm.size, raw.channels, raw.rate)
        val p = a[0]
        if (p <= 1e-4f) return Tone(1f, 0, 0)
        val g = (Loud.TARGET / p).coerceIn(0.25f, 4f)
        return Tone(g, a[1].toInt(), a[2].toInt())
    }
}
