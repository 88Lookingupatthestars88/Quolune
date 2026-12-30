package com.pagefold.reader.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagefold.reader.App
import com.pagefold.reader.field.Bg
import com.pagefold.reader.field.Pages
import com.pagefold.reader.field.Settings
import com.pagefold.reader.kit.Btn
import com.pagefold.reader.kit.BtnKind
import com.pagefold.reader.kit.Empty
import com.pagefold.reader.kit.IconBtn
import com.pagefold.reader.kit.LocalListRoom
import com.pagefold.reader.kit.LocalSkin
import com.pagefold.reader.kit.Paper
import com.pagefold.reader.kit.PickChip
import com.pagefold.reader.kit.Sz
import com.pagefold.reader.kit.tap
import com.pagefold.reader.book.Cadence
import com.pagefold.reader.voice.Audition
import com.pagefold.reader.voice.LedgerEntry
import com.pagefold.reader.voice.OutClip
import com.pagefold.reader.voice.segCountOf
import com.pagefold.reader.voice.Mark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 家底里的那几本账。 */
enum class StoreKind(val title: String) {
    AUDIO("合成的段落"),
    /* 试听留下的，单列一本账。音色页「听一下」与复刻页「听听像不像」的产物进这里。 */
    TRIAL("试听留下的"),
    COVER("换过的封面"),
    BOOK("库里的书"),
    VOICE("自配的音色"),
    BG("换过的底子"),
}

/** 清单上的一件。 */
private data class Piece(
    val id: String,
    val title: String,
    val sub: String,
    val bytes: Long = 0L,
    val play: String? = null,
    /** 这一行代表的那几段。删的时候按它删。 */
    val keys: List<String> = emptyList(),
    /** 点这一行到下一层。 */
    val into: Boolean = false,
    /** 从这一条音频的几成处开始放，0..1。段落落在块中间时靠它跳。 */
    val at: Float = 0f,
    /** 播放止点，0..1。 */
    val until: Float = 1f,
)

/** 一层列表：行，以及页头该写的那句。 */
private class Level(val rows: List<Piece>, val head: String)

