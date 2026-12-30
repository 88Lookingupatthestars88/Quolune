package com.pagefold.reader.voice

import java.io.File
import java.io.OutputStream

/** 一个导出的音频文件：哪本书的第几章、按顺序拼哪几句。调用方 [com.pagefold.reader.ui.StoreScreen]。 */
internal class OutClip(
    /** 放到哪个文件夹，书名。 */
    val folder: String,
    /** 文件名，带 .m4a。 */
    val name: String,
    /** 按顺序的句子音频。 */
    val files: List<File>,
)

/** 把一摞句子拼成一个 M4A。句首空白按 [Loud] 裁，句间补 [gapMs] 静音。 */
internal object Exporter {

    /**
     * 写一个文件。先编进 [temp]，整条编完才向 [open] 要输出流。
     *
     * @param note 出错时写一句原因，给页面上那行字用
     * @return 写进去几句；一句都解不开时是 0，输出流打不开是 −2，读或编码出错是 −1
     */
    fun write(
        clip: OutClip,
        gapMs: Int,
        temp: File,
        open: (String) -> OutputStream?,
        note: (String) -> Unit = {},
    ): Int {
        var out: OutputStream? = null
        var writer: M4aWriter? = null
        try {
            var parts = 0
            for (f in clip.files) {
                val raw = runCatching { com.pagefold.reader.play.Pcm.read(f) }.getOrNull() ?: continue
                if (raw.pcm.isEmpty()) continue
                if (writer == null) writer = M4aWriter(temp)
                val w = writer
                if (parts > 0 && gapMs > 0) w.silence(gapMs)
                val ch = raw.channels.coerceIn(1, 2)
                val step = 2 * ch
                val lead = Loud.of(raw.pcm, 0, raw.pcm.size, ch, raw.rate)[1].toInt().coerceAtLeast(0)
                val from = ((lead.toLong() * raw.rate / 1000) * step).coerceIn(0L, raw.pcm.size.toLong()).toInt()
                w.write(raw.pcm, from, raw.pcm.size - from, raw.rate, ch)
                parts++
            }
            if (writer == null) return 0
            writer.finish()
            if (!hasFtyp(temp)) {
                note("封装出来不是 m4a")
                return -1
            }
            val s = open(clip.name) ?: return -2
            out = s
            temp.inputStream().use { src -> src.copyTo(s) }
            s.flush()
            return parts
        } catch (e: Throwable) {
            note(e.javaClass.simpleName + (e.message?.let { ": $it" } ?: ""))
            runCatching { writer?.close() }
            return -1
        } finally {
            runCatching { out?.close() }
            runCatching { temp.delete() }
        }
    }

    /** 文件头是不是装着一个 MP4 容器。 */
    private fun hasFtyp(f: File): Boolean = runCatching {
        if (f.length() < 16) return@runCatching false
        val h = f.inputStream().use { s -> ByteArray(8).also { s.read(it) } }
        String(h, 4, 4, Charsets.US_ASCII) == "ftyp"
    }.getOrDefault(false)
}
