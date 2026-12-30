package com.pagefold.reader.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagefold.reader.App
import com.pagefold.reader.book.Cue
import com.pagefold.reader.field.Settings
import com.pagefold.reader.kit.Paper
import com.pagefold.reader.kit.PickChip
import com.pagefold.reader.voice.AutoCast
import com.pagefold.reader.kit.Btn
import com.pagefold.reader.kit.BtnKind
import com.pagefold.reader.kit.IconBtn
import com.pagefold.reader.kit.LocalSkin
import com.pagefold.reader.kit.Masthead
import com.pagefold.reader.kit.Ornament
import com.pagefold.reader.kit.SealMark
import com.pagefold.reader.kit.Ruler
import com.pagefold.reader.kit.Sz
import com.pagefold.reader.kit.tapHold
import com.pagefold.reader.voice.Fold
import com.pagefold.reader.kit.tap
import com.pagefold.reader.voice.Audition
import com.pagefold.reader.voice.CloneApi
import com.pagefold.reader.voice.CloneStore
import com.pagefold.reader.voice.Catalog
import com.pagefold.reader.voice.Voice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.pagefold.reader.kit.LocalListRoom

/** 情绪档。写了就按写的来，没写就按选的那档。 */
val STYLES = listOf("平静", "温和", "严肃", "激昂", "悲伤", "欢快")

