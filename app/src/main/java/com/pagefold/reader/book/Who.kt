package com.pagefold.reader.book

import android.content.Context
import com.google.gson.JsonParser
import java.io.File

/**
 * 这本书里每一句对白归谁。一行一句，是唯一的账。
 *
 * [Lines] 的文件、句数、阅读页的名字签、朗读时的说话人，都从这一份派生。
 * 加人、删人只改这里。
 *
 * @param ch 章号（0 起，跟 [Chapters] 那张表同一套编号）
 * @param at 章内偏移，指向引号里第一个字
 * @param who 归谁。空串与 [Lines.UNSURE] 都是「没认出」
 * @param text 引号里那一段，掐过 120 字
 */
data class Said(
    val ch: Int,
    val at: Int,
    val who: String,
    val text: String,
)

/** 一句话归谁的那本账。一本书一份，只有判据和 [Pin] 能改它。 */
object Who {

    /** 账的版本。存法一改就加一，老书按没有账处理，重扫一次。 */
    const val VER = 1

    private const val FILE = "who.jsonl"
    private const val VFILE = "who.ver"

    /* 只缓存「章号 → 偏移 → 归谁」这份薄的。整本账几百兆字的时候不进内存。 */
    private val chapMem = object :
        LinkedHashMap<String, Map<Int, Map<Int, String>>>(8, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Map<Int, Map<Int, String>>>?) =
            size > 3
    }

    private fun file(ctx: Context, bookId: String): File =
        File(File(ctx.filesDir, "lines"), bookId).let { File(it, FILE) }

    fun dir(ctx: Context, bookId: String): File = File(File(ctx.filesDir, "lines"), bookId)

    /** 这本书有没有建过账，而且版本对得上。 */
    fun has(ctx: Context, bookId: String): Boolean {
        val f = file(ctx, bookId)
        if (!f.exists() || f.length() <= 4) return false
        val v = runCatching { File(dir(ctx, bookId), VFILE).readText().trim().toInt() }.getOrNull() ?: 0
        return v == VER
    }

    fun drop(ctx: Context, bookId: String) {
        synchronized(chapMem) { chapMem.remove(bookId) }
        runCatching { file(ctx, bookId).delete() }
        runCatching { File(dir(ctx, bookId), VFILE).delete() }
    }

    /**
     * 按人分的句库文件还在、总账没了时，拿那些文件把账拼回来。
     *
     * 文件名是名字的 hash，靠 index.json 里那份名单反查。
     *
     * @return 拼出来了没有
     */
    fun repair(ctx: Context, bookId: String): Boolean {
        if (has(ctx, bookId)) return true
        val d = Lines.dir(ctx, bookId)
        if (!d.exists()) return false
        val idx = File(d, "index.json")
        if (!idx.exists()) return false
        val who = runCatching {
            JsonParser.parseString(idx.readText()).asJsonObject.entrySet()
                .map { it.key }.filter { !it.startsWith("_") }
        }.getOrNull().orEmpty()
        if (who.isEmpty()) return false
        val out = ArrayList<Said>(8192)
        who.forEach { n ->
            val f = Lines.file(ctx, bookId, n)
            if (f.exists()) out += readSaid(f, n)
        }
        if (out.isEmpty()) return false
        write(ctx, bookId, out)
        return true
    }

    /** 一行是「章\t偏移\t原文」。 [who] 就是这个文件的归主。 */
    private fun readSaid(f: File, who: String): List<Said> {
        val out = ArrayList<Said>(64)
        runCatching {
            f.bufferedReader().useLines { seq ->
                for (ln in seq) {
                    val a = ln.indexOf('\t')
                    if (a <= 0) continue
                    val b = ln.indexOf('\t', a + 1)
                    if (b <= a) continue
                    val ch = ln.substring(0, a).toIntOrNull() ?: continue
                    val at = ln.substring(a + 1, b).toIntOrNull() ?: continue
                    out += Said(ch, at, who, ln.substring(b + 1))
                }
            }
        }
        return out
    }

    /** 全部。盘上没有就空表。 */
    fun of(ctx: Context, bookId: String): List<Said> {
        val f = file(ctx, bookId)
        val out = ArrayList<Said>(4096)
        if (!f.exists()) return out
        runCatching {
            f.bufferedReader().useLines { seq ->
                seq.forEach { ln ->
                    val a = ln.indexOf('\t')
                    if (a <= 0) return@forEach
                    val b = ln.indexOf('\t', a + 1)
                    if (b <= a) return@forEach
                    val c = ln.indexOf('\t', b + 1)
                    val ch = ln.substring(0, a).toIntOrNull() ?: return@forEach
                    val at = ln.substring(a + 1, b).toIntOrNull() ?: return@forEach
                    val who = ln.substring(b + 1, if (c < 0) ln.length else c)
                    val tx = if (c < 0) "" else ln.substring(c + 1)
                    out += Said(ch, at, who, tx)
                }
            }
        }
        return out
    }

    /** 章号 → 章内偏移 → 归谁。阅读页的名字签按章取，不整本翻。 */
    fun byChapter(ctx: Context, bookId: String): Map<Int, Map<Int, String>> {
        synchronized(chapMem) { chapMem[bookId]?.let { return it } }
        val out = HashMap<Int, HashMap<Int, String>>(64)
        of(ctx, bookId).forEach { s ->
            out.getOrPut(s.ch) { HashMap(256) }[s.at] = s.who
        }
        synchronized(chapMem) { chapMem[bookId] = out }
        return out
    }

    /** 落盘。先写 `.part` 再改名，写到一半被杀不会留下半本书。 */
    fun write(ctx: Context, bookId: String, list: List<Said>) {
        val d = dir(ctx, bookId)
        if (!d.exists()) d.mkdirs()
        val f = file(ctx, bookId)
        val tmp = File(d, FILE + ".part")
        runCatching {
            java.io.BufferedWriter(
                java.io.OutputStreamWriter(
                    java.io.FileOutputStream(tmp).buffered(1 shl 16), Charsets.UTF_8,
                )
            ).use { w ->
                list.forEach { s ->
                    w.write(s.ch.toString() + "\t" + s.at + "\t" + s.who + "\t" +
                        s.text.replace('\t', ' ').take(120) + "\n")
                }
            }
            if (!tmp.renameTo(f)) { tmp.copyTo(f, true); tmp.delete() }
            File(d, VFILE).writeText(VER.toString())
        }.onFailure { runCatching { tmp.delete() } }
        synchronized(chapMem) { chapMem.remove(bookId) }
    }

    /**
     * 按账展开成 [Lines] 读的那些文件：每个人一份 jsonl、index.json、ver。
     * 二进制索引全部作废，读到的时候再建。
     *
     * @param names 建账时名单上有谁，写进 index.json。
     */
    fun derive(ctx: Context, bookId: String, list: List<Said>, names: List<String>) {
        val d = Lines.dir(ctx, bookId)
        if (!d.exists()) d.mkdirs()
        runCatching {
            d.listFiles()?.forEach {
                if (it.name.endsWith(".jsonl") && it.name != FILE) it.delete()
                if (it.name.endsWith(".idx")) it.delete()
            }
        }
        /* 账换了，按人读的那份内存索引跟着作废。 */
        LineIndex.forget(bookId)
        /* 按人分组，人内按章、按位置。同一时刻只开一个写句柄。 */
        val sorted = list.sortedWith(compareBy({ it.who }, { it.ch }, { it.at }))
        val cnt = LinkedHashMap<String, Int>(64)
        var cur = ""
        var bw: java.io.BufferedWriter? = null
        try {
            sorted.forEach { s ->
                val w = s.who.ifBlank { Lines.UNSURE }
                if (w != cur) {
                    runCatching { bw?.close() }
                    bw = java.io.BufferedWriter(
                        java.io.OutputStreamWriter(
                            java.io.FileOutputStream(Lines.file(ctx, bookId, w)).buffered(1 shl 15),
                            Charsets.UTF_8,
                        )
                    )
                    cur = w
                }
                bw?.write(s.ch.toString() + "\t" + s.at + "\t" + s.text.replace('\t', ' ') + "\n")
                cnt[w] = (cnt[w] ?: 0) + 1
            }
        } finally {
            runCatching { bw?.close() }
        }
        val idx = com.google.gson.JsonObject()
        cnt.forEach { (k, v) -> idx.addProperty(k, v) }
        val arr = com.google.gson.JsonArray()
        names.forEach { arr.add(it) }
        idx.add("_names", arr)
        runCatching { File(d, "index.json").writeText(idx.toString()) }
        runCatching { File(d, "ver").writeText(Lines.LINES_VER.toString()) }
        Lines.reset(bookId, cnt)
    }
}
