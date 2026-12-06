package com.pagefold.reader.voice

import android.content.Context
import java.io.File

/** 主动备下的章。一本书一章一个目录，目录里是音频和 index.jsonl。 */
object Offline {

    /** index.jsonl 的一行。 */
    data class Item(
        val key: String,
        val text: String,
        val voice: String,
        val bytes: Long,
        val at: Long,
    )

    private const val FILE = "index.jsonl"

    fun root(ctx: Context): File = File(ctx.filesDir, "offline").apply { mkdirs() }

    /** 书 id 里可能有斜杠，落成目录名之前先换掉。 */
    fun safe(id: String): String =
        id.replace('/', '_').replace('\\', '_').trim().ifBlank { "x" }

    fun bookDir(ctx: Context, bookId: String): File = File(root(ctx), safe(bookId))

    fun dir(ctx: Context, bookId: String, ch: Int): File = File(bookDir(ctx, bookId), ch.toString())

    /** 这一段挪进这一章的目录，账追一行。返回落好的文件；搬不动给 null。 */
    fun park(
        ctx: Context,
        bookId: String,
        ch: Int,
        src: File,
        text: String,
        voice: String,
        /* 原文件还要留着（听过的正式区）。这时建一条硬链接，两边各删各的，谁也不连累谁。 */
        keep: Boolean = false,
    ): File? {
        val d = dir(ctx, bookId, ch)
        if (!d.exists() && !d.mkdirs()) return null
        val dst = File(d, src.name)
        if (!dst.isFile) {
            if (keep) {
                val linked = runCatching {
                    android.system.Os.link(src.absolutePath, dst.absolutePath)
                    true
                }.getOrDefault(false)
                /* 不同分区或文件系统不支持硬链接：退回复制，原文件照样留着。 */
                if (!linked) runCatching { src.copyTo(dst, true) }
            } else if (!src.renameTo(dst)) {
                runCatching { src.copyTo(dst, true); src.delete() }
            }
        }
        if (!dst.isFile) return null
        if (!keep && src.absolutePath != dst.absolutePath) runCatching { if (src.exists()) src.delete() }
        val line = listOf(
            src.nameWithoutExtension,
            text.replace('\t', ' ').replace('\n', ' ').take(200),
            voice.replace('\t', ' '),
            dst.length().toString(),
            System.currentTimeMillis().toString(),
        ).joinToString("\t")
        synchronized(this) {
            runCatching {
                java.io.FileOutputStream(File(d, FILE), true).use { o ->
                    o.write((line + "\n").toByteArray(Charsets.UTF_8))
                }
            }
        }
        return dst
    }

    /** 这一章备下的条目。盘上已经没有的条目不列。 */
    fun items(ctx: Context, bookId: String, ch: Int): List<Item> {
        val d = dir(ctx, bookId, ch)
        val f = File(d, FILE)
        if (!f.exists()) return emptyList()
        /* 同一句备过两次就留后一条。 */
        val last = LinkedHashMap<String, Item>()
        runCatching {
            f.bufferedReader().useLines { seq ->
                seq.forEach { ln ->
                    val p = ln.split('\t')
                    if (p.size < 5) return@forEach
                    val bytes = p[3].toLongOrNull() ?: return@forEach
                    val at = p[4].toLongOrNull() ?: return@forEach
                    last[p[0]] = Item(p[0], p[1], p[2], bytes, at)
                }
            }
        }
        return last.values.filter { it.key.isNotBlank() && clip(d, it.key) != null }
    }

    /** 这一句的音频文件。内容和后缀无关，只认这个名字加 [Synth] 那个落盘后缀。 */
    fun clip(d: File, key: String): File? {
        val f = File(d, "$key.qla")
        return if (f.isFile && f.length() > 512) f else null
    }

    /** 备着的书：目录名与章数。目录名是 [safe] 过的书 id。 */
    fun books(ctx: Context): List<Pair<String, Int>> =
        root(ctx).listFiles()?.mapNotNull { b ->
            if (!b.isDirectory) return@mapNotNull null
            val n = b.listFiles()?.count { it.isDirectory } ?: 0
            if (n <= 0) null else b.name to n
        }?.sortedBy { it.first }.orEmpty()

    /** 这本书备了哪几章，从小到大。 */
    fun chapters(ctx: Context, bookId: String): List<Int> =
        bookDir(ctx, bookId).listFiles()?.mapNotNull { d ->
            if (!d.isDirectory) return@mapNotNull null
            val ch = d.name.toIntOrNull() ?: return@mapNotNull null
            if (items(ctx, bookId, ch).isEmpty()) null else ch
        }?.sorted().orEmpty()

    /** 备下的章数与字节数。 */
    fun usage(ctx: Context): Pair<Int, Long> {
        var chs = 0
        var bytes = 0L
        root(ctx).listFiles()?.forEach { b ->
            if (!b.isDirectory) return@forEach
            b.listFiles()?.forEach { d ->
                if (!d.isDirectory) return@forEach
                var here = 0L
                d.listFiles()?.forEach { f ->
                    if (f.isFile && !f.name.endsWith(".jsonl")) { bytes += f.length(); here += f.length() }
                }
                if (here > 0) chs++
            }
        }
        return chs to bytes
    }

    fun drop(ctx: Context, bookId: String, ch: Int) {
        runCatching { dir(ctx, bookId, ch).deleteRecursively() }
        val b = bookDir(ctx, bookId)
        if ((b.listFiles()?.size ?: 0) == 0) runCatching { b.delete() }
    }

    fun dropBook(ctx: Context, bookId: String) {
        runCatching { bookDir(ctx, bookId).deleteRecursively() }
    }
}