/** 音色页。顶上那张卡是现在用的这一副，左右滑，滑到哪一副就是哪一副，不用再点一下「用」。 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun VoiceScreen(
    s: Settings,
    app: App,
    list: androidx.compose.foundation.lazy.LazyListState,
) {
    val skin = LocalSkin.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var custom by remember { mutableStateOf(app.box.custom()) }
    var msg by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    /* 克隆对话框的开关。新建是填一句描述造一副音色，克隆是拿一段录音复刻。 */
    var cloning by remember { mutableStateOf(false) }

    var refresh by remember { mutableIntStateOf(0) }
    /** 改过名字之后要重画，光 refresh 不动别名表。 */
    var aliasTick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf<String?>(null) }
    /** 正在合成哪一副。合成要几秒，这几秒里按钮不能装成「正在播」。 */
    var hearing by remember { mutableStateOf<String?>(null) }
    var expAsk by remember { mutableStateOf(false) }
    // 正在编辑哪一副（null = 面板关着）
    var editing by remember { mutableStateOf<Voice?>(null) }
    var expAll by remember { mutableStateOf(false) }
    /** 正在调哪一副（null = 那张纸关着）。 */
    var tuning by remember { mutableStateOf<Voice?>(null) }
    /** 用户自己分的那些组。 */
    var folds by remember { mutableStateOf(app.folds.all()) }
    /** 在勾选（分组模式）。 */
    var grouping by remember { mutableStateOf(false) }
    /** 勾上的那几副。 */
    var picking by remember { mutableStateOf<Set<String>>(emptySet()) }
    /** 写组名那张纸开着没有。 */
    var askFold by remember { mutableStateOf(false) }
    var foldName by remember { mutableStateOf("") }
    /** 打开看的是哪个组。 */
    var openFold by remember { mutableStateOf<Set<String>>(emptySet()) }
    /** 正在改名的那一组。null = 那张纸关着。 */
    var renaming by remember { mutableStateOf<String?>(null) }
    /** 等着确认的那一副自造音色。 */
    var dropAsk by remember { mutableStateOf<Voice?>(null) }
    /** 批量删除那张确认纸开着没有。 */
    var bulkAsk by remember { mutableStateOf(false) }
    /** 试听要念的那一句。打字时不写盘，点试听才落一次；别处改了这句，这里跟着换。 */
    var probe by remember(s.probeLine) { mutableStateOf(s.probeLine) }

    DisposableEffect(Unit) {
        onDispose { /* 试听不随页面销毁，见 Audition */ }
    }

    val groups = remember(s.enginesJson, custom, refresh, com.pagefold.reader.voice.SysCache.rev) {
        Catalog.groups(s.engines, custom)
    }
    val pool = remember(groups) { groups.flatMap { it.second } }
    /* 归了组的音色 id。列表每画一帧都要问一次，在这儿算一遍。 */
    val foldedIds = remember(folds) { folds.flatMap { it.ids }.toSet() }


    /* 「在用哪一副」只有一个答案：先认存下来的名字，认不出就按开着的声源给一副。 */
    val currentName = remember(pool, s.defaultVoice, s.enginesJson) {
        AutoCast.resolve(pool, s.engines, s.defaultVoice, dialog = false)
    }
    val currentId = remember(pool, currentName) {
        pool.firstOrNull { it.name == currentName || it.param == currentName }?.id ?: ""
    }

    /* 当前这一副能调什么，以及它现在调成什么样。 */
    val curVoice = pool.firstOrNull { it.id == currentId }
    val curProto = curVoice?.let { protoOf(it, s.engines) }.orEmpty()
    val curModel = curVoice?.let { modelOf(it, s.engines) }.orEmpty()
    val curKnobs = if (curVoice == null) emptyList()
                   else com.pagefold.reader.field.Caps.of(curProto, curModel, curVoice.kind)

    // 没调过这一副就照全局显示。
    val savedTune = remember(currentId, refresh) {
        if (currentId.isNotEmpty() && app.vtune.has(currentId)) app.vtune.of(currentId)
        else com.pagefold.reader.field.Vt()
    }
    var draft by remember(currentId, refresh) { mutableStateOf(savedTune) }
    val tuneDirty = draft != savedTune

    fun use(v: Voice) {
        // 已经就是它：不重复写盘。判断用名字与 param 两样，defaultVoice 存的是名字。
        val was = app.field.now.defaultVoice
        // 存下来的名字可能是空的，而界面已经靠兜底亮着一副；这时也要照样写进去。
        if (v.name == was || v.param == was) return
        app.field.edit { it.copy(defaultVoice = v.name, narratorVoice = v.name) }
    }

    /* 换名字之后，那句「在用 xxx」也要跟着变。 */
    val nowShow = remember(currentName, refresh, aliasTick) {
        com.pagefold.reader.voice.Catalog.shown(currentName, custom)
    }

    fun say(v: Voice) {
        if (Audition.isOn(v.id)) {
            Audition.stop()
            return
        }
        if (hearing != null) return
        scope.launch {
            hearing = v.id
            /* 试听念手上这份，不读上次存下的。 */
            val live = if (v.id == currentId) draft else null
            val line = probe.ifBlank { "这一段，念给你听。" }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val mood = live?.mood?.ifBlank { s.style } ?: s.style
                    val read = Cue.of(line, null, null, mood, !s.cue)
                    app.synth.make(s, v, line, read, one = live)
                }
            }
            hearing = null
            val clip = res.getOrNull()
            if (clip == null) {
                // 把底层原因摆出来，见 [Why.say]。
                msg = com.pagefold.reader.voice.Why.say(res.exceptionOrNull(), v.name)
                return@launch
            }
            // 播没播上、播完没有，由 Audition 说了算；这里只报错。
            val mute = live ?: runCatching { app.vtune.of(v.id) }.getOrNull()
            if (Audition.play(
                    v.id, clip.file.absolutePath,
                    mute?.speed ?: 100, mute?.pitch ?: 100,
                )
            ) app.synth.notePlayed(clip, line, v.name, trial = true)
            else msg = "声音存下来了，播放器解不开这一段"
        }
    }

    // 卡片翻页器放在页面这一层：放进列表项会随懒加载销毁，翻不动。
    val pager = rememberPagerState(
        initialPage = pool.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
    ) { pool.size }

    /* 选一副：先把选择写进去，再去翻上面那张卡。 */
    fun pick(v: Voice) {
        use(v)
        val i = pool.indexOfFirst { it.id == v.id }
        if (i < 0) return
        scope.launch {
            // 瞬时跳，不走动画：二十几页的动画要一页页推，一帧一帧都在跟手上的点抢。
            runCatching { pager.scrollToPage(i) }
        }
    }

    /** 点「调」= 只打开这一副的调法。 */
    fun focus(v: Voice) {
        tuning = v
    }

    /* ── 上面那张卡和下面那一行，怎么才对得上 ──只留一个真相：defaultVoice。 */
    LaunchedEffect(pager, pool) {
        /* 两个状态一起盯，不能只盯 settledPage 再用 isScrollInProgress 去过滤。 */
        snapshotFlow { pager.settledPage to pager.isScrollInProgress }.collect { (idx, moving) ->
            if (moving) return@collect
            val v = pool.getOrNull(idx) ?: return@collect
            use(v)
        }
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) { busy = null; return@rememberLauncherForActivityResult }
        busy = "正在读…"
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    // 先量大小。有人会顺手挑一个上百兆的 TXT，读进内存就是一次假死。
                    val size = ctx.contentResolver.openInputStream(uri)?.use { it.available().toLong() } ?: 0L
                    if (size > 8L * 1024 * 1024) return@runCatching 0 to "文件太大"

                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching 0 to "打不开这个文件"
                    app.box.import(decode(bytes))
                }.getOrElse { 0 to (it.message ?: "读不出来") }
            }
            custom = app.box.custom()
            refresh++
            busy = null
            msg = r.second
        }
    }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) { busy = null; return@rememberLauncherForActivityResult }
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val body = if (expAll) app.box.exportAll() else app.box.export()
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(body.toByteArray()) }
                    true
                }.getOrDefault(false)
            }
            busy = null
            msg = if (ok) "已导出" else "写入失败"
        }
    }

    /* 造、克隆、导入、导出只在能造音色的声源开着时摆出来。 */
    val canDesign = s.engines.any { it.on && it.protocol == "mimo" }
    val canClone = s.engines.any { it.on && CloneApi.shape(it.protocol, it.base ?: "") != null }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(bottom = LocalListRoom.current), contentPadding = PaddingValues(bottom = 88.dp)) {

            item {
                // 台头两行（主标题 + 一句话），下面跟现状：几副、在用谁；开了多家时再列一行家名。
                val onEngines = enginesOn(s)
                val oneLine = onEngines.size == 1
                Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                    Masthead(title = "声音宝库", word = "让声音寻找它的主人。") {
                        SealMark("音色", 42.dp)
                    }
                    Ornament(Modifier.padding(horizontal = Sz.gutter))
                    /* 家名只开一家时并入主行；两家以上另起一行，随屏宽折行，主行高度不受它们影响。 */
                    Column(
                        Modifier.fillMaxWidth()
                            .padding(start = Sz.gutter, end = Sz.gutter, bottom = 6.dp)
                    ) {
                        if (pool.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${pool.size} 副音色", fontSize = 11.sp, color = skin.inkDim)
                                if (oneLine) {
                                    Spacer(Modifier.width(7.dp))
                                    Text("·", fontSize = 11.sp, color = skin.hair)
                                    Spacer(Modifier.width(7.dp))
                                    Text(onEngines[0], fontSize = 11.sp, color = skin.inkFaint)
                                }
                                Spacer(Modifier.width(7.dp))
                                Text("·", fontSize = 11.sp, color = skin.hair)
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    "在用 " + nowShow.ifBlank { "未设置" },
                                    fontSize = 11.sp, color = skin.flame,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                        if (onEngines.size > 1 && pool.isNotEmpty()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                onEngines.joinToString(" · "), fontSize = 11.sp, lineHeight = 16.sp,
                                color = skin.inkFaint
                            )
                        }
                    }
                }
            }

            if (pool.isEmpty()) {
                item {
                    Box(Modifier.padding(horizontal = Sz.gutter, vertical = 24.dp)) {

                    }
                }
            } else {
                item { Label("当前在用的这几副") }
                item {
                    Column {
                        HorizontalPager(
                            state = pager,
                            contentPadding = PaddingValues(horizontal = Sz.gutter - 4.dp),
                            pageSpacing = 8.dp,
                            modifier = Modifier.fillMaxWidth().height(132.dp)
                        ) { page ->
                            // 越界保护：pool 在「关一副声源」时会变短，
                            // 而 pager 还要再画一帧旧位置，直接 pool[page] 会炸。
                            val v = pool.getOrNull(page) ?: return@HorizontalPager
                            CardVoice(
                                v = v,
                                on = v.id == currentId,
                                playing = Audition.playingId == v.id,
                                loading = hearing == v.id,
                                engines = s.engines,
                                onSay = { say(v) },
                                onUse = { pick(v) },
                                onTune = { focus(v) },
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }

                /* 试听的那一句。挑完音色就在手边，跟试听页共用同一句。 */
                item { Label("试听一句") }
                item {
                    Column(Modifier.padding(horizontal = Sz.gutter)) {
                        Card {
                            Column(Modifier.padding(top = 12.dp, bottom = 12.dp)) {
                                com.pagefold.reader.kit.Field(
                                    value = probe,
                                    onChange = { probe = it.take(160) },
                                    placeholder = "写一句想听的",
                                    singleLine = false,
                                    maxLines = 5,
                                    minHeight = 76.dp,
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val v = curVoice
                                    val on = v != null && Audition.isOn(v.id)
                                    Btn(
                                        when {
                                            v != null && hearing == v.id -> "合成中"
                                            on -> "停"
                                            else -> "试听"
                                        },
                                        {
                                            if (v != null) {
                                                app.field.edit { it.copy(probeLine = probe) }
                                                say(v)
                                            }
                                        },
                                        BtnKind.GHOST,
                                        enabled = v != null && hearing == null,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        if (v == null) "先挑一副" else "用「" + nowShow + "」念",
                                        fontSize = Sz.micro.sp, color = skin.inkFaint,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                if (curVoice != null) {
                    item { Label("这一副怎么念") }
                    item {
                        Column(Modifier.padding(horizontal = Sz.gutter)) {
                            if (curKnobs.isEmpty()) {
                                Card {
                                    Text(
                                        com.pagefold.reader.field.Caps.why(curProto, curModel, curVoice.kind),
                                        fontSize = 11.sp, color = skin.inkFaint, lineHeight = 17.sp,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            } else {
                                TuneRows(
                                    knobs = curKnobs,
                                    proto = curProto,
                                    model = curModel,
                                    draft = draft,
                                    onChange = { draft = it },
                                )
                            }
                            if (tuneDirty) {
                                Spacer(Modifier.height(10.dp))
                                Btn(
                                    "存下",
                                    {
                                        app.vtune.put(currentId, draft)
                                        refresh++
                                        msg = "存下了"
                                    },
                                    BtnKind.PRIMARY,
                                    Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                    }
                }

            /* ── 分组 ── 摆在音色列表前面：分了哪几堆，一眼看见。 */
            item { Spacer(Modifier.height(16.dp)) }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Sz.gutter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "分组", fontSize = Sz.body.sp, color = skin.ink,
                        fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    IconBtn(
                        Icons.Filled.Settings,
                        if (grouping) "退出勾选" else "编辑分组",
                        { grouping = !grouping; picking = emptySet() },
                        size = 34.dp,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
            if (folds.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = Sz.gutter)) {
                        Text(
                            "还没分过。点右上角那颗按钮，勾几副凑一堆。",
                            fontSize = Sz.micro.sp, color = skin.inkFaint, lineHeight = 17.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
            folds.forEach { f ->
                item(key = "fold-" + f.name) {
                    val inside = pool.filter { it.id in f.ids }
                    val open = f.name in openFold
                    Column(Modifier.fillMaxWidth().padding(horizontal = Sz.gutter)) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                .tap { openFold = if (open) openFold - f.name else openFold + f.name },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(f.name, fontSize = Sz.body.sp, color = skin.ink, maxLines = 1)
                            Spacer(Modifier.weight(1f))
                            Text("${inside.size} 副", fontSize = Sz.micro.sp, color = skin.inkFaint)
                            Spacer(Modifier.width(8.dp))
                            Text(if (open) "˅" else "›", fontSize = Sz.label.sp, color = skin.inkFaint)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(skin.hairSoft))
                        if (open) {
                            inside.forEach { v ->
                                VoiceRow(
                                    v = v,
                                    on = v.id == currentId,
                                    playing = Audition.playingId == v.id,
                                    loading = hearing == v.id,
                                    engines = s.engines,
                                    tick = grouping,
                                    checked = v.id in picking,
                                    onCheck = {
                                        picking = if (v.id in picking) picking - v.id else picking + v.id
                                    },
                                    onUse = { pick(v) },
                                    onSay = { say(v) },
                                    onTune = { focus(v) },
                                    onEdit = { editing = v },
                                )
                                Box(Modifier.fillMaxWidth().height(1.dp).background(skin.hairSoft))
                            }
                            if (inside.isEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text("这一组的音色都不在了。", fontSize = Sz.micro.sp, color = skin.inkFaint)
                                Spacer(Modifier.height(8.dp))
                            }
                            if (inside.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Row {
                                    Btn("改个名字", { renaming = f.name }, BtnKind.GHOST, Modifier.weight(1f))
                                    Spacer(Modifier.width(8.dp))
                                    Btn("解散这个组", {
                                        folds = app.folds.dissolve(f.name)
                                        openFold = openFold - f.name
                                        msg = "「${f.name}」散了，音色都还在"
                                    }, BtnKind.GHOST, Modifier.weight(1f))
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
                        // 全部音色，按音色分节。归了组的不在这里重复摆。
                val folded = foldedIds
                groups.forEach { (name, list) ->
                    val shown = list.filterNot { it.id in folded }
                    if (shown.isEmpty()) return@forEach
                    // 标题右边写这一家能给什么，不写「多少副」，数字对他没有用。
                    item { Label(name) }
                    /* 一行一项进懒加载。一整家几十副塞进一个 item，滚起来是一帧画完几十行。 */
                    items(shown, key = { "v-" + it.id }) { v ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = Sz.gutter)) {
                            VoiceRow(
                                v = v,
                                on = v.id == currentId,
                                playing = Audition.playingId == v.id,
                                loading = hearing == v.id,
                                engines = s.engines,
                                tick = grouping,
                                checked = v.id in picking,
                                onCheck = {
                                    picking = if (v.id in picking) picking - v.id else picking + v.id
                                },
                                onUse = { pick(v) },
                                onSay = { say(v) },
                                onTune = { focus(v) },
                                onEdit = { editing = v },
                                onHold = if (!v.builtin && v.engine == "mimo") ({ dropAsk = v }) else null,
                            )
                            Box(Modifier.fillMaxWidth().height(1.dp).background(skin.hairSoft))
                        }
                    }
                }
            }

            // 自建
            item {
                if (canDesign || canClone) Label("自建", if (canDesign) "只有 MiMo 能造、能导入" else "")
            }
            item {
                if (canDesign || canClone) Box(Modifier.padding(horizontal = Sz.gutter)) {
                    Card {
                        /* 四个动作，分两行：一行放四个在 360dp 的屏上每个只剩 70dp。 */
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (canDesign) {
                                    Btn(
                                        "造一副", { creating = true },
                                        modifier = Modifier.weight(1f),
                                        icon = Icons.Default.Add
                                    )
                                }
                                if (canClone) {
                                    Btn(
                                        "克隆音色",
                                        { cloning = true },
                                        BtnKind.GHOST,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (canDesign) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Btn(
                                        "导入", { importer.launch(arrayOf("*/*")) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Btn("导出", { expAsk = true }, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // 系统级
item { Label("本机自带") }
item {
Box(Modifier.padding(horizontal = Sz.gutter)) {
Card {
Column(Modifier.padding(vertical = 12.dp)) {
Text(
"把 Quolune 作为手机的朗读引擎",
fontSize = 15.sp, color = skin.ink, fontFamily = skin.titleFont
)
Spacer(Modifier.height(10.dp))
Btn(
"打开文字转语音设置",
{
if (!openTtsSettings(ctx)) msg = "这台机器没有这个设置页"
},
modifier = Modifier.fillMaxWidth()
)
}
}
}
}
}


        /* 勾选的操作条：贴在列表下面，纸要压住它，所以排在所有纸前面。 */
        if (grouping) {
            Row(
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(skin.surface)
                    .padding(bottom = LocalListRoom.current)
                    .padding(horizontal = Sz.gutter, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("勾了 ${picking.size} 副", fontSize = 11.sp, color = skin.inkDim)
                Spacer(Modifier.weight(1f))
                Btn(
                    "删掉",
                    { bulkAsk = true },
                    BtnKind.DANGER,
                    enabled = picking.any { id -> pool.any { it.id == id && !it.builtin } },
                )
                Spacer(Modifier.width(8.dp))
                Btn(
                    "放进组",
                    { foldName = ""; askFold = true },
                    BtnKind.PRIMARY,
                    enabled = picking.isNotEmpty(),
                )
            }
        }

if (creating) {
NewVoice(
s = s,
app = app,
onClose = { creating = false },
onDone = { v, bad ->
custom = app.box.add(v)
app.field.edit { it.copy(defaultVoice = v.name, narratorVoice = v.name) }
refresh++
creating = false
msg = if (bad) "已建成。这个引擎不能使用，去定音里填密钥" else "已保存"
// 新造的那副在最上面那张卡里，停在底部看不见它。
scope.launch { runCatching { list.animateScrollToItem(0) } }
}
)
}

if (askFold) {
FoldSheet(
folds = folds.map { it.name },
name = foldName,
count = picking.size,
onName = { foldName = it },
onClose = { askFold = false },
onOk = { pick ->
    /* 名字已经是某个组的，就并进那一组。只有新名字才去重。 */
    val key = pick.trim()
    val v = if (folds.any { it.name == key }) key
    else com.pagefold.reader.book.freeLabel(key, folds.map { it.name })
    folds = app.folds.put(v, picking)
    askFold = false
    grouping = false
    picking = emptySet()
    msg = "放进了「$v」"
},
)
}

/* 改一个组的名。只换显示，一副音色都不动。 */
renaming?.let { old ->
    var nn by remember(old) { mutableStateOf(old) }
    Paper(title = "改个名字", onClose = { renaming = null }, maxFraction = 0.5f) {
        Field(nn, "组名", 0) { nn = it.take(10) }
        Spacer(Modifier.height(12.dp))
        Btn(
            "改成「${com.pagefold.reader.book.freeLabel(nn.trim(), folds.filter { it.name != old }.map { it.name })}」",
            {
                val used = folds.filter { it.name != old }.map { it.name }
                val v = com.pagefold.reader.book.freeLabel(nn.trim().take(10), used)
                folds = app.folds.save(folds.map { if (it.name == old) it.copy(name = v) else it })
                if (old in openFold) openFold = openFold - old + v
                renaming = null
            },
            BtnKind.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled = nn.isNotBlank(),
        )
    }
}

dropAsk?.let { v ->
ConfirmSheet(
title = "删掉「${v.title()}」？",
body = "这副是自造的，删了就没了。用过它的角色要重新挑一副。",
ok = "删掉",
kind = BtnKind.DANGER,
onOk = {
app.box.remove(v.id)
app.vtune.drop(v.id)
folds = app.folds.forget(v.id)
custom = app.box.custom()
dropAsk = null
picking = picking - v.id
refresh++
msg = "删掉了「${v.title()}」"
},
onClose = { dropAsk = null },
)
}

if (bulkAsk) {
    val cut = picking.mapNotNull { id -> pool.firstOrNull { it.id == id } }.filter { !it.builtin }
    ConfirmSheet(
        title = "删掉这 ${cut.size} 副？",
        body = "自造的音色删了就没了。用过它的角色要重新挑一副。",
        ok = "删掉",
        kind = BtnKind.DANGER,
        onOk = {
            cut.forEach { v ->
                app.box.remove(v.id)
                app.vtune.drop(v.id)
                folds = app.folds.forget(v.id)
            }
            custom = app.box.custom()
            picking = emptySet()
            bulkAsk = false
            refresh++
            msg = "删掉了 ${cut.size} 副"
        },
        onClose = { bulkAsk = false },
    )
}

editing?.let { v ->
EditVoice(
app = app,
v = v,
onClose = { editing = null },
onDone = { nv, gone ->
custom = app.box.custom()
refresh++
editing = null
aliasTick++
msg = if (gone) "删掉了「${v.title()}」" else "改好了"
}
)
}

if (cloning) {
CloneVoice(
s = s,
app = app,
onClose = { cloning = false },
onDone = { v, note ->
custom = app.box.add(v)
app.field.edit { it.copy(defaultVoice = v.name, narratorVoice = v.name) }
refresh++
cloning = false
msg = note
}
)
}

if (expAsk) {
Choices(
"导出哪一些",
{ expAsk = false },
listOf(
"只导自建（${custom.size} 副）" to {
if (custom.isEmpty()) {
msg = "还没有自建音色"
expAsk = false
} else {
expAll = false
expAsk = false
busy = "正在写…"
exporter.launch("Quolune音色-自建.json")
}
},
"连内置一起（${custom.size + Catalog.MIMO.size} 副）" to {
expAll = true
expAsk = false
busy = "正在写…"
exporter.launch("Quolune音色-全部.json")
},
)
)
}

tuning?.let { v ->
VoiceTuneSheet(
v = v,
s = s,
app = app,
onClose = { tuning = null },
onSaved = {
tuning = null
refresh++
},
)
}

(busy ?: msg)?.let { Toast(it) { if (busy == null) msg = null } }
}
}

// ─────────────────────────────────────────────────────────────

/** 认编码。手机上导出的大多是 UTF-8；但用记事本之类存过的包常常是 GBK，里面全是中文名，按 UTF-8 硬读会读出一串问号。 */
private fun decode(bytes: ByteArray): String {
    val utf8 = runCatching {
        java.nio.charset.Charset.forName("UTF-8")
            .newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(bytes))
            .toString()
    }.getOrNull()
    if (utf8 != null) return utf8.removePrefix("\uFEFF")
    return runCatching {
        String(bytes, java.nio.charset.Charset.forName("GBK"))
    }.getOrDefault("")
}

internal fun openTtsSettings(ctx: Context): Boolean {
    val pm = ctx.packageManager
    val flag = Intent.FLAG_ACTIVITY_NEW_TASK

    // 标准入口：系统的「文字转语音输出」设置页。
    runCatching {
        ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(flag))
        return true
    }

    // 各家改名了也能撞上：把系统设置里带 tts 的页面翻出来
    runCatching {
        val acts = pm.getPackageInfo("com.android.settings", PackageManager.GET_ACTIVITIES)
            .activities.orEmpty()
        val names = acts.mapNotNull { it.name }
        val hit = names.firstOrNull { n ->
            val l = n.lowercase()
            (l.contains("tts") || l.contains("texttospeech")) && l.contains("activity")
        } ?: names.firstOrNull { it.contains("TextToSpeech", true) }

        if (hit != null) {
            ctx.startActivity(Intent().setClassName("com.android.settings", hit).addFlags(flag))
            return true
        }
    }

    // 只剩这一个出口
    runCatching {
        ctx.startActivity(
            Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(flag)
        )
        return true
    }
    return false
}

/** 现在开着哪几路声源，一行写完。没开就空串。 */
private fun enginesOn(s: Settings): List<String> =
    s.engines.filter { it.on }.map {
        when (it.src) {
            com.pagefold.reader.field.VoiceSource.MIMO -> "MiMo"
            com.pagefold.reader.field.VoiceSource.SYSTEM -> "本机语音"
            com.pagefold.reader.field.VoiceSource.OPENAI -> it.name.ifBlank { "自建" }
        }
    }

/**
* 重名就加序号。
*
* @return 可以直接用的名字：要么原样，要么带一个序号后缀
*/
internal fun freeAlias(app: App, want: String, skipId: String = ""): String {
    val w = want.trim().ifBlank { "没名字" }
    val taken = com.pagefold.reader.voice.Catalog.all(app.box.custom())
        .filter { it.id != skipId }
        .map { it.title() }.toSet()
    if (w !in taken) return w
    var i = 2
    while (true) {
        val n = w.take(9) + " " + i
        if (n !in taken) return n
        i++
    }
}

/**
* 这副音色属于哪个声源，显示声源名。
*
* @param engines 现在的声源表；查不到 id 才退回 kind 上的老名字
*/
private fun nameOf(engine: String, engines: List<com.pagefold.reader.field.EngineCfg>): String {
    engines.firstOrNull { it.id == engine }?.let { return it.name }
    return when (engine) {
        "mimo" -> "MiMo"
        "system" -> "本机"
        else -> "自建"
    }
}

/** 这副音色的类型：造 / 复刻，行为不同，写在脸上。 */
private fun kindTag(v: Voice, engines: List<com.pagefold.reader.field.EngineCfg>): String = when {
    v.builtin -> ""
    v.kind == "design" -> "造"
    v.kind == "clone" -> "复刻"
    v.kind == "preset" || v.kind == "spoken" -> "名字"
    else -> ""
}

@Composable
private fun Label(name: String, right: String? = null) {
    val s = LocalSkin.current
    Row(
        Modifier.fillMaxWidth().padding(start = Sz.gutter, end = Sz.gutter, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, fontSize = 13.sp, color = s.ink, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp)
        Spacer(Modifier.weight(1f))
        if (!right.isNullOrBlank()) Text(right, fontSize = 11.sp, color = s.inkFaint)
    }
}

@Composable
internal fun Card(content: @Composable ColumnScope.() -> Unit) {
    val s = LocalSkin.current
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(s.rCard))
            .background(s.surface)
            .border(1.dp, s.hairSoft, RoundedCornerShape(s.rCard))
            .padding(horizontal = 14.dp),
        content = content
    )
}

@Composable
internal fun Line() {
    val s = LocalSkin.current
    Box(Modifier.fillMaxWidth().height(0.6.dp).background(s.hairSoft))
}

@Composable
private fun CardVoice(
    v: Voice,
    on: Boolean,
    playing: Boolean,
    /** 正在合成这一副。合成要几秒，这几秒里不能装成「正在播」。 */
    loading: Boolean,
    engines: List<com.pagefold.reader.field.EngineCfg>,
    onSay: () -> Unit,
    onUse: () -> Unit,
    onTune: () -> Unit,
) {
    val tag = kindTag(v, engines)
    val s = LocalSkin.current
    val cardShape = RoundedCornerShape(s.rCard)
    val cardSurface = when (s.mat) {
        com.pagefold.reader.kit.Mat.GLASS ->
            if (on) s.panelLift else s.surface
        com.pagefold.reader.kit.Mat.FROST ->
            if (on) s.panelLift else s.panel
        com.pagefold.reader.kit.Mat.HUD ->
            if (on) s.panelLift else s.panel
        com.pagefold.reader.kit.Mat.PAPER ->
            if (on) s.panelLift else s.panel
    }
    Column(
        Modifier.fillMaxSize()
            .padding(horizontal = 4.dp)
            .clip(cardShape)
            .background(cardSurface)
            .border(
                if (on) 1.2.dp else 1.dp,
                if (on) s.flame.copy(alpha = 0.68f) else s.hairSoft,
                cardShape
            )
            .padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                v.title(), fontSize = 22.sp,
                color = if (on) s.flame else s.ink,
                fontWeight = FontWeight.Medium, fontFamily = s.titleFont,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 176.dp)
            )
            if (v.gender == "f" || v.gender == "m") {
                Spacer(Modifier.width(8.dp))
                Text(
                    if (v.gender == "f") "女" else "男",
                    fontSize = 11.sp, color = s.inkFaint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(s.rChip))
                        .background(s.inkFaint.copy(alpha = 0.09f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
            if (tag.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    tag,
                    fontSize = 11.sp,
                    color = if (tag == "造") s.warn else s.inkDim,
                    modifier = Modifier
                        .clip(RoundedCornerShape(s.rChip))
                        .background(s.inkFaint.copy(alpha = 0.09f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            /* 右上角永远是家名，不写「在用」。 */
            Text(
                nameOf(v.engine, engines),
                fontSize = 11.sp, color = s.inkFaint
            )
        }
        Spacer(Modifier.height(7.dp))
        /* 描述为空就不画这一行。家名右上角已经有一份。 */
        if (v.desc.isNotBlank()) {
            Text(
                v.desc,
                fontSize = 11.sp, color = s.inkDim, lineHeight = 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 试听是一颗按钮，不是两个灰字。一行字摆在那儿，没人知道能按。
            Row(
                Modifier
                    .clip(RoundedCornerShape(s.rChip))
                    .background(if (playing) s.flame else s.flameGhost)
                    .tap { if (!loading) onSay() }
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    when {
                        loading -> "…"
                        playing -> "■"
                        else -> "▶"
                    },
                    fontSize = 11.sp,
                    color = if (playing) s.ground else s.flame,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        loading -> "合成中"
                        playing -> "停"
                        else -> "试听"
                    },
                    fontSize = 11.sp,
                    color = if (playing) s.ground else s.flame,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "调",
                fontSize = 11.sp,
                color = s.inkFaint,
                modifier = Modifier
                    .clip(RoundedCornerShape(s.rChip))
                    .tap { onTune() }
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            )
            if (!on) {
                Text(
                    "改用这副",
                    fontSize = 11.sp, color = s.inkFaint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(s.rChip))
                        .tap { onUse() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun VoiceRow(
    v: Voice,
    on: Boolean,
    playing: Boolean,
    loading: Boolean,
    engines: List<com.pagefold.reader.field.EngineCfg>,
    onUse: () -> Unit,
    onSay: () -> Unit,
    onTune: () -> Unit,
    onEdit: (() -> Unit)?,
    /** 这一屏在勾人：左边多一个勾。 */
    tick: Boolean = false,
    checked: Boolean = false,
    onCheck: () -> Unit = {},
    /** 长按。自造的那几副拿它删。 */
    onHold: (() -> Unit)? = null,
) {
    val s = LocalSkin.current
    val tag = kindTag(v, engines)
    Row(
        Modifier.fillMaxWidth()
            .then(
                if (onHold != null) Modifier.tapHold({ if (tick) onCheck() else onUse() }, onHold)
                else Modifier.tap { if (tick) onCheck() else onUse() }
            )
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (tick) {
            Box(
                Modifier.padding(end = 10.dp).size(16.dp).clip(RoundedCornerShape(s.rChip))
                    .background(if (checked) s.flame else Color.Transparent)
                    .border(1.dp, if (checked) s.flame else s.hairSoft, RoundedCornerShape(s.rChip)),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) Text("✓", fontSize = 10.sp, color = s.onFlame)
            }
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    v.title(), fontSize = 15.sp,
                    color = if (on) s.flame else s.ink,
                    fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (v.gender == "f" || v.gender == "m") {
                    Spacer(Modifier.width(5.dp))
                    Text(if (v.gender == "f") "女" else "男", fontSize = 11.sp, color = s.inkFaint)
                }
                if (tag.isNotEmpty()) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        tag, fontSize = 11.sp,
                        color = if (tag == "造") s.warn else s.inkFaint
                    )
                }
                if (on) {
                    Spacer(Modifier.width(6.dp))
                    Text("在用", fontSize = 11.sp, color = s.flame)
                }
            }
            val sub = v.desc
            if (sub.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    sub, fontSize = 11.sp, color = s.inkFaint,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            Modifier.size(32.dp).clip(CircleShape)
                .border(1.dp, s.hairSoft, CircleShape)
                .tap {
                    if (!loading) onSay()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                when {
                    loading -> "…"
                    playing -> "■"
                    else -> "▶"
                },
                fontSize = 11.sp, color = if (playing) s.flame else s.inkDim,
                textAlign = TextAlign.Center
            )
        }
        Text(
            "调",
            fontSize = 11.sp, color = s.inkFaint,
            modifier = Modifier
                .clip(RoundedCornerShape(s.rChip))
                .tap { onTune() }
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
        /* 入口写「编辑」，不画一个 ×。 */
        if (onEdit != null) {
            Text(
                "编辑",
                fontSize = 11.sp, color = s.inkFaint,
                modifier = Modifier
                    .clip(RoundedCornerShape(s.rChip))
                    .tap { onEdit() }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
// ─────────────────────────────────────────────────────────────
// 分组：把几副音色收进一个组，组名自己写
// ─────────────────────────────────────────────────────────────

/** 把勾上的那几副放进一个组。写新名字，或者点一个已有的组。 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FoldSheet(
    folds: List<String>,
    name: String,
    count: Int,
    onName: (String) -> Unit,
    onClose: () -> Unit,
    onOk: (String) -> Unit,
) {
    val s = LocalSkin.current
    val key = name.trim()
    /* 写的是已有的组名，就是并进那一组；只有新名字才去重。 */
    val merges = key.isNotEmpty() && key in folds
    val landed = if (merges) key else com.pagefold.reader.book.freeLabel(key, folds)

    Paper(title = "放进哪一组", onClose = onClose, maxFraction = 0.62f) {
        Field(name, "组名，随便写", 0) { onName(it.take(10)) }
        if (folds.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("或者放进已有的", fontSize = 11.sp, color = s.inkFaint)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                folds.forEach { f ->
                    PickChip(f, key == f, {
                        onName(f)
                        onOk(f)
                    })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Btn(
            if (merges) "把这 $count 副并进「$landed」" else "把这 $count 副放进「$landed」",
            { onOk(key) },
            BtnKind.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled = key.isNotEmpty(),
        )
    }
}

// ─────────────────────────────────────────────────────────────
// 编辑一副自建音色：改名、改那句话、删掉
// ─────────────────────────────────────────────────────────────

/** 一副音色。名字谁都能改；描述只有现造的那种能改。 */
@Composable
private fun EditVoice(
    app: App,
    v: Voice,
    onClose: () -> Unit,
    /** @param gone true = 这副已经删掉了 */
    onDone: (Voice?, Boolean) -> Unit,
) {
    val skin = LocalSkin.current
    val ctx = LocalContext.current
    var name by remember(v.id) { mutableStateOf(v.title()) }
    var body by remember(v.id) { mutableStateOf(v.param) }
    var hint by remember(v.id) { mutableStateOf<String?>(null) }
    var asking by remember(v.id) { mutableStateOf(false) }

    val shaper = v.kind == "design" && !v.builtin

    Paper(title = v.title(), onClose = onClose, maxFraction = 0.86f) {
        Column(Modifier.fillMaxWidth()) {
            Text("名字", fontSize = 11.sp, color = skin.inkFaint)
            Spacer(Modifier.height(5.dp))
            Field(value = name, onChange = { name = it.take(12) }, placeholder = v.name)

            if (shaper) {
                Spacer(Modifier.height(12.dp))
                Text("音色描述", fontSize = 11.sp, color = skin.inkFaint)
                Spacer(Modifier.height(5.dp))
                Field(
                    value = body,
                    onChange = { body = it.take(180) },
                    placeholder = "三十多岁的男声，偏低，说话慢，尾音有点哑",
                    minHeight = 84.dp
                )
            }

            hint?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, fontSize = 11.sp, color = skin.inkDim)
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Btn("取消", onClose, BtnKind.GHOST, modifier = Modifier.weight(1f))
                Btn(
                    "保存",
                    {
                        val want = name.trim()
                        if (want.isBlank()) { hint = "名字不能空着"; return@Btn }
                        if (shaper && body.isBlank()) { hint = "音色描述不能空着"; return@Btn }

                        /* 名字进改名表，不碰 name 本身。改回出厂那个就等于没改过。 */
                        val got = freeAlias(app, want, skipId = v.id)
                        app.aliases.put(v.id, if (got == v.name) "" else got)
                        var fixed = v.copy(alias = if (got == v.name) "" else got)

                        if (shaper && body.trim() != v.param) {
                            fixed = fixed.copy(
                                param = body.trim(),
                                desc = body.trim().take(24),
                                alias = "",
                            )
                            app.box.save(app.box.custom().map { if (it.id == v.id) fixed.copy(alias = "") else it })
                            app.aliases.forget(v.id)
                            fixed = fixed.copy(alias = "")
                        }
                        onDone(fixed, false)
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            /* 内置的不给删：可以再建一副同名的，但出厂那几副永远在。 */
            if (!v.builtin) {
                Spacer(Modifier.height(18.dp))
                Line()
                Spacer(Modifier.height(12.dp))
                if (!asking) {
                    Text(
                        "删掉这副",
                        fontSize = 13.sp, color = skin.bad,
                        modifier = Modifier
                            .clip(RoundedCornerShape(skin.rChip))
                            .tap { asking = true }
                            .padding(horizontal = 2.dp, vertical = 6.dp)
                    )
                } else {
                    Text(
                        if (v.kind == "clone") "删掉之后，本机存的录音样本也一起清掉。" else "删掉就没了，重做还得再写一遍。",
                        fontSize = 11.sp, color = skin.inkDim, lineHeight = 16.sp
                    )
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Btn("算了", { asking = false }, BtnKind.GHOST, modifier = Modifier.weight(1f))
                        Btn(
                            "删掉",
                            {
                                // 复刻的那副，样本留在 files/clones 里。只删音色不删样本，盘上会攒下再也用不到的录音，一段几兆。
                                if (v.kind == "clone") runCatching { CloneStore.drop(ctx, v.param) }
                                app.box.remove(v.id)
                                app.aliases.forget(v.id)

                                val st = app.field.now
                                if (st.defaultVoice == v.name) {
                                    app.field.edit { it.copy(defaultVoice = "", narratorVoice = "") }
                                }
                                onDone(null, true)
                            },
                            BtnKind.DANGER,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// 造一副音色：一屏填完，建成再说
// ─────────────────────────────────────────────────────────────

@Composable
private fun NewVoice(
    s: Settings,
    app: App,
    onClose: () -> Unit,
    /** @param bad 引擎用不了：音色照样留着，只是现在念不出东西 */
    onDone: (Voice, Boolean) -> Unit,
) {
    val skin = LocalSkin.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("m") }
    var desc by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }

    Paper(title = "造一副音色", onClose = onClose, maxFraction = 0.86f) {
        Column(Modifier.fillMaxWidth()) {
            Text("名字", fontSize = 11.sp, color = skin.inkFaint)
            Spacer(Modifier.height(5.dp))
            Field(value = name, onChange = { name = it.take(12) }, placeholder = "沈砚")

            Spacer(Modifier.height(12.dp))
            Text("性别", fontSize = 11.sp, color = skin.inkFaint)
            Spacer(Modifier.height(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("m" to "男声", "f" to "女声").forEach { (k, label) ->
                    val on = gender == k
                    Box(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(skin.rChip))
                            .background(if (on) skin.flame else skin.surface)
                            .border(
                                1.dp,
                                if (on) Color.Transparent else skin.hairSoft,
                                RoundedCornerShape(skin.rChip)
                            )
                            .tap { gender = k }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = 13.sp, color = if (on) skin.onFlame else skin.inkDim)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("音色描述", fontSize = 11.sp, color = skin.inkFaint)
            Spacer(Modifier.height(5.dp))
            Field(
                value = desc,
                onChange = { desc = it.take(180) },
                placeholder = "三十多岁的男声，偏低，说话慢，尾音有点哑",
                minHeight = 84.dp
            )
            Spacer(Modifier.height(5.dp))
            Text(
                "这句话就是音色本身。改一个字，声音就跟着变。",
                fontSize = 11.sp, color = skin.inkFaint, lineHeight = 16.sp
            )
            Spacer(Modifier.height(5.dp))
            /* 这一句要写。造出来的不是固定音色，每次念书按这句话现生成。 */
            Text(
                "每次念书都按这句话重新生成，两次未必一模一样。要固定的音色，用「克隆一段」。",
                fontSize = 11.sp, color = skin.inkFaint, lineHeight = 16.sp
            )

            hint?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, fontSize = 11.sp, color = skin.inkDim)
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Btn("取消", onClose, BtnKind.GHOST, modifier = Modifier.weight(1f))
                Btn(
                    if (busy) "在建…" else "建好",
                    {
                        if (busy) return@Btn
                        if (name.isBlank()) {
                            hint = "先填名字"
                            return@Btn
                        }
                        if (desc.isBlank()) {
                            hint = "先写一句音色描述"
                            return@Btn
                        }
                        busy = true
                        scope.launch {
                            val v = Voice(
                                id = "u_" + System.currentTimeMillis().toString(36),
                                name = freeAlias(app, name),
                                kind = "design",
                                engine = "mimo",
                                param = desc,
                                desc = desc.take(24),
                                gender = gender,
                            )
                            // 先落盘。念不出来是引擎的事，不是你填错。
                            val ok = withContext(Dispatchers.IO) {
                                runCatching { app.synth.make(s, v, "这一句，试试音色。", null) }.isSuccess
                            }
                            busy = false
                            onDone(v, !ok)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !busy
                )
            }
        }
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    minHeight: androidx.compose.ui.unit.Dp = 44.dp,
) {
    val s = LocalSkin.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = minHeight)
            .clip(RoundedCornerShape(s.rChip))
            .background(s.ground)
            .border(1.dp, s.hairSoft, RoundedCornerShape(s.rChip))
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontSize = 13.sp, color = s.inkFaint, lineHeight = 19.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = TextStyle(color = s.ink, fontSize = 13.sp, lineHeight = 19.sp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ─────────────────────────────────────────────────────────────
// 判断这一副属于哪套协议、会发哪个模型
// ─────────────────────────────────────────────────────────────

/** 这副音色走哪套协议。跟合成层 [com.pagefold.reader.voice.Synth] 一个判法。 */
internal fun protoOf(v: Voice, engines: List<com.pagefold.reader.field.EngineCfg>): String {
    engines.firstOrNull { it.id == v.engine }?.let { return it.protocol }
    return when (v.engine.lowercase()) {
        "system" -> "system"
        else -> "mimo"
    }
}

/** 这副音色这一次真正会发出去的模型名。造、复刻、朗读三格各管一路。 */
internal fun modelOf(v: Voice, engines: List<com.pagefold.reader.field.EngineCfg>): String {
    val e = engines.firstOrNull { it.id == v.engine } ?: return ""
    return when (v.kind) {
        "design" -> e.designOr()
        "clone" -> e.cloneOr()
        else -> e.modelOr()
    }
}

/**
* 一副音色的所有可调项。
*
* @param knobs 这一副能调哪几样，由它所属的协议和模型决定
*/
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun TuneRows(
    knobs: List<com.pagefold.reader.field.Knob>,
    proto: String,
    model: String,
    draft: com.pagefold.reader.field.Vt,
    onChange: (com.pagefold.reader.field.Vt) -> Unit,
) {
    val s = LocalSkin.current
    fun has(k: com.pagefold.reader.field.Knob) = k in knobs

    if (has(com.pagefold.reader.field.Knob.MOOD)) {
        Text("调门", fontSize = 13.sp, color = s.ink, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
        val custom = draft.mood.isNotBlank() && draft.mood !in STYLES
        var write by remember { mutableStateOf(custom) }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            PickChip("跟随全局", draft.mood.isBlank(), {
                write = false
                onChange(draft.copy(mood = ""))
            })
            STYLES.forEach { st ->
                PickChip(st, draft.mood == st, {
                    write = false
                    onChange(draft.copy(mood = if (draft.mood == st) "" else st))
                })
            }
            /* 六个档不够用的时候自己写一句。这一格一直在这里，不藏在别处。 */
            PickChip("自己写", write && custom, {
                write = true
                if (draft.mood in STYLES) onChange(draft.copy(mood = ""))
            })
        }
        if (write) {
            Spacer(Modifier.height(10.dp))
            Text(
                "自定义语气",
                fontSize = Sz.micro.sp,
                color = s.inkFaint,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            com.pagefold.reader.kit.Field(
                value = if (custom) draft.mood else "",
                onChange = { onChange(draft.copy(mood = it.take(40))) },
                placeholder = "写一句希望它怎么念，例如：语气轻柔，像在讲睡前故事",
                singleLine = false,
                maxLines = 3,
            )
        }
        Spacer(Modifier.height(6.dp))
    }

    val sliders = knobs.filter {
        it == com.pagefold.reader.field.Knob.SPEED ||
            it == com.pagefold.reader.field.Knob.PITCH ||
            it == com.pagefold.reader.field.Knob.VOLUME
    }
    if (sliders.isNotEmpty()) {
        Card {
            Column(Modifier.padding(vertical = 2.dp)) {
                if (has(com.pagefold.reader.field.Knob.SPEED)) {
                    /* 尺子拖到任意一格：0.5–3.0，每格 0.05。 */
                    Ruler(
                        "语速", draft.speed.toFloat(), 50f, 300f, 5f,
                        { onChange(draft.copy(speed = it.roundToInt())) },
                        format = { com.pagefold.reader.field.Caps.speedText(it.roundToInt()) },
                    )
                    /* 底下这几档点一下就到，省得拖。两行铺开，不横着滚，滚起来末档只露半个字。 */
                    val steps = com.pagefold.reader.field.Caps.SPEEDS
                    Column(Modifier.padding(top = 6.dp, bottom = 2.dp)) {
                        steps.chunked(4).forEach { rowOf ->
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                rowOf.forEach { v ->
                                    PickChip(
                                        com.pagefold.reader.field.Caps.speedText(v),
                                        v == draft.speed,
                                        { onChange(draft.copy(speed = v)) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (has(com.pagefold.reader.field.Knob.PITCH)) {
                    Ruler(
                        "音调", draft.pitch.toFloat(), 50f, 200f, 5f,
                        { onChange(draft.copy(pitch = it.roundToInt())) },
                        low = "50%", high = "200%",
                        format = { com.pagefold.reader.field.Caps.pitchText(it.roundToInt()) },
                    )
                }
                if (has(com.pagefold.reader.field.Knob.VOLUME)) {
                    Ruler(
                        "音量", draft.volume.toFloat(), 50f, 200f, 5f,
                        { onChange(draft.copy(volume = it.roundToInt())) },
                        unit = "%",
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    val fxKnobs = knobs.filter {
        it == com.pagefold.reader.field.Knob.BRIGHT ||
            it == com.pagefold.reader.field.Knob.SOFT ||
            it == com.pagefold.reader.field.Knob.CLEAR
    }
    if (fxKnobs.isNotEmpty()) {
        Text("音色的质地", fontSize = 13.sp, color = s.ink, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
        Card {
            Column(Modifier.padding(vertical = 2.dp)) {
                if (has(com.pagefold.reader.field.Knob.BRIGHT)) {
                    Ruler(
                        "低沉 ↔ 明亮", draft.bright.toFloat(), 0f, 200f, 5f,
                        { onChange(draft.copy(bright = it.roundToInt())) },
                        low = "更沉", high = "更亮",
                    )
                }
                if (has(com.pagefold.reader.field.Knob.SOFT)) {
                    Ruler(
                        "刚劲 ↔ 轻柔", draft.soft.toFloat(), 0f, 200f, 5f,
                        { onChange(draft.copy(soft = it.roundToInt())) },
                        low = "更刚", high = "更柔",
                    )
                }
                if (has(com.pagefold.reader.field.Knob.CLEAR)) {
                    Ruler(
                        "浑厚 ↔ 清脆", draft.clear.toFloat(), 0f, 200f, 5f,
                        { onChange(draft.copy(clear = it.roundToInt())) },
                        low = "更厚", high = "更脆",
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (has(com.pagefold.reader.field.Knob.TEMP)) {
        Card {
            Column(Modifier.padding(vertical = 2.dp)) {
                Ruler(
                    "采样温度", draft.temp.toFloat(), 0f, 100f, 5f,
                    { onChange(draft.copy(temp = it.roundToInt())) },
                    low = "0.00", high = "1.00",
                    format = { "%.2f".format(it / 100f) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (has(com.pagefold.reader.field.Knob.FX)) {
        Text("音效", fontSize = 13.sp, color = s.ink, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PickChip("不加", draft.fx.isBlank(), {
                onChange(draft.copy(fx = ""))
            }, Modifier.padding(end = 6.dp))
            com.pagefold.reader.field.Caps.fxOptions().forEach { (id, cn) ->
                PickChip(cn, draft.fx == id, {
                    onChange(draft.copy(fx = if (draft.fx == id) "" else id))
                }, Modifier.padding(end = 6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (has(com.pagefold.reader.field.Knob.BOOST)) {
        Text("语种增强", fontSize = 13.sp, color = s.ink, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PickChip("不指定", draft.boost.isBlank(), {
                onChange(draft.copy(boost = ""))
            }, Modifier.padding(end = 6.dp))
            listOf("Chinese" to "中文", "Chinese,Yue" to "中粤", "English" to "英文", "auto" to "自动")
                .forEach { (id, cn) ->
                    PickChip(cn, draft.boost == id, {
                        onChange(draft.copy(boost = if (draft.boost == id) "" else id))
                    }, Modifier.padding(end = 6.dp))
                }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (has(com.pagefold.reader.field.Knob.NORM)) {
        Text("文本归一化", fontSize = 13.sp, color = s.ink, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PickChip("不处理", draft.norm.isBlank(), {
                onChange(draft.copy(norm = ""))
            }, Modifier.padding(end = 6.dp))
            listOf("basic" to "快", "quality" to "细").forEach { (id, cn) ->
                PickChip(cn, draft.norm == id, {
                    onChange(draft.copy(norm = if (draft.norm == id) "" else id))
                }, Modifier.padding(end = 6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (has(com.pagefold.reader.field.Knob.DIALECT)) {
        Text("方言", fontSize = 13.sp, color = s.ink, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PickChip("不指定", draft.dialect.isBlank(), {
                onChange(draft.copy(dialect = ""))
            }, Modifier.padding(end = 6.dp))
            com.pagefold.reader.field.Caps.dialectOptions().forEach { (id, cn) ->
                PickChip(cn, draft.dialect == id, {
                    onChange(draft.copy(dialect = if (draft.dialect == id) "" else id))
                }, Modifier.padding(end = 6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (has(com.pagefold.reader.field.Knob.SILENCE)) {
        Card {
            Column(Modifier.padding(vertical = 2.dp)) {
                Ruler(
                    "念完留多久", draft.silence.toFloat(), 0f, 3000f, 100f,
                    { onChange(draft.copy(silence = it.roundToInt())) },
                    unit = "ms", low = "0", high = "3000",
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (has(com.pagefold.reader.field.Knob.LANG)) {
        Text("语种", fontSize = 13.sp, color = s.ink, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            com.pagefold.reader.field.Caps.langOptions().forEach { lg ->
                PickChip(
                    if (lg == "Auto") "自动" else lg,
                    (draft.lang.ifBlank { "Chinese" }) == lg,
                    { onChange(draft.copy(lang = lg)) },
                    Modifier.padding(end = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** 「调」点开的那张纸。里面跟顶上那一块是同一个 [TuneRows]，所以两处永远一致。 */
@Composable
private fun VoiceTuneSheet(
    v: Voice,
    s: Settings,
    app: App,
    onClose: () -> Unit,
    onSaved: () -> Unit,
) {
    val skin = LocalSkin.current
    val proto = protoOf(v, s.engines)
    val model = modelOf(v, s.engines)
    val knobs = com.pagefold.reader.field.Caps.of(proto, model, v.kind)

    // 没调过这一副，就从它自己的原速起，不跟读书页的倍速。
    val saved = remember(v.id) {
        if (app.vtune.has(v.id)) app.vtune.of(v.id) else com.pagefold.reader.field.Vt()
    }
    var cur by remember(v.id) { mutableStateOf(saved) }
    val dirty = cur != saved

    /* 这张纸里也能试听。调完不听见，就得先存下、退出去、在列表里再找一次那一行，三步里两步是多余的。 */
    val scope = rememberCoroutineScope()
    val playing = Audition.isOn(v.id)
    var hearing by remember(v.id) { mutableStateOf(false) }
    fun hear() {
        if (Audition.isOn(v.id)) {
            Audition.stop()
            return
        }
        scope.launch {
            hearing = true
            val line = "这一段，念给你听。"
            val clip = withContext(Dispatchers.IO) {
                runCatching {
                    val mood = cur.mood.ifBlank { s.style }
                    val read = Cue.of(line, null, null, mood, !s.cue)
                    app.synth.make(s, v, line, read, one = cur)
                }.getOrNull()
            }
            hearing = false
            if (clip == null) return@launch
            if (Audition.play(v.id, clip.file.absolutePath, cur.speed, cur.pitch)) {
                app.synth.notePlayed(clip, line, v.name, trial = true)
            }
        }
    }

    Paper(
        title = v.title(),
        sub = listOf(nameOf(v.engine, s.engines), v.desc).filter { it.isNotBlank() }.joinToString(" "),
        onClose = onClose,
        maxFraction = 0.80f,
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (knobs.isEmpty()) {
                Text(
                    com.pagefold.reader.field.Caps.why(proto, model, v.kind),
                    fontSize = 13.sp, color = skin.inkDim, lineHeight = 19.sp,
                )
            } else {
                TuneRows(knobs, proto, model, cur) { cur = it }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Btn(
                    when {
                        hearing -> "合成中"
                        playing -> "停"
                        else -> "试听"
                    },
                    { hear() },
                    BtnKind.GHOST,
                    modifier = Modifier.weight(1f)
                )
                if (dirty) {
                    Btn(
                        "存下",
                        {
                            app.vtune.put(v.id, cur)
                            onSaved()
                        },
                        BtnKind.PRIMARY,
                        Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