@Composable
fun StoreScreen(
    kind: StoreKind,
    s: Settings,
    app: App,
    list: LazyListState,
    onBack: () -> Unit,
    onChanged: () -> Unit,
) {
    val skin = LocalSkin.current
    var rows by remember { mutableStateOf<List<Piece>>(emptyList()) }
    var head by remember { mutableStateOf(kind.title) }
    /* 取数还没回来。这时不画空态。 */
    var loaded by remember(kind) { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var gen by remember { mutableStateOf(0) }
    /* 进到哪本书、哪一章。书的 key 见 [shelfKeyOf]；章 −1 = 还停在章那一层。 */
    var openBook by remember(kind) { mutableStateOf<String?>(null) }
    var openCh by remember(kind) { mutableIntStateOf(-1) }
    // 谁在响只有 Audition 知道。这里跟着它走，不另存一份。
    val playing = Audition.playingId
    var msg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    /** 正在删的进度：已删 / 总数。两格都是 0 = 没在删。 */
    var doing by remember { mutableStateOf(0 to 0) }
    /** 等着确认的那一批。null = 没有在问。 */
    var sure by remember { mutableStateOf<Set<String>?>(null) }
    /* 导出：选范围、选粒度、选存到哪儿。 */
    var exAsk by remember { mutableStateOf(false) }
    var exScope by remember { mutableStateOf(0) }
    var exEach by remember { mutableStateOf(false) }
    var exTotal by remember { mutableStateOf(0) }
    var exDone by remember { mutableStateOf(0) }
    /** 纸上那份导出计划。进纸时在后台算。 */
    var exPlan by remember { mutableStateOf<ExportPlan?>(null) }
    /** 按了停。 */
    val exStop = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    /** 选完文件夹要接着导的那一批。 */
    var exGo by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    val dirPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) {
            exGo = false
            return@rememberLauncherForActivityResult
        }
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        app.field.edit { it.copy(exportTree = uri.toString(), exportDir = Tree.label(ctx, uri)) }
    }

    fun up() {
        when {
            openCh >= 0 -> openCh = -1
            openBook != null -> openBook = null
            else -> { onBack(); return }
        }
        picked = emptySet()
    }

    BackHandler { up() }

    LaunchedEffect(kind, gen, openBook, openCh) {
        val got = withContext(Dispatchers.IO) {
            runCatching { load(kind, app, openBook, openCh) }.getOrNull()
        }
        val list = got?.rows.orEmpty().distinctBy { it.id }
        rows = list
        head = got?.head ?: kind.title
        loaded = true
        picked = picked.filter { id -> list.any { it.id == id } }.toSet()
    }

    /* 页头只写点进来的那个标题。 */

    val allOn = rows.isNotEmpty() && picked.size == rows.size

    /* 选的是书或章那一层的行：按章成文件，不问粒度。 */
    val pickedWhole = picked.any { it.startsWith("b:") || it.startsWith("c:") }

    /* 按选中的那一批开始导出。没选过文件夹就先去选。 */
    fun beginExport() {
        val tree = s.exportTree
        if (tree.isEmpty()) {
            exGo = true
            dirPick.launch(null)
            return
        }
        val plan = exPlan ?: return
        exAsk = false
        if (plan.clips.isEmpty()) {
            msg = "没有可导出的句子"
            return
        }
        exStop.set(false)
        exTotal = plan.clips.size
        exDone = 0
        picked = emptySet()
        val uri = runCatching { Uri.parse(tree) }.getOrNull()
        if (uri == null) {
            exTotal = 0
            msg = "那个文件夹用不了，再选一次"
            return
        }
        app.work.launch {
            var files = 0
            var parts = 0
            var bad = ""
            var why = ""
            for (clip in plan.clips) {
                if (exStop.get()) break
                if (files > 0) delay(180)
                var detail = ""
                val n = withContext(Dispatchers.IO) {
                    Tree.write(app.applicationContext, uri, clip, s.gapMs) { detail = it.take(60) }
                }
                if (n <= 0) {
                    bad = clip.name
                    why = when (n) {
                        -1 -> "建不了「${clip.folder}」这个文件夹"
                        -2 -> "建不了文件"
                        -3 -> "打不开输出"
                        -5 -> "里面没读得出音频"
                        else -> "写的时候出错"
                    }
                    if (detail.isNotBlank()) why = "$why（$detail）"
                    break
                }
                files++
                parts += n
                exDone = files
            }
            val stopped = exStop.get()
            msg = when {
                bad.isNotEmpty() -> "「$bad」没写进去：$why"
                stopped -> "停了，写出去 $files 个文件"
                else -> "导出 $files 个文件 · $parts 句，在「${s.exportDir.ifBlank { "所选文件夹" }}」"
            }
            exTotal = 0
            exDone = 0
        }
    }

    LaunchedEffect(exAsk, exScope, exEach, picked, rows) {
        if (!exAsk) {
            exPlan = null
            return@LaunchedEffect
        }
        val keys = pickedKeys(rows, picked)
        val scope = exScope
        val each = exEach && !pickedWhole
        exPlan = withContext(Dispatchers.IO) {
            runCatching { exportPlan(app, kind == StoreKind.TRIAL, keys, scope, each) }.getOrNull()
        }
    }

    LaunchedEffect(s.exportTree, exGo) {
        if (exGo && s.exportTree.isNotEmpty()) {
            exGo = false
            beginExport()
        }
    }

    fun wipe(ids: Set<String>) {
        if (ids.isEmpty()) return
        /* 行对应一个条目键；书、章两层的行包含其下全部条目键。 */
        val keys = rows.filter { it.id in ids }.flatMap { if (it.keys.isEmpty()) listOf(it.id) else it.keys }
        val hit = keys.toSet()
        val jobs = rows.filter { it.id in ids }
        /* 正在播放的条目属于待删集合时停止播放。 */
        val playingId = playing
        val playingHit = playingId != null && (
            hit.contains(playingId) ||
                hit.contains(playingId.substringBeforeLast('#')) ||
                hit.any { playingId.startsWith("$it#") }
            )
        if (playingHit) Audition.stop()
        picked = picked - ids
        /* 先从列表上拿掉再去删盘。等盘删完才刷新的话，一千条就是盯着同一屏等几十秒。 */
        rows = rows.filterNot { it.id in ids }

        if (kind == StoreKind.AUDIO || kind == StoreKind.TRIAL) {
            /* 合成出来的音频一次删完：账本只落一次，离开这一页也接着删。 */
            doing = 0 to hit.size
            app.work.launch {
                /* 进度直接写 state：snapshot 允许跨线程写，这几个数只用来画一行字。 */
                val tick: (Int) -> Unit = { at -> doing = at to hit.size }
                val gone = runCatching { app.synth.dropAll(hit, tick) }.getOrDefault(0)
                withContext(Dispatchers.Main) {
                    doing = 0 to 0
                    msg = if (gone >= hit.size) "已删 ${hit.size} 段"
                    else "删了 $gone 段，${hit.size - gone} 段没删掉"
                    gen++
                    onChanged()
                }
            }
            return
        }

        scope.launch {
            /* 一件一件来，每件单独兜，失败不影响其余。 */
            var bad = 0
            var why = ""
            withContext(Dispatchers.IO) {
                jobs.forEach { p ->
                    val ok = runCatching {
                        when (kind) {
                            StoreKind.BOOK -> app.shelf.remove(p.id)
                            StoreKind.VOICE -> app.box.remove(p.id)
                            StoreKind.COVER -> {
                                app.shelf.find(p.id)?.cover?.let { path ->
                                    if (path.isNotBlank()) runCatching { File(path).delete() }
                                }
                                app.shelf.setCover(p.id, "")
                            }
                            StoreKind.BG -> {
                                Bg.drop(app, p.id)
                                app.field.edit { it.withBg(p.id, "auto") }
                            }
                            /* AUDIO / TRIAL 走上面那条批量路，到不了这儿。 */
                            else -> Unit
                        }
                    }
                    if (ok.isFailure) {
                        bad++
                        if (why.isEmpty()) why = ok.exceptionOrNull()?.message.orEmpty()
                    }
                }
            }
            gen++
            msg = when {
                bad == 0 -> "已删 ${jobs.size} 件"
                bad == jobs.size -> "一件都没删掉" + why.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()
                else -> "删了 ${jobs.size - bad} 件，$bad 件没删掉" +
                    why.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()
            }
            onChanged()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, end = Sz.gutter, top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBtn(Icons.Default.ArrowBack, "返回", onClick = { up() })
                Spacer(Modifier.width(4.dp))
                Text(
                    head, fontSize = 22.sp, color = skin.ink,
                    fontWeight = FontWeight.SemiBold, fontFamily = skin.titleFont,
                    modifier = Modifier.weight(1f)
                )
            }

            if (loaded && rows.isEmpty()) {
                Empty(
                    Icons.Default.Delete,
                    "这里空着",
                    "还没有东西。"
                )
            } else {
                // 一横排：全选 / 反选，右边是删除。放顶上，不随列表滚走。
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Sz.gutter, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (allOn) "全不选" else "全选",
                        fontSize = 13.sp, color = skin.flame,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .tap {
                                picked = if (allOn) emptySet() else rows.map { it.id }.toSet()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    if (exTotal > 0) {
                        Text(
                            "正在导出 $exDone / $exTotal",
                            fontSize = 13.sp, color = skin.inkDim,
                        )
                        Spacer(Modifier.width(8.dp))
                        Btn("停", { exStop.set(true) }, BtnKind.GHOST)
                    } else if (doing.second > 0) {
                        Text(
                            "正在删 ${doing.first} / ${doing.second}",
                            fontSize = 13.sp, color = skin.inkDim,
                        )
                    } else if (picked.isNotEmpty()) {
                        if (kind == StoreKind.AUDIO || kind == StoreKind.TRIAL) {
                            Btn(
                                "导出",
                                { exAsk = true; exScope = 0 },
                                BtnKind.GHOST
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Btn(
                            "删掉 ${picked.size} 件",
                            { sure = picked.toSet() },
                            BtnKind.DANGER
                        )
                    }
                }

                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize().padding(bottom = LocalListRoom.current),
                    contentPadding = PaddingValues(start = Sz.gutter, end = Sz.gutter, bottom = 30.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(rows, key = { it.id }) { p ->
                        PieceRow(
                            p = p,
                            on = picked.contains(p.id),
                            playing = playing == p.id,
                            onPick = {
                                /* 按句切好的条目自己的键唯一，整块条目共用块键。 */
                                val blk = p.keys.firstOrNull()
                                val shared = blk != null &&
                                    (kind == StoreKind.AUDIO || kind == StoreKind.TRIAL) &&
                                    rows.count { it.keys.contains(blk) } > 1
                                if (shared && blk != null) {
                                    val ids = rows.filter { it.keys.contains(blk) }.map { it.id }.toSet()
                                    picked = if (picked.containsAll(ids)) picked - ids else picked + ids
                                } else {
                                    picked = if (picked.contains(p.id)) picked - p.id else picked + p.id
                                }
                            },
                            onOpen = if (!p.into) null else ({
                                val id = p.id
                                if (id.startsWith("b:")) {
                                    val key = id.substring(2)
                                    openBook = key
                                    openCh = if (flat(key)) FLAT else -1
                                } else if (id.startsWith("c:")) {
                                    val rest = id.substring(2)
                                    openCh = rest.substringAfterLast('#').toIntOrNull() ?: -1
                                }
                                picked = emptySet()
                            }),
                            onPlay = {
                                if (doing.second > 0) {
                                    /* 删除进行中时不允许播放。 */
                                    msg = "正在删，等它删完再放"
                                } else if (playing == p.id) {
                                    Audition.stop()
                                } else {
                                    p.play?.let { path ->
                                        val ok = Audition.play(
                                            p.id, path, frac = p.at, until = p.until,
                                        )
                                        if (!ok) msg = "这段解不开"
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        if (exAsk) {
            val plan = exPlan
            Paper(title = "导出为 M4A", onClose = { exAsk = false }, maxFraction = 0.74f) {
              if (plan == null) {
                Text("正在数…", fontSize = 13.sp, color = skin.inkDim)
              } else {
                Text(
                    "${plan.sents} 句 · ${plan.chapters} 章 · 约 ${size(plan.bytes)}",
                    fontSize = 13.sp, color = skin.inkDim,
                )
                Spacer(Modifier.height(12.dp))
                Text("范围", fontSize = 11.sp, color = skin.inkFaint)
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PickChip("选中的 ${plan.picked} 句", exScope == 0, { exScope = 0 })
                    PickChip("所在的 ${plan.chapCount} 章", exScope == 1, { exScope = 1 })
                    PickChip("整本 ${plan.bookCount} 本", exScope == 2, { exScope = 2 })
                }
                if (exScope == 0 && !pickedWhole) {
                    Spacer(Modifier.height(12.dp))
                    Text("粒度", fontSize = 11.sp, color = skin.inkFaint)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickChip("同章合成一个", !exEach, { exEach = false })
                        PickChip("每句一个", exEach, { exEach = true })
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth().tap { dirPick.launch(null) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("存到", fontSize = 11.sp, color = skin.inkFaint)
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        s.exportDir.ifBlank { "选一个文件夹" },
                        fontSize = 13.sp, color = if (s.exportDir.isBlank()) skin.flame else skin.inkDim,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Btn(
                    "导出 ${plan.clips.size} 个文件",
                    { beginExport() },
                    BtnKind.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = plan.clips.isNotEmpty(),
                )
              }
            }
        }

        sure?.let { ids ->
            ConfirmSheet(
                title = "删掉这 ${ids.size} 件？",
                body = "删除后无法恢复。${kind.title}中的这些条目会一并移除。",
                ok = "删掉 ${ids.size} 件",
                kind = BtnKind.DANGER,
                onOk = { sure = null; wipe(ids) },
                onClose = { sure = null },
            )
        }

        msg?.let { Toast(it) { msg = null } }
    }
}

@Composable
private fun PieceRow(
    p: Piece,
    on: Boolean,
    playing: Boolean,
    onPick: () -> Unit,
    onOpen: (() -> Unit)?,
    onPlay: () -> Unit,
) {
    val skin = LocalSkin.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(skin.rCard))
            .background(skin.surface)
            .border(1.dp, if (on) skin.flame.copy(alpha = 0.5f) else skin.hairSoft, RoundedCornerShape(skin.rCard))
            .tap { onPick() }
            .padding(start = 12.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 方框，勾上是实心。圆点太像单选框，这里要多选。
        Box(
            Modifier.size(19.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (on) skin.flame else Color.Transparent)
                .border(1.4.dp, if (on) Color.Transparent else skin.hair, RoundedCornerShape(5.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (on) {
                Canvas(Modifier.size(12.dp)) {
                    drawLine(
                        Color.White, Offset(size.width * 0.1f, size.height * 0.55f),
                        Offset(size.width * 0.42f, size.height * 0.85f),
                        1.9.dp.toPx(), cap = StrokeCap.Round
                    )
                    drawLine(
                        Color.White, Offset(size.width * 0.42f, size.height * 0.85f),
                        Offset(size.width * 0.92f, size.height * 0.16f),
                        1.9.dp.toPx(), cap = StrokeCap.Round
                    )
                }
            }
        }

        Spacer(Modifier.width(11.dp))

        Column(
            Modifier.weight(1f).tap { if (onOpen != null) onOpen() else onPick() }
        ) {
            Text(p.title, fontSize = 13.sp, color = skin.ink, lineHeight = 19.sp)
            Spacer(Modifier.height(3.dp))
            Text(p.sub, fontSize = 11.sp, color = skin.inkFaint, maxLines = 1)
        }

        if (onOpen != null) {
            Text(
                "›", fontSize = 17.sp, color = skin.inkFaint,
                modifier = Modifier.padding(horizontal = 8.dp).tap { onOpen.invoke() }
            )
        }

        if (p.play != null) {
            Box(
                Modifier.size(36.dp)
                    .clip(CircleShape)
                    .background(if (playing) skin.flame.copy(alpha = 0.16f) else Color.Transparent)
                    .tap { onPlay() },
                contentAlignment = Alignment.Center
            ) {
                if (playing) {
                    Box(Modifier.size(11.dp).clip(RoundedCornerShape(2.dp)).background(skin.flame))
                } else {
                    Icon(
                        Icons.Default.PlayArrow, null,
                        tint = skin.inkDim, modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

// ── 取数 ─────────────────────────────────────────────────────

/** 书那一层里，这几档不按章节分层，点进去直接列段落。 */
private const val FLAT = -2

/** 账本里认不出属于哪本书哪一章的那一档：先前的段落。外部应用用 [Mark.OUTSIDE]。 */
private const val OLD = "\u0001old"

/** 这一段落在哪一档：书 id、外部应用、还是先前的段落。 */
private fun shelfKeyOf(e: LedgerEntry): String = when {
    e.book == Mark.OUTSIDE -> Mark.OUTSIDE
    /* 按块记的条目没有句子标记，认不出属于哪一句，归先前的段落。 */
    !e.sent -> OLD
    e.book.isBlank() || e.chapter < 0 -> OLD
    else -> e.book
}

/** 这一档要不要再分章。 */
private fun flat(key: String): Boolean = key == Mark.OUTSIDE || key == OLD

private fun load(kind: StoreKind, app: App, book: String?, chap: Int): Level = when (kind) {
    StoreKind.AUDIO, StoreKind.TRIAL -> audio(kind == StoreKind.TRIAL, app, book, chap)

    StoreKind.COVER -> {
        val rows = app.shelf.all().filter { it.cover.isNotBlank() }.map { b ->
            val f = File(b.cover)
            Piece(
                id = b.id,
                title = b.title,
                sub = listOf(stamp(f.lastModified()), size(f.length()))
                    .filter { it.isNotBlank() }.joinToString(" · "),
                bytes = if (f.exists()) f.length() else 0L,
            )
        }
        Level(rows, "${rows.size} 张 · ${size(rows.sumOf { it.bytes })}")
    }

    StoreKind.BOOK -> {
        val rows = app.shelf.all().map { b ->
            val total = b.bytes + com.pagefold.reader.book.Lines.sizeOf(app, b.id)
            Piece(
                id = b.id,
                title = b.title,
                sub = "${b.chapters} 章 · ${size(total)}",
                bytes = total,
            )
        }
        Level(rows, "${rows.size} 本 · ${size(rows.sumOf { it.bytes })}")
    }

    StoreKind.VOICE -> {
        // 自己配的音色全在一个 voices.json 里。按各自那截 JSON 的长短把文件摊开，
        // 加起来正好是文件大小。
        val list = app.box.custom()
        val f = File(app.filesDir, "voices.json")
        val total = if (f.exists()) f.length() else 0L
        val gson = com.google.gson.Gson()
        val lens = list.map { gson.toJson(it).toByteArray().size.toLong() }
        val sum = lens.sum().coerceAtLeast(1L)
        val rows = list.mapIndexed { i, v ->
            Piece(
                id = v.id,
                title = v.name,
                sub = listOf(
                    v.desc.ifBlank { v.param },
                    v.engine,
                    size(total * lens[i] / sum),
                ).filter { it.isNotBlank() }.joinToString(" · "),
                bytes = total * lens[i] / sum,
            )
        }
        Level(rows, "${rows.size} 副 · ${size(total)}")
    }

    StoreKind.BG -> {
        val rows = Pages.ALL.mapNotNull { (key, label) ->
            val f = Bg.file(app, key)
            if (!f.exists()) return@mapNotNull null
            Piece(
                id = key,
                title = label,
                sub = "${stamp(f.lastModified())} · ${size(f.length())}",
                bytes = f.length(),
            )
        }
        Level(rows, "${rows.size} 张 · ${size(rows.sumOf { it.bytes })}")
    }
}

/**
 * 「合成的段落」三层：书 → 章 → 段。
 *
 * 书和章按书里的先后排；最外面那一层按最近念过的那一段往前挪。
 * [book] 空 = 书那一层；[chap] = −1 章那一层，[FLAT] 整本一段一段列到底。
 */
private fun audio(trial: Boolean, app: App, book: String?, chap: Int): Level {
    val all = exportEntries(app, trial)

    /* 试听没有书、没有章：一屏到底，新的在上。 */
    if (trial) {
        return Level(all.sortedByDescending { it.at }.flatMap { segRows(it, app) }, kindTitle(true))
    }

    fun nameOf(key: String, first: LedgerEntry): String = bookLabel(app, key, first)

    fun sizeOf(e: LedgerEntry) = app.synth.sizeOf(e.key, e.ext)

    if (book == null) {
        val groups = LinkedHashMap<String, MutableList<LedgerEntry>>()
        all.forEach { groups.getOrPut(shelfKeyOf(it)) { ArrayList() } += it }
        val rows = groups.map { (key, list) ->
            Piece(
                id = "b:$key",
                title = nameOf(key, list.first()),
                sub = "${list.sumOf { segCountOf(it) }} 段 · ${size(list.sumOf { sizeOf(it) })}",
                bytes = list.sumOf { sizeOf(it) },
                keys = list.map { it.key },
                into = true,
            )
        }.sortedWith(
            /* 外部应用垫在书后面，先前的段落再垫一层；书按最近念过的那一段往前。 */
            compareBy<Piece> { rankOf(it.id) }
                .thenByDescending { p -> groups[p.id.substring(2)]?.maxOfOrNull { it.at } ?: 0L }
        )
        return Level(rows, kindTitle(trial))
    }

    val mine = all.filter { shelfKeyOf(it) == book }
    if (mine.isEmpty()) return Level(emptyList(), nameOf(book, LedgerEntry("", "", "", 0L, "")))
    val title = nameOf(book, mine.first())

    if (chap == FLAT || flat(book)) {
        /* 不分章的这两档按念的先后倒着排。 */
        return Level(mine.sortedByDescending { it.at }.flatMap { segRows(it, app) }, title)
    }

    /* 章名以书里的目录为准。账上那份是开录那一刻记的，可能记早了、记错了。 */
    val chs = runCatching { com.pagefold.reader.book.Chapters.cached(app, book) }.getOrNull()
    fun chName(no: Int, fallback: String): String = chapterName(chs, no, fallback)

    if (chap < 0) {
        val groups = LinkedHashMap<Int, MutableList<LedgerEntry>>()
        mine.forEach { groups.getOrPut(it.chapter) { ArrayList() } += it }
        val rows = groups.map { (no, list) ->
            Piece(
                id = "c:$book#$no",
                title = chName(no, list.first().chapterTitle),
                sub = "${list.sumOf { segCountOf(it) }} 段 · ${size(list.sumOf { sizeOf(it) })}",
                bytes = list.sumOf { sizeOf(it) },
                keys = list.map { it.key },
                into = true,
            )
        }.sortedBy { p -> p.id.substringAfterLast('#').toIntOrNull() ?: Int.MAX_VALUE }
        return Level(rows, title)
    }

    /* 章内按书里的先后。没有位置的垫到最后。 */
    val here = mine.filter { it.chapter == chap }
        .sortedBy { if (it.offset >= 0) it.offset else Int.MAX_VALUE }
    val head = chName(chap, here.firstOrNull()?.chapterTitle.orEmpty())
    return Level(here.flatMap { segRows(it, app) }, head)
}

/** 这一屏最上面那一行字。 */
private fun kindTitle(trial: Boolean): String = if (trial) "试听留下的" else "合成的段落"


// ── 导出 M4A ─────────────────────────────────────────────────

/** 一次导出要写出去的那些文件，以及纸上那行计数。 */
private class ExportPlan(
    val clips: List<OutClip>,
    /** 选里占的句数。 */
    val picked: Int,
    /** 选里落在几章。 */
    val chapCount: Int,
    /** 选里落在几本。 */
    val bookCount: Int,
    /** 按范围展开后要导的句数。 */
    val sents: Int,
    /** 要导的章数。 */
    val chapters: Int,
    val bytes: Long,
)

/** 账本里能导的那些条目。 */
private fun exportEntries(app: App, trial: Boolean): List<LedgerEntry> =
    app.synth.ledger().filter { it.trial == trial }

/** 选中的行对应的条目键。行 id 只是列表上的编号，条目的键在 [Piece.keys] 里。 */
private fun pickedKeys(rows: List<Piece>, picked: Set<String>): Set<String> =
    rows.filter { it.id in picked }.flatMap { p ->
        p.keys.ifEmpty { listOf(p.id) }
    }.toSet()

/** 书那一层的名。改名按最新的名字走；书不在架上才用账本上那份快照。 */
private fun bookLabel(app: App, key: String, first: LedgerEntry): String = when (key) {
    Mark.OUTSIDE -> "外部应用"
    OLD -> "先前的段落"
    else -> app.shelf.find(key)?.title?.takeIf { it.isNotBlank() }
        ?: first.title.ifBlank { "这本书不在了" }
}

/** 章名以书里的目录为准，没有就看账上那一份。 */
private fun chapterName(chs: List<com.pagefold.reader.book.Chapter>?, no: Int, fallback: String): String {
    val t = if (chs != null && no >= 0) chs.getOrNull(no)?.title?.trim().orEmpty() else ""
    if (t.isNotEmpty()) return t
    return fallback.ifBlank { if (no >= 0) "第 ${no + 1} 章" else "没标章" }
}

/** 文件名里不能有的字符换成空格。 */
private fun safeName(s: String): String {
    val b = StringBuilder(s.length)
    for (c in s) b.append(if (c in "/\\:*?\"<>|" || c.code < 0x20) ' ' else c)
    return b.toString().split(' ').filter { it.isNotEmpty() }.joinToString(" ").take(40).trim()
}

/**
 * 把选中的键摊成要写的 M4A。
 *
 * @param scope 0 = 只导选中的句子，1 = 所在的章整章，2 = 整本
 * @param each  scope 0 时一句一个文件；false 是同章合成一个
 */
private fun exportPlan(app: App, trial: Boolean, keys: Set<String>, scope: Int, each: Boolean): ExportPlan {
    val all = exportEntries(app, trial)
    val byKey = HashMap<String, LedgerEntry>(all.size * 2)
    all.forEach { byKey[it.key] = it }
    val sel = keys.mapNotNull { byKey[it] }
    if (sel.isEmpty()) return ExportPlan(emptyList(), 0, 0, 0, 0, 0, 0L)

    fun gk(e: LedgerEntry) = if (trial) "trial" else shelfKeyOf(e)

    /* 每章的全表与章内名次；名次按章内先后数。 */
    val full = HashMap<Pair<String, Int>, List<LedgerEntry>>()
    all.groupBy { gk(it) to it.chapter }.forEach { (k, v) ->
        full[k] = v.sortedWith(
            compareBy<LedgerEntry> { if (it.offset >= 0) it.offset else Int.MAX_VALUE }.thenBy { it.at }
        )
    }

    val selKeys = sel.mapTo(HashSet()) { it.key }
    val books = LinkedHashSet<String>()
    sel.forEach { books.add(gk(it)) }
    val chapSel = sel.mapTo(HashSet()) { gk(it) to it.chapter }

    val clips = ArrayList<OutClip>()
    var sents = 0
    var chars = 0L
    var chOut = 0

    for (bk in books) {
        val anyE = sel.first { gk(it) == bk }
        val bName = if (trial) "试听" else bookLabel(app, bk, anyE)
        val chs = if (trial) null else runCatching { com.pagefold.reader.book.Chapters.cached(app, bk) }.getOrNull()
        val nos: List<Int> =
            if (scope == 2) full.keys.filter { it.first == bk }.map { it.second }.sorted()
            else chapSel.filter { it.first == bk }.map { it.second }.sorted()
        for (no in nos) {
            val list = full[bk to no] ?: continue
            val ord = HashMap<String, Int>(list.size * 2)
            list.forEachIndexed { i, e -> ord[e.key] = i + 1 }
            val want = if (scope == 0) list.filter { it.key in selKeys } else list
            if (want.isEmpty()) continue
            val chTitle = chapterName(chs, no, list.first().chapterTitle)
            val safeCh = safeName(chTitle)
            val prefix = if (no >= 0) String.format(java.util.Locale.US, "%03d ", no + 1) else ""
            /* 这一段里有几句会写进去；没合成出来的句子跳过。 */
            fun filesOf(es: List<LedgerEntry>): List<File> =
                es.mapNotNull { app.synth.fileOf(it.key, it.ext) }
            if (scope == 0 && each) {
                for (e in want) {
                    val fs = filesOf(listOf(e))
                    if (fs.isEmpty()) continue
                    val o = ord[e.key] ?: 0
                    val nm = (prefix + safeCh + " 第${o}句.m4a").trim()
                    clips += OutClip(bName, nm, fs)
                    sents++
                    chars += e.text.length
                }
                chOut++
            } else {
                val whole = scope != 0
                val fs = filesOf(want)
                if (fs.isEmpty()) continue
                val from = want.minOf { ord[it.key] ?: 0 }
                val to = want.maxOf { ord[it.key] ?: 0 }
                val tail = if (whole) "" else if (from == to) " 第${from}句" else " 第${from}-${to}句"
                val nm = (prefix + safeCh + tail + ".m4a").trim()
                clips += OutClip(bName, nm, fs)
                sents += want.size
                chars += want.sumOf { it.text.length.toLong() }
                chOut++
            }
        }
    }

    /* 64kbps 每分钟约 0.48 MB；一句话按一秒念四个字估。 */
    val bytes = (chars / 4.0).toLong() * 8000L
    return ExportPlan(clips, sel.size, chapSel.size, books.size, sents, chOut, bytes)
}

/**
 * 列出音频条目：按句分段的条目各占一行，整块条目按 seams 切分为多行。
 * 删除按条目键执行，各分段互不影响。
 */
private fun segRows(e: LedgerEntry, app: App): List<Piece> {
    val file = app.synth.fileOf(e.key, e.ext)
    val t = e.text
    val total = file?.length() ?: 0L
    val play = file?.absolutePath
    val key = listOf(e.key)
    val sub = listOfNotNull(
        e.voice.takeIf { it.isNotBlank() },
        stamp(e.at),
        size(total),
    ).joinToString(" · ")
    return listOf(
        Piece(
            id = if ('#' in e.key) e.key else "${e.key}#0",
            title = t.ifEmpty { "（没留下字）" },
            sub = sub,
            bytes = total,
            play = play,
            keys = key,
        )
    )
}

/** 书那一层的排序：书 0，外部应用 1，先前的段落 2。 */
private fun rankOf(id: String): Int = when (id) {
    "b:$OLD" -> 2
    "b:${Mark.OUTSIDE}" -> 1
    else -> 0
}

private fun stamp(at: Long): String =
    SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(at))

private fun size(b: Long): String = when {
    b >= 1024L * 1024 * 1024 -> "%.1f GB".format(b / 1024.0 / 1024 / 1024)
    b >= 1024L * 1024 -> "%.1f MB".format(b / 1024.0 / 1024)
    b >= 1024L -> "%.0f KB".format(b / 1024.0)
    else -> "$b B"
}
