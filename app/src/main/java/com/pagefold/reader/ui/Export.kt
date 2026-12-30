package com.pagefold.reader.ui

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import com.pagefold.reader.voice.Exporter
import com.pagefold.reader.voice.OutClip
import java.io.File
import java.io.OutputStream

/** 导出用的文件夹：系统「选文件夹」给的那棵树（SAF）。 */
internal object Tree {

    /** 树的根，当作那一层的父。 */
    private fun root(tree: Uri): Uri {
        val id = DocumentsContract.getTreeDocumentId(tree)
        return DocumentsContract.buildDocumentUriUsingTree(tree, id)
    }

    /** 这一层下面有哪些孩子：文档 id、显示名、类型。 */
    private fun kids(ctx: Context, tree: Uri, parent: Uri): List<Triple<String, String, String>> {
        val out = ArrayList<Triple<String, String, String>>()
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent))
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        runCatching {
            ctx.contentResolver.query(uri, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: ""
                    val mime = c.getString(2) ?: ""
                    out.add(Triple(id, name, mime))
                }
            }
        }
        return out
    }

    private fun findDir(ctx: Context, tree: Uri, parent: Uri, name: String): Uri? {
        val hit = kids(ctx, tree, parent).firstOrNull { it.second == name && it.third == DocumentsContract.Document.MIME_TYPE_DIR }
            ?: return null
        return DocumentsContract.buildDocumentUriUsingTree(tree, hit.first)
    }

    /** 这一层下面叫 [name] 的文件夹；没有就建。 */
    fun dir(ctx: Context, tree: Uri, name: String): Uri? {
        val parent = root(tree)
        findDir(ctx, tree, parent, name)?.let { return it }
        return runCatching {
            DocumentsContract.createDocument(ctx.contentResolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, name)
        }.getOrNull()
    }

    /** 同一层里没被占过的名字。重名就加 (2)(3)。 */
    private fun free(ctx: Context, tree: Uri, dir: Uri, name: String): String {
        val used = kids(ctx, tree, dir).mapTo(HashSet()) { it.second }
        if (name !in used) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 2
        while (true) {
            val tryName = "$base ($i)$ext"
            if (tryName !in used) return tryName
            i++
        }
    }

    /** 开一个能写的流。文档提供方认的模式不一样，逐个试。 */
    private fun streamOf(ctx: Context, uri: Uri): OutputStream? {
        for (mode in listOf("w", "wt", "rw")) {
            val s = runCatching { ctx.contentResolver.openOutputStream(uri, mode) }.getOrNull()
            if (s != null) return s
        }
        val fd = runCatching { ctx.contentResolver.openFileDescriptor(uri, "w") }.getOrNull() ?: return null
        return runCatching { ParcelFileDescriptor.AutoCloseOutputStream(fd) }.getOrNull()
    }

    /**
     * 写一个文件：先编成缓存里的临时文件，编好了再建文档、整份写进去。
     *
     * @param note 出错时补一句原因
     * @return 写进去几句；−1 建不了夹、−2 建不了文件、−3 打不开输出、−4 写的时候出错、−5 没读得出音频
     */
    fun write(ctx: Context, tree: Uri, clip: OutClip, gapMs: Int, note: (String) -> Unit = {}): Int {
        val folder = dir(ctx, tree, clip.folder) ?: return -1
        var tmp: File? = null
        var tmpErr = ""
        try {
            tmp = File.createTempFile("export-", ".m4a", ctx.cacheDir)
        } catch (e: Throwable) {
            tmpErr = e.javaClass.simpleName + ": " + (e.message.orEmpty())
        }
        val temp = tmp
        if (temp == null) {
            note("临时文件建不出来 ${tmpErr.take(48)}")
            return -4
        }
        var noDoc = false
        val n = Exporter.write(clip, gapMs, temp, open = { name ->
            val s = runCatching {
                val uri = DocumentsContract.createDocument(
                    ctx.contentResolver, folder, "audio/mp4", free(ctx, tree, folder, name),
                ) ?: return@runCatching null
                streamOf(ctx, uri) ?: run {
                    runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, uri) }
                    note("这个文件夹不让写")
                    null
                }
            }.getOrNull()
            if (s == null) noDoc = true
            s
        }, note = note)
        return when {
            n > 0 -> n
            noDoc -> -2
            n == -2 -> -3
            n == 0 -> -5
            else -> -4
        }
    }

    /** 这棵树给人看的名。拿不到就给空串。 */
    fun label(ctx: Context, tree: Uri): String = runCatching {
        ctx.contentResolver.query(
            root(tree),
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0).orEmpty() else "" } ?: ""
    }.getOrDefault("")
}
