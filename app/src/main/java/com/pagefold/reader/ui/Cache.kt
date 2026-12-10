package com.pagefold.reader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagefold.reader.App
import com.pagefold.reader.book.Chapters
import com.pagefold.reader.kit.Empty
import com.pagefold.reader.kit.IconBtn
import com.pagefold.reader.kit.LocalSkin
import com.pagefold.reader.kit.Sz
import com.pagefold.reader.kit.tap
import com.pagefold.reader.voice.Audition
import com.pagefold.reader.voice.Offline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.pagefold.reader.kit.LocalListRoom

/** 备着的一本书。 */
private data class CachedBook(val id: String, val title: String, val chs: Int, val bytes: Long)

/** 备下的章：书 → 章 → 句子，读的是 offline 目录。 */
@Composable
fun CacheScreen(app: App, onBack: () -> Unit) {
    val skin = LocalSkin.current
    var book by remember { mutableStateOf<String?>(null) }
    var ch by remember { mutableIntStateOf(-1) }
    var gen by remember { mutableIntStateOf(0) }

    fun up() {
        when {
            ch >= 0 -> ch = -1
            book != null -> book = null
            else -> onBack()
        }
    }

    BackHandler { up() }

    fun dropLater(block: suspend () -> Unit) {
        app.work.launch {
            runCatching { block() }
            withContext(Dispatchers.Main) { gen++ }
        }
    }

    /* 三层的取数初值都是 null：null = 还没回来，这时不画空态。 */
    val books by produceState<List<CachedBook>?>(null, gen) {
        value = withContext(Dispatchers.IO) {
            val title = runCatching { app.shelf.all().associate { it.id to it.title } }
                .getOrDefault(emptyMap())
            Offline.books(app).map { (id, n) ->
                var bytes = 0L
                Offline.chapters(app, id).forEach { c -> bytes += Offline.items(app, id, c).sumOf { it.bytes } }
                CachedBook(id, title[id] ?: id, n, bytes)
            }
        }
    }

    val chs by produceState<List<Int>?>(null, book, gen) {
        val b = book ?: return@produceState
        value = withContext(Dispatchers.IO) { Offline.chapters(app, b) }
    }

    val names by produceState(emptyList<String>(), book) {
        val b = book ?: return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching { Chapters.cached(app, b)?.map { it.title.trim() } }.getOrNull()
                ?: emptyList()
        }
    }

    /** 二级与三级共用：每章几段。 */
    val counts by produceState(emptyMap<Int, Int>(), book, gen) {
        val b = book ?: return@produceState
        value = withContext(Dispatchers.IO) {
            Offline.chapters(app, b).associateWith { Offline.items(app, b, it).size }
        }
    }

    val lines by produceState<List<Offline.Item>?>(null, book, ch, gen) {
        val b = book
        val c = ch
        if (b == null || c < 0) return@produceState
        value = withContext(Dispatchers.IO) { Offline.items(app, b, c) }
    }

    val here = book
    val head = when {
        here == null -> "备下的章"
        ch >= 0 -> names.getOrNull(ch)?.ifBlank { "第 ${ch + 1} 章" } ?: "第 ${ch + 1} 章"
        else -> books.orEmpty().firstOrNull { it.id == here }?.title ?: here
    }
    val sub = when {
        here == null -> books?.let { "${it.size} 本 · ${size(it.sumOf { b -> b.bytes })}" }.orEmpty()
        ch >= 0 -> lines?.let { "${it.size} 句 · ${size(it.sumOf { l -> l.bytes })}" }.orEmpty()
        else -> chs?.let { "${it.size} 章" }.orEmpty()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, end = Sz.gutter, top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBtn(Icons.Default.ArrowBack, "返回", { up() })
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        head, fontSize = 20.sp, color = skin.ink,
                        fontWeight = FontWeight.SemiBold, fontFamily = skin.titleFont, maxLines = 2
                    )
                    Text(sub, fontSize = 11.sp, color = skin.inkDim)
                }
            }

            when {
                here == null -> {
                    if (books != null && books.orEmpty().isEmpty()) {
                        Empty(Icons.Default.PlayArrow, "这里空着", "还没有备下的章。")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(bottom = LocalListRoom.current),
                            contentPadding = PaddingValues(start = Sz.gutter, end = Sz.gutter, bottom = 30.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(books.orEmpty(), key = { it.id }) { b ->
                                GroupRow(
                                    title = b.title,
                                    sub = "${b.chs} 章 · ${size(b.bytes)}",
                                    dropText = "整本删掉",
                                    onOpen = { book = b.id },
                                    onDrop = { dropLater { Offline.dropBook(app, b.id) } },
                                )
                            }
                        }
                    }
                }

                ch < 0 -> {
                    if (chs != null && chs.orEmpty().isEmpty()) {
                        Empty(Icons.Default.PlayArrow, "这里空着", "这一本还没备下章。")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(bottom = LocalListRoom.current),
                            contentPadding = PaddingValues(start = Sz.gutter, end = Sz.gutter, bottom = 30.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(chs.orEmpty(), key = { it }) { c ->
                                val nm = names.getOrNull(c).orEmpty().trim()
                                GroupRow(
                                    title = nm.ifBlank { "第 ${c + 1} 章" },
                                    sub = "${counts[c] ?: 0} 句",
                                    dropText = "删掉这一章",
                                    onOpen = { ch = c },
                                    onDrop = { dropLater { Offline.drop(app, here, c) } },
                                )
                            }
                        }
                    }
                }

                else -> {
                    if (lines != null && lines.orEmpty().isEmpty()) {
                        Empty(Icons.Default.PlayArrow, "这里空着", "这一章没有备下的句子。")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(bottom = LocalListRoom.current),
                            contentPadding = PaddingValues(start = Sz.gutter, end = Sz.gutter, bottom = 30.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(lines.orEmpty(), key = { it.key }) { ln ->
                                LineRow(
                                    ln = ln,
                                    playing = Audition.playingId == ln.key,
                                    onPlay = {
                                        if (Audition.playingId == ln.key) Audition.stop()
                                        else {
                                            val f = Offline.clip(Offline.dir(app, here, ch), ln.key)
                                            if (f != null) Audition.play(ln.key, f.absolutePath)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 一级、二级的那一行：标题、账、删除。 */
@Composable
private fun GroupRow(
    title: String,
    sub: String,
    dropText: String,
    onOpen: () -> Unit,
    onDrop: () -> Unit,
) {
    val s = LocalSkin.current
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(s.rCard))
            .background(s.surface)
            .border(1.dp, s.hairSoft, RoundedCornerShape(s.rCard))
            .tap { onOpen() }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(title, fontSize = 14.sp, color = s.ink, maxLines = 2, lineHeight = 19.sp)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sub, fontSize = 10.sp, color = s.inkFaint, modifier = Modifier.weight(1f))
            Text(
                dropText, fontSize = 11.sp, color = s.flame,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).tap { onDrop() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

/** 备下的一句话。 */
@Composable
private fun LineRow(ln: Offline.Item, playing: Boolean, onPlay: () -> Unit) {
    val s = LocalSkin.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(s.rCard))
            .background(s.surface)
            .border(1.dp, s.hairSoft, RoundedCornerShape(s.rCard))
            .padding(start = 12.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(ln.text, fontSize = 13.sp, color = s.ink, maxLines = 3, lineHeight = 18.sp)
            Spacer(Modifier.height(3.dp))
            Text(
                listOf(ln.voice, stamp(ln.at), size(ln.bytes)).filter { it.isNotBlank() }
                    .joinToString(" · "),
                fontSize = 10.sp, color = s.inkFaint, maxLines = 1
            )
        }
        Box(
            Modifier.size(36.dp).clip(CircleShape)
                .background(if (playing) s.flame.copy(alpha = 0.16f) else Color.Transparent)
                .tap { onPlay() },
            contentAlignment = Alignment.Center
        ) {
            if (playing) Box(Modifier.size(11.dp).clip(RoundedCornerShape(2.dp)).background(s.flame))
            else Icon(Icons.Default.PlayArrow, null, tint = s.inkDim, modifier = Modifier.size(19.dp))
        }
    }
}

private fun stamp(at: Long): String =
    SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(at))

private fun size(b: Long): String = when {
    b >= 1024L * 1024 * 1024 -> "%.1f GB".format(b / 1024.0 / 1024 / 1024)
    b >= 1024L * 1024 -> "%.1f MB".format(b / 1024.0 / 1024)
    b >= 1024L -> "%.0f KB".format(b / 1024.0)
    else -> "$b B"
}
