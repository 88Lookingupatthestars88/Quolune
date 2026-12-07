package com.pagefold.reader.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagefold.reader.App
import com.pagefold.reader.book.BookMeta
import com.pagefold.reader.book.CastBook
import com.pagefold.reader.book.CastName
import com.pagefold.reader.book.CastRole
import com.pagefold.reader.book.CastRule
import com.pagefold.reader.book.Counts
import com.pagefold.reader.book.GROUP_DEFAULT
import com.pagefold.reader.book.Look
import com.pagefold.reader.book.Match
import com.pagefold.reader.book.RuleCodec
import com.pagefold.reader.book.Words
import com.pagefold.reader.book.freeLabel
import androidx.compose.ui.platform.LocalContext
import com.pagefold.reader.kit.Btn
import com.pagefold.reader.kit.BtnKind
import com.pagefold.reader.kit.IconBtn
import com.pagefold.reader.kit.LocalSkin
import com.pagefold.reader.kit.Paper
import com.pagefold.reader.kit.PickChip
import com.pagefold.reader.kit.T
import com.pagefold.reader.kit.tap
import com.pagefold.reader.field.VoiceSource
import com.pagefold.reader.voice.AiJob
import com.pagefold.reader.voice.Assign
import com.pagefold.reader.voice.AutoCast
import com.pagefold.reader.voice.Catalog
import com.pagefold.reader.voice.Chat
import com.pagefold.reader.voice.Chats
import com.pagefold.reader.voice.Voice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 派角。一本书一张表。三段：旁白和对白 → 角色 → 规则。 */
@Composable
fun CastScreen(
    book: BookMeta?,
    app: App,
    onChanged: () -> Unit = {},
    /** 点某一句下面的「跳到书里」：跳回书里那一处。 */
    onJump: ((ch: Int, at: Int) -> Unit)? = null,
    /** 章节目录。有话要按章分组，没它只能写「第 12 章」。 */
    chapters: List<com.pagefold.reader.book.Chapter> = emptyList(),
    /** 是当一张纸抽上来的（压在阅读页上），还是独占一页（从定音进来）。 */
    sheet: Boolean = false,
    onBack: () -> Unit,
) {
    val s = LocalSkin.current
    val scope = rememberCoroutineScope()
    val groups = remember(book?.id, app.box.custom().size, com.pagefold.reader.voice.SysCache.rev) {
        Catalog.groups(app.field.now.engines, app.box.custom())
    }

    var cast by remember(book?.id, AiJob.castDirty) { mutableStateOf(loadCast(app, book)) }
    /** 现在真能用的音色。旁白、对白那两行照它写。 */
    val pool = remember(groups) { groups.flatMap { it.second } }
    var msg by remember { mutableStateOf<String?>(null) }

    /** 0 旁白、1 对白。null = 那张纸没开。 */
    var personEdit by remember { mutableStateOf<Int?>(null) }
    /** 正在看谁的话。单人的纸是「他的话 + 音色」，组的纸是「音色 + 成员」。 */
    var voiceEdit by remember { mutableStateOf<String?>(null) }
    /** 台账（这本书里谁在说话）开没开。 */
    var ledger by remember { mutableStateOf(false) }
    /** 正在改第几条规则。-1 = 新加一条。 */
    var ruleEdit by remember { mutableStateOf<Int?>(null) }
    /** 加人那张纸：0 没开、1 选一个还是多个、2 加一个、3 加一批。 */
    var adding by remember { mutableStateOf(0) }
    /** 并成一组那张纸。 */
    var grouping by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf<Set<String>>(emptySet()) }
    var groupName by remember { mutableStateOf("") }
    /** 题材词表那张纸。 */
    var wordsOpen by remember { mutableStateOf(false) }

    /** 这本书剔掉的词那张纸。 */
    var offOpen by remember { mutableStateOf(false) }
    /** 完整名单那张纸。 */
    var allOpen by remember { mutableStateOf(false) }
    /** 名单那张纸滚到哪儿了。点进一个人再退出来，位置不变。 */
    val allList = rememberLazyListState()
    /** 音色那张纸是从名单点进来的。关掉它要还回名单，不是退回派角。 */
    var fromAll by remember { mutableStateOf(false) }
    /** 组里点开的那个人。他这张纸叠在组那张上面。 */
    var memberView by remember { mutableStateOf<String?>(null) }
    /** 「没认出是谁说的」那张纸开着没有。 */
    var unsureOpen by remember { mutableStateOf(false) }
    /** 名单里的搜索。 */
    var find by remember { mutableStateOf("") }
    /** "import" / "export" / "paste"，空 = 都没开。 */
    var panel by remember { mutableStateOf("") }
    var paste by remember { mutableStateOf("") }
    /** 加人那张纸里手写的那一格。 */
    var hand by remember { mutableStateOf("") }
    /** 准备写出去的那一坨。 */
    var outBody by remember { mutableStateOf("") }
    /** 这份表动过没有。退出时外层按它决定要不要重读。 */
    var dirty by remember { mutableStateOf(false) }

    /* AI 那一趟的状态不在这一页里，在 [AiJob]。 */
    val aiStamp = AiJob.stamp
    LaunchedEffect(aiStamp) {
        if (aiStamp > 0) {
            cast = loadCast(app, book)
            dirty = true
        }
    }

    fun save(next: CastBook, note: String? = null) {
        cast = next
        val json = RuleCodec.toJson(next)
        if (book == null) app.field.edit { it.copy(castJson = json) }
        else app.shelf.setCast(book.id, json)
        /* 外层那份快照（阅读页拿着的 book）先不刷新。 */
        dirty = true
        if (note != null) msg = note
    }

    fun say(t: String) { msg = t }

    /** 关掉音色那张纸。从完整名单点进来的，关掉之后还回名单 —— 在那儿就是挨个往下调，每调一个人都退回派角、再重新点「全看」进来找位置。 */
    fun closeVoice() {
        memberView = null
        voiceEdit = null
        if (fromAll) {
            fromAll = false
            allOpen = true
        }
    }

    /**
     * 删掉一个人：角色表、名单、指着他的句子都摘掉，名字进 [CastBook.off]，句子归「没认出」。
     *
     * @param quiet 一趟删一串时只在最后报一次数
     */
    fun dropFromPool(who: String, quiet: Boolean = false) {
        val keep = cast.roles.filter { it.name != who }
        val pool = cast.pool.filter { it.name != who }
            .map { it.copy(alt = it.alt.filter { a -> a != who }) }
        val pins = cast.pins.filter { it.who != who }
        val off = (cast.off + who).distinct()
        save(cast.copy(roles = keep, pool = pool, pins = pins, off = off), if (quiet) null else "删掉了「$who」")
        val bid = book?.id.orEmpty()
        if (bid.isBlank()) return
        app.evict(bid, who) { n ->
            if (quiet) return@evict
            msg = when {
                n > 0 -> "「$who」的 $n 句回到了没认出"
                n == 0 -> "「$who」名下没有句子，没认出没变"
                else -> "这本书的账不在，他的句子没动"
            }
            dirty = true
            onChanged()
        }
    }

    val state = book?.let { Counts.of(it.id) } ?: Counts.IDLE

    /* 书上还有多少句没认出来。 */
    val unsureN = remember(book?.id, cast.pins, state, com.pagefold.reader.book.Lines.tick.intValue) {
        if (book == null) 0 else com.pagefold.reader.book.Lines
            .unsureCount(app, book.id, cast.pins)
    }

    /* 书一进来就数，不等用户按。数完的那一刻把表重读一遍 —— 只在「正在数 → 数完」这一下读。 */
    var seen by remember(book?.id) { mutableStateOf(Counts.of(book?.id.orEmpty())) }
    LaunchedEffect(book?.id) {
        if (book != null) Counts.ensure(app, book)
    }
    /*
     * 数人那条线只在「数完了」这一下重读名单。
     * 挂在快照流上，不订阅组合 —— 订阅的话每章进度一变，整页连同几百行名单都要重画。
     */
    LaunchedEffect(book?.id) {
        val b = book ?: return@LaunchedEffect
        snapshotFlow { Counts.version.intValue }.collect {
            val now = Counts.of(b.id)
            if (now == Counts.DONE && seen != Counts.DONE) {
                cast = loadCast(app, app.shelf.find(b.id) ?: b)
                /* 名单整份换过了，手上翻开的旧名单/旧组都不是这一份，收掉。 */
                fromAll = false
                voiceEdit = null
                // 外层那本快照也过时了，让它重读一遍，念出来的才是新名单。
                onChanged()
            }
            seen = now
        }
    }

    /** 用户自己按的那一下。 */
    fun count() {
        val b = book ?: return
        Counts.redo(app, b)
    }

    // ── 读写文件 ──────────────────────────────────────────

    val writeFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val body = outBody
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openOutputStream(uri)?.use { it.write(body.toByteArray()) }
                    true
                }.getOrDefault(false)
            }
            say(if (ok) "写出去了" else "写不进去")
        }
    }

    /** 读进来一坨。三种都认：这里导出的 .cast（整份 JSON）、一行一组的 （人 人）音色、和更早那种「谁｜音色｜正则」。 */
    fun take(raw: String) {
        if (raw.isBlank()) { say("这儿没有东西"); return }
        val head = raw.trimStart()
        val loaded = runCatching {
            if (head.startsWith("{")) RuleCodec.fromJson(raw)
            else {
                val byGroup = RuleCodec.fromGroups(raw)
                if (byGroup.roles.isEmpty()) {
                    RuleCodec.toBook(RuleCodec.fromText(raw), cast.narrator, cast.dialog)
                } else byGroup.copy(rules = emptyList())
            }
        }.getOrNull()
        if (loaded == null || (loaded.rules.isEmpty() && loaded.roles.isEmpty())) {
            say("里头没读出东西")
            return
        }
        // 音色是本机攒的：表里没写的，留旧的。
        val mine = cast.roles.filter { it.voice.isNotBlank() }.associate { it.name to it.voice }
        /* 句数按名字从旧名单带过来。一行一组那种文件里没有句数，照它建的名单全是 0。 */
        val known = cast.pool.associate { it.name to it.lines }
        val filled = loaded.pool.map { p -> p.copy(lines = known[p.name] ?: 0) }
        save(
            loaded.copy(
                roles = loaded.roles.map { it.copy(voice = it.voice.ifBlank { mine[it.name].orEmpty() }) },
                pool = filled,
                narrator = loaded.narrator.ifBlank { cast.narrator },
                dialog = loaded.dialog.ifBlank { cast.dialog },
                // 题材包是认人的，导入一份派角不该把它清空。
                packs = loaded.packs.ifEmpty { cast.packs },
            ),
            "进来了 ${loaded.roles.size} 个角色 · ${loaded.rules.size} 条规则",
        )
        panel = ""
    }

    /** 把「让 AI 排」这张纸摊开。 */
    fun runAi() {
        val why = AiJob.begin(app, book, cast)
        if (why != null) say(why)
    }

    val readFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { app.contentResolver.openInputStream(uri)?.use { it.reader().readText() } }
                    .getOrNull()
            }
            if (text.isNullOrBlank()) { say("这个文件读不出来"); return@launch }
            take(text)
        }
    }

    fun copyOut(body: String) {
        app.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("派角", body))
        say("复制好了")
    }

    val title = (book?.title ?: "派角").take(16).ifBlank { "cast" }
    val all = rowsOf(cast)
    val shown = all.take(20)
    /* 人数按人头算：组名本身是个角色时，他也是这一组里的人。 */
    val heads = all.sumOf { it.heads }
    val grpN = all.count { it.isGroup }

    /* 手机返回键：一层一层退，退到根才离开派角。 */
    BackHandler(enabled = !AiJob.open) {
        when {
            panel.isNotEmpty() -> panel = ""
            ruleEdit != null -> ruleEdit = null
            allOpen -> allOpen = false
            wordsOpen -> wordsOpen = false
            offOpen -> offOpen = false
            ledger -> ledger = false
            memberView != null -> memberView = null
            voiceEdit != null -> closeVoice()
            grouping -> grouping = false
            adding > 0 -> { adding = 0; hand = "" }
            personEdit != null -> personEdit = null
            else -> {
                if (dirty) onChanged()
                onBack()
            }
        }
    }

    /* 空音色的行实际用对白那副，能不能吃调门看的就是对白那副。 */
    val dialogCan = groups.flatMap { it.second }.firstOrNull { it.name == cast.dialog }?.let { tasty(it) } ?: false
    fun canStyleOf(name: String): Boolean {
        val v = voiceOf(cast, name).ifBlank { cast.dialog }
        val one = groups.flatMap { it.second }.firstOrNull { it.name == v }
        return if (one == null) dialogCan else tasty(one)
    }

    Box(
        Modifier.fillMaxSize().background(if (sheet) Color.Transparent else s.ground)
    ) {
        Column(
            Modifier.fillMaxSize()
                .then(if (sheet) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBtn(Icons.AutoMirrored.Filled.ArrowBack, "返回", {
                    if (dirty) onChanged()
                    onBack()
                }, size = 34.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    T("派角", size = 17, weight = FontWeight.Medium)
                    /* 书名后面挂作者。文件名里「作者：」之后那截已经拆走，这一行只写书名。 */
                    T(
                        book?.let {
                            it.title + if (it.author.isNotBlank()) "　作者：${it.author}" else ""
                        } ?: "所有书共用这一张",
                        size = 10, color = s.inkFaint, maxLines = 1,
                    )
                }
            }

            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 44.dp)
            ) {
                // ── 一、旁白和对白 ────────────────────────
                item { Head("旁白和对白") }
                item {
                    /* 书上没挑时，写全局那一副真正会用到的。都没有就空着，显示「没挑」。 */
                    PersonRow(
                        label = "旁白",
                        voice = cast.narrator,
                        onClick = { personEdit = 0 },
                        fallback = AutoCast.resolve(
                            pool, app.field.now.engines,
                            cast.narrator.ifBlank { app.field.now.narratorVoice }, dialog = false,
                        ),
                        custom = app.box.custom(),
                    )
                }
                item {
                    PersonRow(
                        label = "对白",
                        voice = cast.dialog,
                        onClick = { personEdit = 1 },
                        fallback = AutoCast.resolve(
                            pool, app.field.now.engines,
                            cast.dialog.ifBlank { app.field.now.defaultVoice }, dialog = true,
                        ),
                        custom = app.box.custom(),
                    )
                }

                // ── 二、角色 ──────────────────────────────
                item {
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(
                            if (heads == 0) "角色" else
                                "角色现有 $heads 人" + if (grpN > 0) "，一共有 $grpN 组。" else "。",
                            size = 12, color = s.inkDim,
                            modifier = Modifier.weight(1f), maxLines = 1,
                        )
                        /* 进度只有这一格跟着走。读一下版本号，别的行不跟着重画。 */
                        val tick = Counts.version.intValue
                        val tag = when (state) {
                            Counts.WORK -> String.format(
                                "第 %d%% · ",
                                Counts.pctOf(book?.id.orEmpty())
                            ) + (Counts.noteOf(book?.id.orEmpty()).ifBlank { "在数…" })
                            /* 失败时把原因写出来。「重数 ›」三个字看不出是没数成还是还没数。 */
                            Counts.FAIL -> Counts.noteOf(book?.id.orEmpty()).ifBlank { "没数成 · 点这里重数 ›" }
                            Counts.DONE -> "重数"
                            else -> "还没数"
                        }
                        T(
                            tag, size = 10,
                            color = if (state == Counts.WORK) s.inkFaint else s.flame,
                            modifier = Modifier.tap { if (book != null && state != Counts.WORK) count() },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                item {
                    Column(Modifier.fillMaxWidth()) {
                        shown.forEach { r ->
                            RoleRow(
                                title = r.title,
                                members = r.members,
                                lines = r.lines,
                                voiceShow = com.pagefold.reader.voice.Catalog.shown(r.voice, app.box.custom()),
                                tag = r.tag,
                                onClick = { voiceEdit = r.name },
                            )
                        }
                    }
                }
                /* 没认出是谁说的话，单占一行挂在名单末尾。 */
                if (unsureN > 0) {
                    item {
                        Row(
                            Modifier.fillMaxWidth()
                                .tap { unsureOpen = true }
                                .padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                T("没认出是谁说的", size = 13, color = s.inkDim, maxLines = 1)
                                Spacer(Modifier.height(2.dp))
                                T("点开可以一句一句指给人", size = 10, color = s.inkFaint, maxLines = 1)
                            }
                            Spacer(Modifier.width(10.dp))
                            T("$unsureN 句 ›", size = 11, color = s.flame)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
                    }
                }
                if (all.size > shown.size) {
                    item {
                        Row(
                            Modifier.fillMaxWidth()
                                .tap { find = ""; allOpen = true }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            T("还有 ${all.size - shown.size} 个", size = 10, color = s.inkFaint, modifier = Modifier.weight(1f))
                            T("全看 ›", size = 10, color = s.flame)
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Btn("添加角色", { adding = 1 }, BtnKind.PRIMARY, Modifier.weight(1f))
                        Btn(
                            "几个人并成一组",
                            { sel = emptySet(); groupName = ""; grouping = true },
                            BtnKind.GHOST,
                            Modifier.weight(1f),
                            enabled = all.isNotEmpty(),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    /* 这是这一页的主动作，所以单独占一整行。 */
                    val working = AiJob.step == AiJob.Step.RUN && AiJob.err == null && !AiJob.paused
                    /* 按钮叫「让 AI 排」，「怎么分配」是那张纸里面的标题。 */
                    Btn(
                        when {
                            working -> "正在排 · ${AiJob.done}/${AiJob.total} 批"
                            AiJob.fresh -> "看排好的"
                            else -> "让 AI 排"
                        },
                        { if (AiJob.alive || AiJob.fresh) AiJob.resume() else runAi() },
                        BtnKind.GHOST,
                        Modifier.fillMaxWidth(),
                        enabled = all.isNotEmpty() || AiJob.alive || AiJob.fresh,
                    )
                }

                /* 书里谁在说话，一章一屏。 */
                item {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth()
                            .tap { if (book != null) ledger = true }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        T("这本书里谁在说话", size = 12, color = if (book == null) s.inkFaint else s.inkDim,
                            modifier = Modifier.weight(1f))
                        T(if (book == null) "要进书里才看得到" else "逐章看 ›", size = 10,
                            color = if (book == null) s.inkFaint else s.flame)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            T("读的时候标出谁在说话", size = 12, color = s.inkDim)
                            Spacer(Modifier.height(2.dp))
                            T(
                                "每段对白前面挂一个名字签，点它就能改这一句归谁。",
                                size = 10, color = s.inkFaint,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Pill(cast.mark, { on -> save(cast.copy(mark = on), null) })
                    }
                }

                // ── 三、规则 ──────────────────────────────
                item { Head("规则") }
                item { MiniLabel("题材") }
                item {
                    Column(Modifier.fillMaxWidth()) {
                        Words.packs.chunked(3).forEach { row ->
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { p ->
                                    val hit = p.id in cast.packs
                                    Box(Modifier.weight(1f)) {
                                        PickChip(
                                            p.cn, hit,
                                            {
                                                val np = if (hit) cast.packs - p.id else cast.packs + p.id
                                                save(cast.copy(packs = np), null)
                                            },
                                            Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        val picked = cast.packs.mapNotNull { Words.packOf(it) }
                        val baseN = Words.verbs.size + Words.titles.size + Words.advs.size
                        val packN = picked.sumOf { it.verbs.size + it.titles.size + it.advs.size }
                        Row(
                            Modifier.fillMaxWidth()
                                .tap { wordsOpen = true }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            T(
                                "基础 $baseN 条" + if (packN > 0) " · 题材 $packN 条" else "",
                                size = 10, color = s.inkFaint, modifier = Modifier.weight(1f)
                            )
                            T("看词表 ›", size = 10, color = s.flame)
                        }
                    }
                }

                item { Spacer(Modifier.height(14.dp)); MiniLabel("剔掉的词") }
                item {
                    Row(
                        Modifier.fillMaxWidth()
                            .tap { offOpen = true }
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            T(
                                if (cast.off.isEmpty()) "还没有剔掉的词" else "剔掉 ${cast.off.size} 个",
                                size = 12,
                                color = if (cast.off.isEmpty()) s.inkFaint else s.inkDim,
                            )
                            Spacer(Modifier.height(2.dp))
                            T(
                                "点进去能把词捞回来，句子跟着回到那个人名下",
                                size = 10, color = s.inkFaint, maxLines = 1,
                            )
                        }
                        Text("看是谁 ›", fontSize = 11.sp, color = s.flame)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
                }

                item { Spacer(Modifier.height(14.dp)); MiniLabel("自己加") }
                items(cast.rules.size) { i ->
                    val r = cast.rules[i]
                    RuleRow(
                        rule = r,
                        bad = r.bad(),
                        same = i > 0 && cast.rules[i - 1].pattern == r.pattern,
                        voice = voiceOf(cast, r.character),
                        onClick = { ruleEdit = i },
                    )
                }
                item {
                    Spacer(Modifier.height(8.dp))
                    Btn("加一条", { ruleEdit = -1 }, BtnKind.GHOST, Modifier.fillMaxWidth())
                }

                // ── 四、导入导出 ──────────────────────────
                item {
                    Head("导入和导出")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Btn("导入", { panel = "import" }, BtnKind.PRIMARY, Modifier.weight(1f))
                        Btn("导出", { panel = "export" }, BtnKind.GHOST, Modifier.weight(1f))
                    }
                }
            }
        }

        // ── 纸 ────────────────────────────────────────────

        if (AiJob.open) AiSheet(chapters)
        if (offOpen) OffSheet(
            names = cast.off,
            onBack = { n ->
                val next = cast.copy(
                    off = cast.off.filter { it != n },
                    pool = if (cast.pool.any { it.name == n }) cast.pool
                    else cast.pool + CastName(n, 0, on = true),
                )
                save(next, "捞回了「$n」")
                val bid = book?.id.orEmpty()
                if (bid.isNotBlank()) app.revive(bid, n) { got ->
                    cast = loadCast(app, app.shelf.find(bid))
                    dirty = true
                    if (got > 0) onChanged()
                }
            },
            onClose = { offOpen = false },
        )

        personEdit?.let { i ->
            val v = if (i == 0) cast.narrator else cast.dialog
            val st = if (i == 0) cast.narratorStyle else cast.dialogStyle
            val can = if (v.isBlank()) dialogCan
            else groups.flatMap { it.second }.firstOrNull { it.name == v }?.let { tasty(it) } ?: false
            /* 本书没挑时把全局那一副摆进纸里，纸里才有选中。 */
            val shown = if (v.isNotBlank()) v else AutoCast.resolve(
                pool, app.field.now.engines,
                if (i == 0) app.field.now.narratorVoice else app.field.now.defaultVoice,
                dialog = i != 0,
            )
            PersonSheet(
                what = if (i == 0) "旁白" else "对白",
                voice = shown,
                style = st,
                groups = groups,
                canStyle = can,
                onVoice = {
                    val nxt = if (i == 0) cast.copy(narrator = it) else cast.copy(dialog = it)
                    save(nxt, null)
                },
                onStyle = {
                    val nxt = if (i == 0) cast.copy(narratorStyle = it) else cast.copy(dialogStyle = it)
                    save(nxt, null)
                },
                onClose = { personEdit = null },
            )
        }

        if (adding > 0) {
            AddSheet(
                step = adding,
                hand = hand,
                onHand = { hand = it },
                onStep = { adding = it },
                onClose = { adding = 0; hand = "" },
                onOne = { raw ->
                    val ways = splitWays(raw)
                    if (ways.isEmpty()) {
                        say("先写个名字")
                    } else {
                        val name = ways.first()
                        val alt = ways.drop(1)
                        val pool = if (cast.pool.any { it.name == name }) {
                            cast.pool.map { if (it.name == name) it.copy(on = true, alt = alt) else it }
                        } else cast.pool + CastName(name, 0, on = true, alt = alt)
                        val roles = if (cast.roles.any { it.name == name }) {
                            cast.roles.map { if (it.name == name) it.copy(alt = alt) else it }
                        } else cast.roles + CastRole(name, alt = alt)
                        /* 手工加回来的人要从 off 里摘掉 —— 删人时写进去的那一条还在的话，重扫一遍他又被滤掉，界面上就是「加了但没反应」。 */
                        val off = cast.off.filter { it != name }
                        save(cast.copy(pool = pool, roles = roles, off = off), "加上了「$name」")
                        hand = ""
                        adding = 0
                        /* 手写进来的人，句数是 0 —— 那不叫「他没说过话」，那叫「还没数过」。 */
                        val bid = book?.id.orEmpty()
                        if (bid.isNotBlank()) app.revive(bid, name) { n ->
                            if (n > 0) {
                                cast = loadCast(app, app.shelf.find(bid))
                                dirty = true
                            }
                        }
                    }
                },
                onMany = { raw ->
                    val names = splitMany(raw)
                    if (names.isEmpty()) {
                        say("先写几个名字")
                    } else {
                        var pool = cast.pool
                        var roles = cast.roles
                        names.forEach { n ->
                            if (pool.none { it.name == n }) pool = pool + CastName(n, 0, on = true)
                            else pool = pool.map { if (it.name == n) it.copy(on = true) else it }
                            if (roles.none { it.name == n }) roles = roles + CastRole(n)
                        }
                        /* 手工加回来的人要从 off 里摘掉，否则重扫又被滤掉。 */
                        val off = cast.off.filter { it !in names }
                        save(cast.copy(pool = pool, roles = roles, off = off), "加上了 ${names.size} 个")
                        hand = ""
                        adding = 0
                        val bid = book?.id.orEmpty()
                        if (bid.isNotBlank()) app.revive(bid, names) { got ->
                            if (got > 0) {
                                cast = loadCast(app, app.shelf.find(bid))
                                dirty = true
                            }
                        }
                    }
                },
            )
        }

        // 并成一组
        if (grouping) {
            GroupSheet(
                rows = all,
                sel = sel,
                groupName = groupName,
                onName = { groupName = it },
                onToggle = { n -> sel = if (n in sel) sel - n else sel + n },
                onClose = { grouping = false },
                onOk = {
                    /* 挑中的要是已经并好的组，带过来的是它里面的人，不是组名。 */
                    val members = all.filter { it.name in sel }
                        .flatMap { r -> if (r.isGroup) r.members else listOf(r.name) }
                        .distinct()
                    when {
                        members.isEmpty() -> say("先挑两个人")
                        members.size == 1 -> say("一个人成不了组")
                        else -> {
                            /* 组名只影响显示。同名往后挂个数，别的什么都不动。 */
                            val used = cast.roles.filter { it.isGroup }.map { it.title() }
                            val label = freeLabel(groupName.trim().take(12), used)
                            /* 键另起一个：它要是跟组员撞了，那个人就会被当成组名滤掉。 */
                            val taken = cast.roles.map { it.name } +
                                cast.pool.map { it.name } + members
                            val key = freeLabel(label, taken)
                            val first = cast.roles.firstOrNull { it.name in members }
                            val keep = cast.roles
                                .filter { it.name !in members }
                                .map { r -> r.copy(members = r.members.filter { it !in members }) }
                                .filter { !it.isGroup || it.members.size > 1 }
                            val group = CastRole(
                                name = key,
                                voice = first?.voice.orEmpty(),
                                style = first?.style.orEmpty(),
                                members = members,
                                label = label,
                            )
                            save(cast.copy(roles = keep + group), "并成了「$label」")
                            groupName = ""
                            grouping = false
                        }
                    }
                },
            )
        }

        /* 点一行换音色；想看他都说了什么，走右边那一格进句库。 */
        voiceEdit?.let { name ->
            val cur = voiceOf(cast, name)
            val members = membersOf(cast, name)
            val title = cast.roles.firstOrNull { it.name == name }?.title().orEmpty().ifBlank { name }
            if (members.size < 2) PersonSheet2(
                name = name,
                voice = cur,
                style = cast.styleOf(name),
                members = emptyList(),
                groups = groups,
                canStyle = canStyleOf(name),
                app = app,
                bookId = book?.id.orEmpty(),
                pins = cast.pins,
                roles = all.map { it.name },
                chapters = chapters,
                onJump = onJump,
                onVoice = { v ->
                    /* 名单里点进来的那个人，角色表里可能还没有他 —— 那就补一条，别把点的那一下吞掉。 */
                    save(cast.with(CastRole(name, v, cast.styleOf(name), waysOf(cast, name).drop(1))), null)
                },
                onStyle = { st ->
                    save(cast.with(CastRole(name, voiceOf(cast, name), st, waysOf(cast, name).drop(1))), null)
                },
                onPin = { qs, who ->
                    val add = qs.map { q ->
                        com.pagefold.reader.book.Pin(q.ch, q.at, who, q.text)
                    }
                    val keep = cast.pins.filterNot { p ->
                        qs.any { it.ch == p.ch && it.at == p.at }
                    }
                    save(cast.copy(pins = keep + add), "转过去 ${qs.size} 句")
                },
                onDelete = {
                    dropFromPool(name)
                    closeVoice()
                },
                onClose = { closeVoice() },
            ) else VoiceSheet(
                name = name,
                title = title,
                voice = cur,
                style = cast.styleOf(name),
                members = members,
                groups = groups,
                canStyle = canStyleOf(name),
                /* 改组名。只动显示，人不跟着变，句子也不跟着动。 */
                onRename = { nn ->
                    val used = cast.roles.filter { it.isGroup && it.name != name }.map { it.title() }
                    val v = freeLabel(nn.trim().take(12), used)
                    val roles = cast.roles.map { if (it.name == name) it.copy(label = v) else it }
                    save(cast.copy(roles = roles), "改成了「$v」")
                },
                pool = all.filter { r -> !r.isGroup && r.name != name && r.name !in members },
                onAdd = { m ->
                    val roles = cast.roles.map { if (it.name == name) it.copy(members = (members + m).distinct()) else it }
                    save(cast.copy(roles = roles), "把「$m」并了进来")
                },
                onMember = { m -> memberView = m },
                onVoice = { v ->
                    save(cast.copy(roles = cast.roles.map {
                        if (it.name == name) it.copy(voice = v) else it
                    }), null)
                },
                onStyle = { st ->
                    save(cast.copy(roles = cast.roles.map {
                        if (it.name == name) it.copy(style = st) else it
                    }), null)
                },
                onRemove = { m ->
                    val rest = members.filter { it != m }
                    val roles = if (rest.size > 1) {
                        cast.roles.map { if (it.name == name) it.copy(members = rest) else it }
                    } else {
                        /* 只剩一个人就不成组：他单占一行，音色还是这一副。 */
                        cast.roles.filter { it.name != name } +
                            CastRole(rest[0], cur, cast.styleOf(name))
                    }
                    save(cast.copy(roles = roles), "拿出了「$m」")
                    if (rest.size < 2) closeVoice()
                },
                onDissolve = {
                    val back = members.distinct()
                    val keep = cast.roles.filter { it.name != name } + back.map { CastRole(it) }
                    save(cast.copy(roles = keep), "散开了 ${back.size} 个")
                    closeVoice()
                },
                onDelete = {
                    val roles = cast.roles.filter { it.name != name }
                    save(cast.copy(roles = roles), "删掉了「$title」")
                    closeVoice()
                    members.forEach { dropFromPool(it, quiet = true) }
                },
                onClose = { closeVoice() },
            )
        }

        /* 组里点一个人：看的是他自己的句子，不是整组的。 */
        memberView?.let { m ->
            val g = all.firstOrNull { m in it.members }
            PersonSheet2(
                name = m,
                voice = g?.voice.orEmpty(),
                style = "",
                members = emptyList(),
                groups = groups,
                canStyle = false,
                app = app,
                bookId = book?.id.orEmpty(),
                pins = cast.pins,
                roles = all.map { it.name },
                chapters = chapters,
                onJump = onJump,
                onVoice = {},
                onStyle = {},
                onPin = { qs, who ->
                    val add = qs.map { q -> com.pagefold.reader.book.Pin(q.ch, q.at, who, q.text) }
                    val keep = cast.pins.filterNot { p -> qs.any { it.ch == p.ch && it.at == p.at } }
                    save(cast.copy(pins = keep + add), "转过去 ${qs.size} 句")
                },
                onDelete = {
                    /* 移出这一组：他自己出来单占一行。 */
                    val roles = cast.roles.flatMap { r ->
                        if (m !in r.members) listOf(r)
                        else {
                            val rest = r.members.filter { it != m }
                            when {
                                rest.size > 1 -> listOf(r.copy(members = rest))
                                rest.size == 1 -> listOf(CastRole(rest[0], r.voice, r.style))
                                else -> emptyList()
                            }
                        }
                    }
                    save(cast.copy(roles = roles), "把「$m」拿了出来")
                    memberView = null
                },
                onClose = { memberView = null },
                title = m,
                deleteText = "移出这一组",
                confirmTitle = "把「$m」拿出来？",
                canPick = false,
            )
        }

        if (ledger && book != null) {
            LedgerSheet(
                app = app,
                bookId = book.id,
                chapters = chapters,
                /* 一开就停在用户正在读的那一章。 */
                startCh = app.shelf.find(book.id)?.chapterIndex ?: 0,
                body = { i -> app.shelf.readChapter(book.id, i) },
                pins = cast.pins,
                roles = rowsOf(cast).map { it.name },
                onPin = { ch, at, who ->
                    val text = runCatching {
                        app.shelf.read(book.id).orEmpty()
                    }.getOrNull().orEmpty()
                    val chs = chapters
                    val c = chs.getOrNull(ch)
                    val body = if (c != null && text.isNotBlank()) {
                        text.substring(c.start.coerceIn(0, text.length), c.end.coerceIn(0, text.length))
                    } else ""
                    val e = if (at >= 0 && at < body.length) {
                        var k = at
                        while (k < body.length && body[k] != QUOT_END_1 && body[k] != QUOT_END_2 && body[k] != NL) k++
                        body.substring(at.coerceIn(0, body.length), k).take(120)
                    } else ""
                    val keep = cast.pins.filterNot { it.ch == ch && it.at == at }
                    save(cast.copy(pins = keep + com.pagefold.reader.book.Pin(ch, at, who, e)), null)
                },
                onJump = onJump,
                onClose = { ledger = false },
            )
        }

        if (unsureOpen && book != null) {
            /* 全书正文读一次，前文按偏移现切，切完就丢，不存。 */
            var bookText by remember(book.id) { mutableStateOf("") }
            LaunchedEffect(book.id, unsureOpen) {
                if (unsureOpen && bookText.isEmpty()) {
                    bookText = withContext(Dispatchers.IO) {
                        runCatching { app.shelf.read(book.id) }.getOrNull().orEmpty()
                    }
                }
            }
            UnsureSheet(
                rows = remember(book.id, cast.pins, com.pagefold.reader.book.Lines.tick.intValue) {
                    com.pagefold.reader.book.Lines.byChapter(
                        app, book.id, com.pagefold.reader.book.Lines.UNSURE, cast.pins,
                    ).values.flatten()
                },
                names = all.map { it.name },
                text = bookText,
                titleOf = { c -> chName(chapters, c, 24) },
                absOf = { q -> (chapters.getOrNull(q.ch)?.start ?: 0) + q.at },
                onAssign = { q, who ->
                    val pins = cast.pins.filterNot { it.ch == q.ch && it.at == q.at } +
                        com.pagefold.reader.book.Pin(q.ch, q.at, who, q.text)
                    save(cast.copy(pins = pins), "这一句划给「$who」")
                },
                onSee = { q ->
                    /* 翻到书里那一段，先打开「读的时候标出谁在说话」，再读回一次对齐旧快照。 */
                    if (!cast.mark) save(cast.copy(mark = true), null)
                    unsureOpen = false
                    if (onJump != null) {
                        onChanged()
                        onJump(q.ch, q.at)
                    } else msg = "到阅读页翻到「" + chName(chapters, q.ch, 24) + "」"
                },
                onClose = {
                    unsureOpen = false
                    /* 划完可能全划完了，重数一遍句数，让名单上的数跟上。 */
                    if (book != null) onChanged()
                },
            )
        }

        if (allOpen) {
            AllSheet(
                rows = all,
                find = find,
                onFind = { find = it },
                /* 先收名单再开纸，两层同时开着会有两个返回键。 */
                onClick = { n -> fromAll = true; allOpen = false; voiceEdit = n },
                onClose = { allOpen = false },
                state = allList,
                custom = app.box.custom(),
            )
        }

        ruleEdit?.let { i ->
            val isNew = i < 0
            val r = if (isNew) null else cast.rules.getOrNull(i)
            RuleSheet(
                rule = r,
                ways = { name -> (listOf(name) + membersOf(cast, name)).filter { it.isNotBlank() } },
                // 派给谁：整张表都列，不要求先配音色。
                names = rowsOf(cast).map { it.name },
                onClose = { ruleEdit = null },
                onDelete = if (isNew) null else ({
                    save(cast.copy(rules = cast.rules.filterIndexed { j, _ -> j != i }), "删掉一条")
                    ruleEdit = null
                }),
                onOk = { who, pat ->
                    val list = cast.rules.toMutableList()
                    val fresh = CastRule(who, pat.trim(), afterDialog = false, enabled = true)
                    if (isNew) list.add(fresh) else list[i] = fresh
                    var roles = cast.roles
                    if (roles.none { it.name == who }) roles = roles + CastRole(who)
                    save(cast.copy(rules = list, roles = roles), if (isNew) "加了一条" else "改好了")
                    ruleEdit = null
                },
            )
        }

        if (wordsOpen) {
            WordsSheet(
                packs = cast.packs,
                off = cast.off,
                onToggle = { w ->
                    val no = cast.off
                    save(cast.copy(off = if (w in no) no - w else no + w), null)
                },
                onClose = { wordsOpen = false },
            )
        }

        if (panel == "import") {
            Sheet("导入", { panel = "" }) {
                Text(
                    "一行一组：括号里写这一组的人，括号后面写这一组用的音色。\n" +
                        "　　旁白 小红\n" +
                        "　　对白 小明\n" +
                        "　　（小刚）小明\n" +
                        "　　（小美 小丽）女声\n" +
                        "　　也可以直接粘这里导出的 .cast。规则不从文件里读。",
                    fontSize = 10.sp, lineHeight = 17.sp, color = s.inkFaint,
                )
                Spacer(Modifier.height(12.dp))
                Btn("挑一个文件", { readFile.launch(arrayOf("*/*")) }, BtnKind.PRIMARY, Modifier.fillMaxWidth())
Spacer(Modifier.height(8.dp))
Btn("从剪贴板读", {
val cm = app.getSystemService(ClipboardManager::class.java)
val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }
?.getItemAt(0)?.coerceToText(app)?.toString().orEmpty()
take(text)
}, BtnKind.GHOST, Modifier.fillMaxWidth())
Spacer(Modifier.height(8.dp))
Btn("粘一段文本", { paste = ""; panel = "paste" }, BtnKind.GHOST, Modifier.fillMaxWidth())
}
}

if (panel == "export") {
Sheet("导出", { panel = "" }) {
T("整套带走的只有 .cast：旁白、角色、叫法、题材、规则、名单都在里面。", size = 10, color = s.inkFaint)
Spacer(Modifier.height(12.dp))
Btn("存成 .cast", {
outBody = RuleCodec.toJson(cast)
writeFile.launch("$title.cast")
}, BtnKind.PRIMARY, Modifier.fillMaxWidth())
Spacer(Modifier.height(8.dp))
Btn("存成文本 .txt", {
outBody = RuleCodec.toGroups(cast, book?.title.orEmpty())
writeFile.launch("$title.txt")
}, BtnKind.GHOST, Modifier.fillMaxWidth())
Spacer(Modifier.height(8.dp))
Btn("复制到剪贴板", { copyOut(RuleCodec.toJson(cast)) }, BtnKind.GHOST, Modifier.fillMaxWidth())
Spacer(Modifier.height(12.dp))
Text(
"文本是一行一组，手改方便，也能直接导回来：\n" +
"　　（小红 小明 小刚）少年音\n" +
"规则不进文本 —— 规则是这本书里的兜底，换个地方就用不上了。",
fontSize = 10.sp, lineHeight = 17.sp, color = s.inkFaint,
)
}
}

if (panel == "paste") {
Sheet("粘一段", { panel = "import" }) {
T("一行一组：（人 人）音色。以 # 开头的行不算。", size = 10, color = s.inkFaint)
Spacer(Modifier.height(8.dp))
Box(
Modifier.fillMaxWidth().height(240.dp)
.clip(RoundedCornerShape(9.dp)).background(s.panelSink)
.padding(12.dp)
) {
if (paste.isEmpty()) {
Text(
"旁白 小红\n对白 小明\n（小红 小刚）小明\n（小美 小丽）女声",
fontSize = 11.sp, lineHeight = 18.sp, color = s.inkFaint,
)
}
BasicTextField(
value = paste,
onValueChange = { paste = it },
textStyle = TextStyle(fontSize = 11.sp, color = s.ink, fontFamily = s.numFont),
cursorBrush = SolidColor(s.flame),
modifier = Modifier.fillMaxSize(),
)
}
Spacer(Modifier.height(12.dp))
Btn("读这一段", { take(paste) }, BtnKind.PRIMARY, Modifier.fillMaxWidth())
}
}

msg?.let {
LaunchedEffect(it) { kotlinx.coroutines.delay(2600); msg = null }
Box(Modifier.padding(bottom = 34.dp).align(Alignment.BottomCenter)) {
Box(
Modifier.background(s.ink.copy(alpha = 0.92f), RoundedCornerShape(10.dp))
.padding(horizontal = 14.dp, vertical = 9.dp)
) { T(it, size = 11, color = s.ground) }
}
}
}
}

// ── 取 ─────────────────────────────────────────────

/** 角色列表上的一行。组占一行，组里的人不另占。 */
internal data class CastRow(
    /** 这一行的键。单人就是人名，组是组的名字。 */
    val name: String,
    /** 界面上写的名字。 */
    val title: String,
    /** 组里的人，含 [name] 本人。空 = 单人。 */
    val members: List<String> = emptyList(),
    val lines: Int,
    val voice: String,
    /** 类别名（「秦·谋士」这种）。只用来标注。 */
    val tag: String = "",
) {
    val isGroup: Boolean get() = members.size > 1

    /** 这一行算几个人。 */
    val heads: Int get() = if (isGroup) members.size else 1
}

/** 列表从哪儿来。名单和角色表都要看：别处生成的配置只有角色表。 */
internal fun rowsOf(cast: CastBook): List<CastRow> {
    /* 单句改派也要算进句数。名单里那个数（pool.lines）是「数人」那一遍扫出来的。 */
    val pinN = HashMap<String, Int>(16)
    cast.pins.forEach { p -> if (p.who.isNotBlank()) pinN[p.who] = (pinN[p.who] ?: 0) + 1 }
    val lines = cast.pool.associate { it.name to it.lines }
    val total = { n: String -> (lines[n] ?: 0) + (pinN[n] ?: 0) }

    val out = ArrayList<CastRow>(cast.roles.size + 8)
    /* 占过位置的名字：组员、组名、别名都只出现一次。 */
    val taken = HashSet<String>(cast.roles.size * 4)
    /* 组排在最前：一组是一群人共用一副音色。 */
    cast.roles.filter { it.isGroup }.forEach { r ->
        val who = r.members.distinct()
        out += CastRow(r.name, r.title(), who, who.sumOf { total(it) }, r.voice, r.tag)
        taken += who
        taken += r.name
    }
    cast.roles.filter { !it.isGroup }.forEach { r ->
        if (!taken.add(r.name)) return@forEach
        out += CastRow(r.name, r.title(), emptyList(), total(r.name), r.voice, r.tag)
        r.alt.forEach { taken += it }
    }
    cast.pool.forEach { p ->
        if (!p.on || p.name in taken) return@forEach
        taken += p.name
        out += CastRow(p.name, p.name, emptyList(), total(p.name), "")
    }
    /* 只被单句改派提到、名单和角色表里都没有的名字，也要占一行。 */
    pinN.forEach { (n, _) ->
        if (n in taken) return@forEach
        taken += n
        out += CastRow(n, n, emptyList(), total(n), "")
    }
    return out.sortedWith(
        compareByDescending<CastRow> { it.isGroup }.thenByDescending { it.lines }
    )
}

/** 这个名字是不是一个人（不是组的标签）。 */
internal fun isPerson(cast: CastBook, name: String): Boolean = cast.isPerson(name)

private fun voiceOf(cast: CastBook, name: String): String =
    cast.roles.firstOrNull { it.name == name }?.voice.orEmpty()

/** 这一组里的人。不是组就是空表。 */
private fun membersOf(cast: CastBook, name: String): List<String> =
    cast.roles.firstOrNull { it.name == name && it.isGroup }?.members.orEmpty()

/** 这个名字在认人时能对上哪几个叫法：正名 + 别名。 */
private fun waysOf(cast: CastBook, name: String): List<String> =
    (listOf(name) + (cast.roles.firstOrNull { it.name == name }?.alt ?: emptyList()))
        .filter { it.isNotBlank() }.distinct()

/** 这副音色能不能接调门。自建、克隆、系统那几副接不了，接不了就不摆这一块。 */
private fun tasty(v: Voice): Boolean = v.engine == "mimo" && v.kind == "preset"

/** 「邮差小陈 / 小陈」这种写法拆成几个叫法。 */
private fun splitWays(raw: String): List<String> =
    raw.split(' ', '\u3000', '、', '/', '／', ',', '，', '|', '｜')
        .map { it.trim() }.filter { it.isNotBlank() }.distinct()

/** 一次加一批：换行、顿号、逗号、空格、斜杠都算分隔，括号当装饰去掉。 */
private fun splitMany(raw: String): List<String> {
    val body = raw.map { c ->
        if (c in "（）()【】[]「」『』<>《》") ' ' else c
    }.joinToString("")
    return body.split('\n', '\r', ' ', '\u3000', '、', ',', '，', '/', '／', '|', '｜', ';', '；')
        .map { it.trim() }.filter { it.isNotBlank() }.distinct()
}

@Composable
internal fun Head(title: String) {
    val s = LocalSkin.current
    Spacer(Modifier.height(22.dp))
    T(title, size = 12, color = s.inkDim)
    Spacer(Modifier.height(4.dp))
}

@Composable
internal fun MiniLabel(text: String) {
    val s = LocalSkin.current
    T(text, size = 11, color = s.inkDim)
    Spacer(Modifier.height(7.dp))
}

/** 一个已勾上的角色：名字、句数、音色。组的话多一行组里的人。 */
@Composable
private fun RoleRow(
    title: String,
    /** 组里的人。单人空表。 */
    members: List<String>,
    lines: Int,
    /** 这一行显示的音色名。改过名的这里已经是新名。 */
    voiceShow: String,
    tag: String,
    onClick: () -> Unit,
) {
    val s = LocalSkin.current
    Row(
        Modifier.fillMaxWidth()
            .tap { onClick() }
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(title, size = 14, maxLines = 1)
                if (lines > 0) {
                    Spacer(Modifier.width(7.dp))
                    T("$lines 句", size = 9, color = s.inkFaint)
                }
                if (tag.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    T(tag, size = 9, color = s.inkFaint.copy(alpha = 0.8f), maxLines = 1)
                }
            }
            if (members.size > 1) {
                Spacer(Modifier.height(2.dp))
                T("${members.size} 个人，一个音色", size = 9, color = s.inkFaint, maxLines = 1)
            }
        }
        T(voiceShow.ifBlank { "对白那副" }, size = 11, color = if (voiceShow.isBlank()) s.inkFaint else s.flame)
        Spacer(Modifier.width(5.dp))
        T("›", size = 13, color = s.inkFaint)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.06f)))
}

/** 一条规则：派给谁、认什么、对上用哪副。 */
@Composable
private fun RuleRow(
    rule: CastRule,
    bad: Boolean,
    same: Boolean,
    voice: String,
    onClick: () -> Unit,
) {
    val s = LocalSkin.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .tap { onClick() }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.width(2.dp).height(30.dp)
                    .background(if (bad) s.bad else s.flame.copy(alpha = 0.55f))
            )
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(rule.character.ifBlank { "没派给谁" }, size = 14, color = if (bad) s.bad else s.ink)
                    if (bad) {
                        Spacer(Modifier.width(6.dp))
                        T("写坏了", size = 9, color = s.bad)
                    }
                }
                Spacer(Modifier.height(3.dp))
                T(
                    "对上就用「" + voice.ifBlank { "对白那副" } + "」",
                    size = 10, color = s.inkFaint, maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (bad) rule.pattern.ifBlank { "空" } else summarize(rule.pattern),
                    fontSize = 9.sp, lineHeight = 14.sp,
                    color = if (bad) s.bad else s.inkFaint.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (same) {
                    Spacer(Modifier.height(2.dp))
                    T("跟上面那条一样，永远轮不到它", size = 9, color = s.warn)
                }
            }
            Spacer(Modifier.width(8.dp))
            T("改", size = 11, color = s.inkFaint)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.06f)))
    }
}

/** 一条正则翻成人话。太长的不摊开，只说它在干什么。 */
private fun summarize(pat: String): String {
    val p = pat.trim()
    if (p.isEmpty()) return "空"
    val names = Regex("[\\u4e00-\\u9fa5]{2,3}").findAll(p).map { it.value }.distinct().count()
    return when {
        names >= 6 -> "按名字表认人，表里 $names 个名字"
        p.length <= 26 -> p
        else -> p.take(24) + "…"
    }
}

// ── 纸 ────────────────────────────────────────────

@Composable
internal fun Sheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    /* 全项目就这一个「纸」的入口，底下是 [Paper]。 */
    Paper(title = title, onClose = onClose, maxFraction = 0.86f) { content() }
}

/** 旁白 / 对白的一行：名字 + 现在用的音色。 */
@Composable
private fun PersonRow(
    label: String,
    voice: String,
    onClick: () -> Unit,
    fallback: String = "",
    /** 用户自己那几副，改名要它才查得到现在显示成什么。 */
    custom: List<Voice> = emptyList(),
) {
    val s = LocalSkin.current
    /* 这本书自己没挑时用全局那一副。阅读页那张纸显示的也是全局的，两边得是同一个答案。 */
    val raw = voice.ifBlank { fallback }
    val show = com.pagefold.reader.voice.Catalog.shown(raw, custom).ifBlank { raw }
    Row(
        Modifier.fillMaxWidth()
            .tap { onClick() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        T(label, size = 14, modifier = Modifier.weight(1f))
        T(
            show.ifBlank { "没挑" },
            size = 12,
            color = if (show.isBlank()) s.inkFaint else s.flame,
        )
        Spacer(Modifier.width(6.dp))
        T("›", size = 14, color = s.inkFaint)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.06f)))
}

/** 一个「勾」。勾上是什么、没勾是什么，都写在字里。 */
@Composable
private fun Tick(on: Boolean, yes: String, no: String) {
    val s = LocalSkin.current
    Row(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (on) s.flameGhost else Color.Transparent)
            .border(
                1.dp,
                if (on) s.flame.copy(alpha = 0.45f) else s.hair,
                RoundedCornerShape(7.dp),
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        /* 勾格里要看得见那个勾，实心方块读起来像色块。 */
        Box(
            Modifier.width(13.dp).height(13.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (on) s.flame else Color.Transparent)
                .border(
                    1.dp,
                    if (on) Color.Transparent else s.inkFaint.copy(alpha = 0.7f),
                    RoundedCornerShape(3.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (on) {
                Text("✓", fontSize = 9.sp, color = s.onFlame, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(5.dp))
        T(if (on) yes else no, size = 10, color = if (on) s.flame else s.inkFaint, maxLines = 1)
    }
}

/** 旁白 / 对白那张纸。点一下就存，纸不关。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonSheet(
    what: String,
    voice: String,
    style: String,
    groups: List<Pair<String, List<Voice>>>,
    canStyle: Boolean,
    onVoice: (String) -> Unit,
    onStyle: (String) -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    var v by remember { mutableStateOf(voice) }
    var st by remember { mutableStateOf(style) }

    Sheet("改「$what」", onClose) {
        Lab("音色")
        if (groups.isEmpty()) {
            T("一副都没开。去定音里开一路声源，这里才有得挑。", size = 11, color = s.inkFaint)
            Spacer(Modifier.height(8.dp))
        } else {
            VoicePick(groups, picked = v) { pick -> v = pick.name; onVoice(pick.name) }
        }

        if (canStyle) {
            Spacer(Modifier.height(4.dp))
            Lab("调门")
            var write by remember { mutableStateOf(st.isNotBlank() && st !in STYLE_WORDS) }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                STYLE_WORDS.forEach { w ->
                    PickChip(w, st == w, { st = if (st == w) "" else w; write = false; onStyle(st) })
                }
                PickChip("自己写", write, {
                    write = true
                    if (st in STYLE_WORDS) st = ""
                    onStyle(st)
                })
            }
            if (write) {
                Spacer(Modifier.height(8.dp))
                Field(st, "比如 低沉、急促、带笑", 0) { st = it.take(40); onStyle(st) }
            }
        }
        if (canStyle) {
            Spacer(Modifier.height(4.dp))
            T("点一下当场生效，纸不用关。", size = 10, color = s.inkFaint)
        }
    }
}

/** 调门的常用写法。填什么都行，这只是省得每次手打。 */
/* 引号的右半边和换行。直接写字符在 Kotlin 里容易被当成引号本身，收成常量。 */
internal const val QUOT_END_1 = '\u300D'
internal const val QUOT_END_2 = '\u201D'
internal const val NL = '\n'

internal val STYLE_WORDS = listOf(
    "平静", "温和", "严肃", "激昂", "低沉", "讲述",
    "慵懒", "轻快", "清冷", "急促", "耳语", "带笑",
)

/** 添加角色。两级：先问加一个还是一批。 */
@Composable
private fun AddSheet(
    step: Int,
    hand: String,
    onHand: (String) -> Unit,
    onStep: (Int) -> Unit,
    onClose: () -> Unit,
    onOne: (String) -> Unit,
    onMany: (String) -> Unit,
) {
    val s = LocalSkin.current
    when (step) {
        1 -> Sheet("添加角色", onClose) {
            Btn("加一个人", { onStep(2) }, BtnKind.PRIMARY, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Btn("加一批人", { onStep(3) }, BtnKind.GHOST, Modifier.fillMaxWidth())
        }
        2 -> Sheet("加一个人", onClose) {
            Field(hand, "名字", 0) { onHand(it) }
            Spacer(Modifier.height(12.dp))
            Btn("加进来", { onOne(hand) }, BtnKind.PRIMARY, Modifier.fillMaxWidth(), enabled = hand.isNotBlank())
        }
        else -> Sheet("加一批人", onClose) {
            Field(hand, "小张、小红、小粉、小蓝、小绿", 150) { onHand(it) }
            Spacer(Modifier.height(12.dp))
            Btn("都加进来", { onMany(hand) }, BtnKind.PRIMARY, Modifier.fillMaxWidth(), enabled = hand.isNotBlank())
        }
    }
}

/** 把几个人并成一组。一群人共用一副音色是常见的事。 */
@Composable
private fun GroupSheet(
    rows: List<CastRow>,
    sel: Set<String>,
    groupName: String,
    onName: (String) -> Unit,
    onToggle: (String) -> Unit,
    onClose: () -> Unit,
    onOk: () -> Unit,
) {
    val s = LocalSkin.current
    /* 挑中的行里已经有组时，算的是人头，不是行数。 */
    val heads = rows.filter { it.name in sel }.sumOf { it.heads }
    /* 最后一个勾中的行。一个都没勾是 -1，操作就摆在列表末尾。 */
    val lastSel = rows.indexOfLast { it.name in sel }

    /* 组名、人头、并成一组。勾到哪儿就跟着摆到哪儿，不用一路滑到底。 */
    val ops: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            Lab("组名")
            Field(groupName, GROUP_DEFAULT, 0) { onName(it.take(12)) }
            Spacer(Modifier.height(10.dp))
            T(
                if (heads == 0) "还没挑人" else "一共 $heads 个人",
                size = 11,
                color = if (heads == 0) s.inkFaint else s.flame,
            )
            Spacer(Modifier.height(16.dp))
            Btn("并成一组", onOk, BtnKind.PRIMARY, Modifier.fillMaxWidth(), enabled = heads > 1)
        }
    }

    Sheet("并成一组", onClose) {
        Lab("挑人")
        Column(Modifier.fillMaxWidth()) {
            rows.forEachIndexed { i, r ->
                val hit = r.name in sel
                Row(
                    Modifier.fillMaxWidth()
                        .tap { onToggle(r.name) }
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(16.dp).clip(RoundedCornerShape(4.dp))
                            .background(if (hit) s.flame else Color.Transparent)
                            .border(1.dp, if (hit) s.flame else s.hairSoft, RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hit) Text("✓", fontSize = 10.sp, color = s.onFlame)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        T(r.title, size = 13, color = if (hit) s.ink else s.inkDim, maxLines = 1)
                        if (r.isGroup) {
                            T(
                                "这一组 ${r.heads} 个人：" + r.members.take(4).joinToString("、") +
                                    if (r.members.size > 4) "…" else "",
                                size = 9, color = s.inkFaint, maxLines = 1,
                            )
                        }
                    }
                    if (r.lines > 0) T("${r.lines} 句", size = 9, color = s.inkFaint)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(s.hairSoft))
                if (i == lastSel) ops()
            }
        }
        if (lastSel < 0) ops()
    }
}

/**
 * 一个组：组名、这一组用哪副音色、里头有谁。
 *
 * @param name    组在角色表里的键。它不是人名，也不拿来认人
 * @param title   界面上写的组名
 * @param onRename 改组名。只动显示，不动人也不动句子
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceSheet(
    name: String,
    title: String,
    voice: String,
    style: String,
    members: List<String>,
    groups: List<Pair<String, List<Voice>>>,
    canStyle: Boolean,
    onRename: (String) -> Unit,
    onVoice: (String) -> Unit,
    onStyle: (String) -> Unit,
    onAdd: (String) -> Unit,
    onMember: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDissolve: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    pool: List<CastRow> = emptyList(),
) {
    val s = LocalSkin.current
    var v by remember(name) { mutableStateOf(voice) }
    var st by remember(name) { mutableStateOf(style) }
    var nn by remember(name) { mutableStateOf(title) }
    var sure by remember(name) { mutableStateOf(false) }
    /* 音色清单点开才摊。进来先看见的是这一组现在用哪一副。 */
    var open by remember(name) { mutableStateOf(false) }

    Paper(
        title = title,
        sub = "${members.size} 个人，一个音色",
        onClose = onClose,
        maxFraction = 0.86f,
    ) {
        Lab("组名")
        Field(nn, GROUP_DEFAULT, 0) { nn = it.take(12) }
        if (nn.trim().isNotEmpty() && nn.trim() != title) {
            Spacer(Modifier.height(8.dp))
            Btn("改成「${nn.trim()}」", { onRename(nn) }, BtnKind.GHOST, Modifier.fillMaxWidth())
        }

        Spacer(Modifier.height(14.dp))
        Lab("用的音色")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            T(
                v.ifBlank { "跟对白那一副" },
                size = 19,
                color = if (v.isBlank()) s.inkDim else s.flame,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Btn(
                if (open) "收起" else "换音色",
                { open = !open },
                if (open) BtnKind.GHOST else BtnKind.PRIMARY,
                Modifier.width(104.dp),
            )
        }
        if (open) {
            Spacer(Modifier.height(10.dp))
            if (groups.isEmpty()) {
                T("一副都没开。去定音里开一路声源，这里才有得挑。", size = 11, color = s.inkFaint)
            } else {
                PickChip("跟对白那一副", v.isBlank(), { v = ""; onVoice("") })
                Spacer(Modifier.height(8.dp))
                VoicePick(groups, picked = v) { pick -> v = pick.name; onVoice(pick.name) }
            }
        }

        if (canStyle) {
            Spacer(Modifier.height(14.dp))
            Lab("调门")
            var write by remember(name) { mutableStateOf(st.isNotBlank() && st !in STYLE_WORDS) }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                STYLE_WORDS.forEach { w ->
                    PickChip(w, st == w, { st = if (st == w) "" else w; write = false; onStyle(st) })
                }
                PickChip("自己写", write, {
                    write = true
                    if (st in STYLE_WORDS) st = ""
                    onStyle(st)
                })
            }
            if (write) {
                Spacer(Modifier.height(8.dp))
                Field(st, "比如 低沉、急促、带笑", 0) { st = it.take(40); onStyle(st) }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            T("这一组的人", size = 13, modifier = Modifier.weight(1f))
            T("${members.size} 个", size = 10, color = s.inkFaint)
        }
        Spacer(Modifier.height(4.dp))
        Column(Modifier.fillMaxWidth()) {
            members.forEach { m ->
                Row(
                    Modifier.fillMaxWidth()
                        .tap { onMember(m) }
                        .padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    T(m, size = 15, modifier = Modifier.weight(1f), maxLines = 1)
                    T("看他的句子 ›", size = 10, color = s.inkFaint)
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.tap { onRemove(m) }.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        T("×", size = 16, color = s.inkFaint)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(s.hairSoft))
            }
        }

        if (pool.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Lab("再并谁进来")
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                pool.forEach { r -> PickChip(r.title, false, { onAdd(r.name) }) }
            }
        }

        Spacer(Modifier.height(20.dp))
        Btn("解散这个组", onDissolve, BtnKind.GHOST, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Btn("删掉这一组", { sure = true }, BtnKind.DANGER, Modifier.fillMaxWidth())
    }

    if (sure) ConfirmSheet(
        title = "删掉「$title」这一组？",
        body = "这 ${members.size} 个人的句子会回到「没认出」。",
        ok = "删掉",
        kind = BtnKind.DANGER,
        onOk = { sure = false; onDelete() },
        onClose = { sure = false },
    )
}

/** 完整名单。长书数出来一百多人，一次摊在主页上，规则那一块就滑不到了。 */
@Composable
private fun AllSheet(
    rows: List<CastRow>,
    find: String,
    onFind: (String) -> Unit,
    onClick: (String) -> Unit,
    onClose: () -> Unit,
    /** 滚动位置放在外面：点进一个人再退出来，还停在这一行。 */
    state: androidx.compose.foundation.lazy.LazyListState,
    /** 用户自己那几副音色。改名表要它才查得到现在显示成什么。 */
    custom: List<Voice>,
) {
    val s = LocalSkin.current
    val hit = if (find.isBlank()) rows
    else rows.filter { r ->
        val f = find.trim()
        r.title.contains(f) || r.members.any { it.contains(f) }
    }
    Paper(
        title = "角色 · ${rows.size}",
        onClose = onClose,
        maxFraction = 0.86f,
        heightFraction = 0.86f,
        scroll = false,
    ) {
        Field(find, "找谁", 0) { onFind(it) }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = state) {
            items(hit, key = { it.name }) { r ->
                RoleRow(
                    title = r.title,
                    members = r.members,
                    lines = r.lines,
                    voiceShow = com.pagefold.reader.voice.Catalog.shown(r.voice, custom),
                    tag = r.tag,
                    onClick = { onClick(r.name) },
                )
            }
        }
    }
}

/** 规则那张纸。用户只回答两件事：派给谁、那句话长什么样。 */
@Composable
private fun RuleSheet(
    rule: CastRule?,
    ways: (String) -> List<String>,
    names: List<String>,
    onClose: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onOk: (String, String) -> Unit,
) {
    val s = LocalSkin.current
    var who by remember { mutableStateOf(rule?.character.orEmpty()) }
    var sample by remember { mutableStateOf("") }
    var pat by remember { mutableStateOf(rule?.pattern.orEmpty()) }
    var touched by remember { mutableStateOf(false) }

    /** 原句一变就重拼一次；自己动过手就不覆盖了。 */
    LaunchedEffect(sample, who) {
        if (sample.isBlank() || who.isBlank() || touched) return@LaunchedEffect
        val made = Match.fromSample(sample, ways(who))
        if (made.isNotBlank()) pat = made
    }

    val err = if (pat.isBlank()) null
    else runCatching { Regex(pat) }.exceptionOrNull()?.let { "这条不通：" + it.message?.take(40) }
    val hit = if (sample.isBlank() || pat.isBlank() || err != null) null
    else runCatching { Regex(pat).containsMatchIn(sample) }.getOrDefault(false)

    Sheet(if (rule == null) "加一条规则" else "改这条规则", onClose) {
        Lab("派给谁")
        if (names.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                // 全部列出来。名字按句数排，常派的那几个本来就在最前；
                // 截成前三十个的话，第一百个人就永远派不到。
                names.forEach { n ->
                    PickChip(n, who == n, { who = n }, Modifier.padding(end = 6.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Field(who, "角色名", 0) { who = it }

        Spacer(Modifier.height(14.dp))
        Lab("他说的是哪一句")
        Field(sample, "「别关门。」邮差小陈说。", 64) { sample = it }

        Spacer(Modifier.height(8.dp))
        when {
            sample.isBlank() -> {}
            who.isNotBlank() && !Match.found(sample, ways(who)) ->
                T("这句里没有「$who」，换个带他名字的句子。", size = 10, color = s.warn)
            pat.isBlank() ->
                T("这句里看不出他说话的样子。也许是旁白，也许动词太生 —— 下面自己写一条。", size = 10, color = s.warn)
            hit == true -> T("认出来了", size = 10, color = s.ok)
            hit == false -> T("没认出来，改改下面那条", size = 10, color = s.warn)
        }

        Spacer(Modifier.height(14.dp))
        Lab("规则")
        Field(pat, "(邮差小陈|小陈)(?:说道|道|说)", 80) { pat = it; touched = true }
        if (err != null) {
            Spacer(Modifier.height(4.dp))
            T(err, size = 10, color = s.bad)
        }

        Spacer(Modifier.height(18.dp))
        Btn(
            "存下",
            { onOk(who, pat) },
            BtnKind.PRIMARY, Modifier.fillMaxWidth(),
            enabled = who.isNotBlank() && pat.isNotBlank() && err == null,
        )
        if (onDelete != null) {
            Spacer(Modifier.height(8.dp))
            Btn("删掉这条", onDelete, BtnKind.DANGER, Modifier.fillMaxWidth())
        }
    }
}

/** 题材里到底有些什么词。点一下那个词，它就不参与认人了。 */
@Composable
private fun WordsSheet(
    packs: List<String>,
    off: List<String>,
    onToggle: (String) -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    val picked = packs.mapNotNull { Words.packOf(it) }
    Sheet("认人用的词", onClose) {
        T("点一下划掉，它就不参与认人了。", size = 10, color = s.inkFaint)
        Spacer(Modifier.height(14.dp))

        // 基础表：一直都在，跟勾不勾题材无关。看得见才敢信它在干活。
        T("基础", size = 12, color = s.inkDim)
        Spacer(Modifier.height(2.dp))
        T(
            "动词 ${Words.verbs.size} · 称谓 ${Words.titles.size} · 状语 ${Words.advs.size}",
            size = 9, color = s.inkFaint,
        )
        Spacer(Modifier.height(8.dp))
        listOf("动词" to Words.verbs, "称谓" to Words.titles, "状语" to Words.advs).forEach { (label, list) ->
            T(label, size = 9, color = s.inkFaint)
            Spacer(Modifier.height(4.dp))
            list.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { w ->
                        Box(Modifier.weight(1f)) {
                            PickChip(w, w !in off, { onToggle(w) }, Modifier.fillMaxWidth())
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(6.dp))
            }
            Spacer(Modifier.height(4.dp))
        }

        if (picked.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.06f)))
            Spacer(Modifier.height(14.dp))
            T("题材", size = 12, color = s.inkDim)
            Spacer(Modifier.height(8.dp))
        }
        picked.forEach { p ->
            T(p.cn, size = 11, color = s.inkDim)
            Spacer(Modifier.height(6.dp))
            listOf("动词" to p.verbs, "称谓" to p.titles, "状语" to p.advs).forEach { (label, list) ->
                if (list.isEmpty()) return@forEach
                T(label, size = 9, color = s.inkFaint)
                Spacer(Modifier.height(4.dp))
                list.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { w ->
                            Box(Modifier.weight(1f)) {
                                PickChip(w, w !in off, { onToggle(w) }, Modifier.fillMaxWidth())
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(4.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.06f)))
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
internal fun Lab(title: String) {
    val s = LocalSkin.current
    T(title, size = 11, color = s.inkDim)
    Spacer(Modifier.height(7.dp))
}

@Composable
internal fun Field(value: String, hint: String, height: Int = 0, onChange: (String) -> Unit) {
    val s = LocalSkin.current
    val m = if (height > 0) Modifier.fillMaxWidth().height(height.dp) else Modifier.fillMaxWidth()
    Box(
        m.clip(RoundedCornerShape(9.dp)).background(s.panelSink).padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        if (value.isEmpty()) T(hint, size = 12, color = s.inkFaint)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = TextStyle(fontSize = 13.sp, color = s.ink),
            cursorBrush = SolidColor(s.flame),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ── 挑音色 ────────────────────────────────────────

/**
 * 换音色的那一块：上面能搜，下面按声源分组。
 *
 * @param picked 现在用的那一副。名字或参数对上都算
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VoicePick(
    groups: List<Pair<String, List<Voice>>>,
    picked: String,
    onPick: (Voice) -> Unit,
) {
    val s = LocalSkin.current
    var find by remember { mutableStateOf("") }
    Field(find, "找音色", 0) { find = it }
    Spacer(Modifier.height(8.dp))
    val key = find.trim()
    val all = groups.flatMap { it.second }

    if (key.isEmpty()) {
        groups.forEach { (g, list) ->
            if (list.isEmpty()) return@forEach
            if (g.isNotBlank()) {
                T(g, size = 10, color = s.inkFaint, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp))
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                list.forEach { vo ->
                    PickChip(vo.name, picked == vo.name || picked == vo.param, { onPick(vo) })
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        return
    }

    /* 只按名字找。按描述找会把描述里带这个字的整批都端出来。 */
    val hit = all.filter { it.name.contains(key, true) }
    if (hit.isEmpty()) {
        T("没有叫「$key」的", size = 11, color = s.inkFaint)
        Spacer(Modifier.height(6.dp))
        return
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        hit.forEach { vo ->
            PickChip(vo.name, picked == vo.name || picked == vo.param, { onPick(vo) })
        }
    }
    Spacer(Modifier.height(8.dp))
}

// ── 存取 ──────────────────────────────────────────

private fun loadCast(app: App, book: BookMeta?): CastBook {
    /* 先从书架上取这一份，再退回调用方手里那份。 */
    val fresh = book?.let { app.shelf.find(it.id) }
    val own = fresh?.castJson.orEmpty().ifBlank { book?.castJson.orEmpty() }
    if (own.isNotBlank()) return RuleCodec.fromJson(own).settle()
    val g = app.field.now.castJson
    if (g.isNotBlank()) return RuleCodec.fromJson(g).settle()
    return CastBook(narrator = app.field.now.narratorVoice, dialog = app.field.now.defaultVoice)
}

/** 「怎么分配」那张纸。五步，一步一屏。 */
@Composable
private fun AiSheet(chapters: List<com.pagefold.reader.book.Chapter> = emptyList()) {
    val s = LocalSkin.current
    val step = AiJob.step
    val name = when (step) {
        AiJob.Step.PICK -> "用哪一路"
        AiJob.Step.DETAIL -> "怎么分配"
        AiJob.Step.NAMES -> if (AiJob.mode == AiJob.Mode.UNSURE) "发哪些句子" else "发哪些人"
        AiJob.Step.RUN -> "在排"
        AiJob.Step.PLAN -> if (AiJob.mode == AiJob.Mode.UNSURE) "认出来了" else "排好了"
    }
    /** 「给 AI 的话」开没开。 */
    var ask by remember { mutableStateOf(false) }
    /** 正在给谁挑那句台词。 */
    var pick by remember { mutableStateOf<String?>(null) }
    /** 结果纸上那两颗按钮各自的确认。 */
    var askApply by remember { mutableStateOf(false) }
    var askQuit by remember { mutableStateOf(false) }
    /** 「不排了」的确认。运行中那一屏三颗按钮，退出是要问一句的那个。 */
    var askAbort by remember { mutableStateOf(false) }
    /** 正在改哪一组现造的音色。 */
    var editVoice by remember { mutableStateOf<String?>(null) }
    /** 「剔了谁」那张纸开没开。 */
    var skipOpen by remember { mutableStateOf(false) }

    /** 这本书剔掉的词（`cast.off`）那张纸开没开。 */
    var offOpen by remember { mutableStateOf(false) }

    /* 对话那一屏自己带滚动（LazyColumn 要一个确定高度）。 */
    val tall = step == AiJob.Step.NAMES || step == AiJob.Step.PLAN
    val talk = step == AiJob.Step.RUN

    /* 返回键由 [Paper] 那层管：子纸先收，再收这张纸（onClose = AiJob.close）。 */

    Paper(
        title = name,
        onClose = { AiJob.close() },
        maxFraction = if (tall || talk) 0.92f else 0.86f,
        heightFraction = if (tall || talk) 0.92f else null,
        scroll = !tall && !talk,
    ) {
        when (step) {
            AiJob.Step.PICK -> StepPick(s)
            AiJob.Step.DETAIL -> StepDetail(s)
            AiJob.Step.NAMES -> if (AiJob.mode == AiJob.Mode.UNSURE) {
                StepUnsurePick(s, chapters)
            } else StepNames(s, onAsk = { ask = true }, onPick = { pick = it }, onSkip = { skipOpen = true })
            AiJob.Step.RUN -> StepTalk(s) { askAbort = true }
            AiJob.Step.PLAN -> if (AiJob.mode == AiJob.Mode.UNSURE) {
                StepUnsure(
                    s,
                    chapters = chapters,
                    onApply = { askApply = true },
                    onQuit = { askQuit = true },
                )
            } else if (AiJob.mode == AiJob.Mode.DROP) {
                StepDrop(s, onApply = { askApply = true }, onClose = { AiJob.finishOut() })
            } else StepPlan(
                s,
                onApply = { askApply = true },
                onQuit = { askQuit = true },
                onEdit = { editVoice = it },
            )
        }
    }
    if (ask) AskSheet { ask = false }
    if (skipOpen) SkipSheet { skipOpen = false }
    pick?.let { who -> PickLineSheet(who) { pick = null } }

    /* 两张确认纸。「就用这些」会盖掉这本书现在的角色和音色，退出去则是把这一份整份丢掉 ——两件事都不可撤回，都得先问一句。 */
    if (askApply) {
        if (AiJob.mode == AiJob.Mode.DROP) {
            ConfirmSheet(
                title = "就剔这些？",
                body = "这 ${AiJob.dropNow().size} 个词记进这本书的「不是人名」，认人时跳过它。" +
                    "他们已经判出来的句子归「没认出」。",
                ok = "剔掉",
                onOk = { askApply = false; AiJob.applyDrop() },
                onClose = { askApply = false },
            )
        } else if (AiJob.mode == AiJob.Mode.UNSURE) {
            ConfirmSheet(
                title = "就这么划？",
                body = "把这 ${AiJob.says.size} 句记成对应的人说的话。别的句子归谁不受影响。",
                ok = "就这么划",
                onOk = { askApply = false; AiJob.applyUnsure() },
                onClose = { askApply = false },
            )
        } else {
            val n = AiJob.plan?.groups?.count { it.name in AiJob.use } ?: 0
            ConfirmSheet(
                title = "用这一份？",
                body = "将按这 $n 组重写这本书的角色表：各组的人换成这一组的音色，没选中的组并回「旁白」。" +
                    "现在的对应关系会被盖掉。",
                ok = "就用这些",
                onOk = { askApply = false; AiJob.apply() },
                onClose = { askApply = false },
            )
        }
    }
    if (askAbort) {
        ConfirmSheet(
            title = "不排了？",
            body = "这一趟整个丢掉：已经花掉的请求收不回来，判出来的结果也不留。" +
                "想留着下次接着来，点「暂停」或者「收起」。",
            ok = "不排了",
            kind = BtnKind.DANGER,
            onOk = { askAbort = false; AiJob.abort() },
            onClose = { askAbort = false },
        )
    }
    if (askQuit) {
        ConfirmSheet(
            title = "不看了？",
            body = "退出会把这一份结果丢掉，角色表一个字都不改。想再排一次，回派角点「让 AI 排」，从头再发一趟。",
            ok = "退出",
            kind = BtnKind.DANGER,
            onOk = { askQuit = false; AiJob.discard() },
            onClose = { askQuit = false },
        )
    }
    editVoice?.let { who ->
        GroupVoiceSheet(who) { editVoice = null }
    }
}

/** 没认出是谁说的那些句子。 */
@Composable
private fun UnsureSheet(
    rows: List<com.pagefold.reader.book.Quote>,
    names: List<String>,
    /** 全书正文。前文按偏移现切，不存进句库。 */
    text: String,
    /** 章号 → 章名。 */
    titleOf: (Int) -> String,
    /** 这一句在全书里的绝对位置。句库记的是章内偏移，用前换算。 */
    absOf: (com.pagefold.reader.book.Quote) -> Int,
    onAssign: (com.pagefold.reader.book.Quote, String) -> Unit,
    /** 翻到书里那一句。看不准的时候先看上下文，回来再划。 */
    onSee: (com.pagefold.reader.book.Quote) -> Unit = {},
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    /** 正在看哪一章的句子。null = 章列表。 */
    var openCh by remember { mutableStateOf<Int?>(null) }
    /** 范围：第几章到第几章，按书里的章号填。空 = 不限。 */
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    /** 正在给哪一句挑人。 */
    var who by remember { mutableStateOf<com.pagefold.reader.book.Quote?>(null) }
    /** 找人那一格。名字几百个，不找就得往下翻很久。 */
    var near by remember { mutableStateOf("") }

    val lo = from.trim().toIntOrNull()?.minus(1)
    val hi = to.trim().toIntOrNull()?.minus(1)
    val shown = remember(rows, lo, hi) {
        rows.filter { (lo == null || it.ch >= lo) && (hi == null || it.ch <= hi) }
    }
    val byCh = remember(shown) {
        val m = java.util.TreeMap<Int, MutableList<com.pagefold.reader.book.Quote>>()
        shown.forEach { m.getOrPut(it.ch) { ArrayList() } += it }
        m
    }

    val at = openCh
    Paper(
        /* 一行写完章号和标题：书里那一行本来就是「第2章 难得温柔」。 */
        title = if (at == null) "没认出是谁说的" else titleOf(at).take(24),
                sub = "",
        onClose = { if (at == null) onClose() else openCh = null },
        maxFraction = 0.92f,
        heightFraction = 0.9f,
        scroll = false,
    ) {
        if (at == null) {
            T("${shown.size} 句，分在 ${byCh.size} 章里。点一章看那几句，划走之后就归到他名下。", size = 11, color = s.inkDim)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    Field(from, "从第几章", 0) { t -> from = t.filter { c -> c.isDigit() }.take(5) }
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    Field(to, "到第几章", 0) { t -> to = t.filter { c -> c.isDigit() }.take(5) }
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(byCh.entries.toList(), key = { it.key }) { e ->
                    Row(
                        Modifier.fillMaxWidth()
                            .tap { openCh = e.key }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            /* 一行写完章号和标题。 */
                            T(
                                titleOf(e.key).take(24),
                                size = 12, color = s.ink, maxLines = 1,
                            )
                        }
                        T("${e.value.size} 句 ›", size = 11, color = s.flame)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
                }
            }
        } else {
            val list = byCh[at].orEmpty()
            T("${list.size} 句。点正文翻到书里那一句，右边那个字是指给人。", size = 10, color = s.inkFaint)
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(list, key = { "${it.ch}:${it.at}" }) { q ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        /* 左边那一坨点了是「翻到书里」，右边那个字点了才是「划给谁」。 */
                        Column(
                            Modifier.weight(1f).tap { onSee(q) }
                        ) {
                            /* 前文按段切。按标点往回切，一段以引号开头时就只剩一个「“」。 */
                            val pre = com.pagefold.reader.book.Lines.paraOf(text, absOf(q), q.text, 60)
                            if (pre.isNotBlank()) {
                                T(pre, size = 9, color = s.inkFaint, maxLines = 1)
                                Spacer(Modifier.height(3.dp))
                            }
                            T(q.text, size = 12, color = s.ink, maxLines = 3)
                        }
                        Spacer(Modifier.width(8.dp))
                        T("划给谁 ›", size = 10, color = s.flame, modifier = Modifier.tap { who = q })
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
                }
            }
        }
    }

    who?.let { q ->
        Paper(
            title = "这一句是谁说的",
            onClose = { who = null },
            maxFraction = 0.86f,
            heightFraction = 0.86f,
            scroll = false,
        ) {
            val pre = com.pagefold.reader.book.Lines.paraOf(text, absOf(q), q.text, 80)
            if (pre.isNotBlank()) {
                T(pre, size = 10, color = s.inkFaint, maxLines = 2)
                Spacer(Modifier.height(4.dp))
            }
            T(q.text.take(60), size = 11, color = s.inkDim, maxLines = 3)
            Spacer(Modifier.height(10.dp))
            Field(near, "找人", 0) { t -> near = t.take(12) }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(names.filter { near.isBlank() || it.contains(near.trim()) }, key = { it }) { n ->
                    Row(
                        Modifier.fillMaxWidth()
                            .tap {
                                onAssign(q, n)
                                who = null
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        T(n, size = 13, modifier = Modifier.weight(1f), maxLines = 1)
                        T("›", size = 13, color = s.inkFaint)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
                }
            }
        }
    }
}

/** 一句话的确认纸。不写「确定 / 取消」：两颗按钮上都该写清这一下会发生什么。 */
@Composable
internal fun ConfirmSheet(
    title: String,
    body: String,
    ok: String,
    kind: BtnKind = BtnKind.PRIMARY,
    onOk: () -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    Paper(title = title, onClose = onClose, maxFraction = 0.56f) {
        T(body, size = 12, color = s.inkDim)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("算了", onClose, BtnKind.GHOST, Modifier.weight(1f))
            Btn(ok, onOk, kind, Modifier.weight(1f))
        }
    }
}

/** 改一组现造的音色。现造的那一副此刻还只是一个描述 —— 名字要等真造出来才有。 */
@Composable
private fun GroupVoiceSheet(name: String, onClose: () -> Unit) {
    val s = LocalSkin.current
    val g = AiJob.plan?.groups?.firstOrNull { it.name == name }
    if (g == null) { onClose(); return }

    var desc by remember(name, g.desc) { mutableStateOf(g.desc) }
    val voices = remember { AiJob.voiceAll.toList() }

    Paper(
        title = "「$name」用什么音色",
        onClose = onClose,
        maxFraction = 0.86f,
        heightFraction = 0.80f,
        scroll = false,
    ) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            item(key = "desc") {
                T("照这句话现造一副", size = 11, color = s.inkDim)
                Spacer(Modifier.height(6.dp))
                Field(desc, "比如 中年男声，低沉偏沙，语速慢", 0) { t ->
                    desc = t.take(60)
                    AiJob.setGroupVoice(name, "", desc.trim())
                }
                Spacer(Modifier.height(14.dp))
                T("或者用现成的", size = 11, color = s.inkDim)
                Spacer(Modifier.height(6.dp))
            }
            items(voices, key = { it }) { v ->
                Row(
                    Modifier.fillMaxWidth()
                        .tap {
                            AiJob.setGroupVoice(name, v, "")
                            onClose()
                        }
                        .padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T(v, size = 12, modifier = Modifier.weight(1f), maxLines = 1)
                    if (v == g.voice) T("正在用", size = 9, color = s.flame)
                    Spacer(Modifier.width(6.dp))
                    T("›", size = 13, color = s.inkFaint)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
            }
        }
    }
}

/** 第一步：开着的接口不止一路，先问走哪一路。只有一路时这一步根本不出现。 */
@Composable
private fun StepPick(s: com.pagefold.reader.kit.Skin) {
    AiJob.picks.forEach { c ->
        val hit = c.id == AiJob.chatId
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .tap { AiJob.chatId = c.id }
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                T(c.name, size = 13, color = if (hit) s.ink else s.inkDim, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                T((c.model ?: "").ifBlank { "没挑模型" }, size = 10, color = s.inkFaint, maxLines = 1)
            }
            T(if (hit) "用这个" else "", size = 10, color = s.flame)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.06f)))
    }
    Spacer(Modifier.height(16.dp))
    Btn("下一步", { AiJob.step = AiJob.Step.DETAIL }, BtnKind.PRIMARY, Modifier.fillMaxWidth())
}

/** 第二步：详细还是简单。两档各占一行，标题下面写的就是它到底发什么 ——「详细」不是形容词，是「多带一句」。 */
@Composable
private fun StepDetail(s: com.pagefold.reader.kit.Skin) {
    val un = AiJob.mode == AiJob.Mode.UNSURE
    val dp = AiJob.mode == AiJob.Mode.DROP
    ModeRow("详细", "把这个人还有一句话发给 AI", AiJob.deep && !un && !dp) {
        AiJob.mode = AiJob.Mode.VOICE
        AiJob.deep = true
    }
    Spacer(Modifier.height(8.dp))
    ModeRow("简单", "光发姓名和句数", !AiJob.deep && !un && !dp) {
        AiJob.mode = AiJob.Mode.VOICE
        AiJob.deep = false
    }
    Spacer(Modifier.height(8.dp))
    ModeRow("哪些不是人名", "名单里混进来的形容词、器物、半截词，剔掉", dp) {
        AiJob.mode = AiJob.Mode.DROP
    }
    Spacer(Modifier.height(8.dp))
    ModeRow("把没认出来的句子分给人", "只发没人认领的那些，一句一句判给名单上的人", un) {
        AiJob.mode = AiJob.Mode.UNSURE
    }

    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("返回", { AiJob.back() }, BtnKind.GHOST, Modifier.weight(1f))
        /* 没认出来那一档不用挑人 —— 要挑的是句子，名单整份当候选发过去。 */
        Btn(
            "下一步",
            {
                /* 两档都要先挑一遍发什么：这一档挑章，那一档挑人。 */
                if (un) AiJob.loadUnsure()
                AiJob.step = AiJob.Step.NAMES
            },
            BtnKind.PRIMARY,
            Modifier.weight(1f),
        )
    }
}

/** 一档。整行都能点，选中的那一档描一道朱边。 */
@Composable
private fun ModeRow(title: String, note: String, on: Boolean, onClick: () -> Unit) {
    val s = LocalSkin.current
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(if (on) s.flameGhost else Color.Transparent)
            .border(
                1.dp,
                if (on) s.flame.copy(alpha = 0.55f) else s.hair,
                RoundedCornerShape(11.dp),
            )
            .tap { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(title, size = 13, color = if (on) s.flame else s.ink, modifier = Modifier.weight(1f))
            if (on) T("用这个", size = 10, color = s.flame)
        }
        Spacer(Modifier.height(3.dp))
        T(note, size = 11, color = s.inkDim)
    }
}

/** 第三步：这一趟发哪些人。门槛只是起手那一下的筛子。 */
@Composable
private fun ColumnScope.StepNames(
    s: com.pagefold.reader.kit.Skin,
    onAsk: () -> Unit,
    onPick: (String) -> Unit,
    onSkip: () -> Unit,
) {
    val all = AiJob.pool
    val skip = AiJob.skipping()
    val on = all.count { it.name in AiJob.sent }
    /* 判名字那一档只发名字，名单上不摆句子。 */
    val withLine = AiJob.deep && AiJob.mode != AiJob.Mode.DROP
    T("发 $on 个 · 一共 ${all.size} 个", size = 13)
    Spacer(Modifier.height(10.dp))

    /* 已经分过组的人不必再排一遍。开着时下面那行能点进去看剔了谁、也能加回来。 */
    if (AiJob.casted.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                T("剔掉已经分过音色的人或组", size = 12)
            }
            Pill(AiJob.skipCasted) { AiJob.skipTo(it) }
        }
        if (AiJob.skipCasted) {
            Row(
                Modifier.fillMaxWidth().tap { onSkip() }.padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                T(
                    "已剔 ${skip.size} 个" + if (AiJob.back.isNotEmpty()) "，捞回 ${AiJob.back.size} 个" else "",
                    size = 11, color = s.inkDim, modifier = Modifier.weight(1f),
                )
                Text("看是谁 ›", fontSize = 11.sp, color = s.flame)
            }
        }
    }
    Spacer(Modifier.height(6.dp))

    /* 门槛：一个能写数的格子，默认 50，存进设置，退出再进不变。 */
    var gateText by remember { mutableStateOf(AiJob.gate.toString()) }
    LaunchedEffect(AiJob.gate) {
        if (gateText.toIntOrNull() != AiJob.gate) gateText = AiJob.gate.toString()
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        T("几句话以上才发", size = 12, color = s.inkDim, modifier = Modifier.weight(1f))
        Box(Modifier.width(104.dp)) {
            Field(value = gateText, hint = "50", height = 42) { t ->
                val d = t.filter { it.isDigit() }.take(4)
                gateText = d
                d.toIntOrNull()?.let { AiJob.gateTo(it) }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    T(
        if (withLine) "这个数只是起手筛一遍。这一档只换句子 —— 想改人，回上一档选简单。"
        else "这个数只是起手筛一遍。下面是「发」和「不发」：勾着的这一次才发，点一行就换。",
        size = 10, color = s.inkFaint,
    )
    Spacer(Modifier.height(10.dp))

    /* 并好的组单独占一行：组里的人共用一个音色，摊成人名混在名单里看不出他们是一伙。 */
    val groupsIn = AiJob.groupsInPool
    val inGroup = groupsIn.flatMap { it.second }.toSet()
    val rest = all.filter { it.name !in inGroup }
    var opened by remember { mutableStateOf<Set<String>>(emptySet()) }

    /* 名单自己是滚的，表头和底下那两颗按钮钉住。 */
    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
        items(groupsIn, key = { "g:" + it.first }) { (label, members) ->
        val hit = members.all { it in AiJob.sent }
        val open = label in opened
        val lines = members.sumOf { n -> all.firstOrNull { it.name == n }?.lines ?: 0 }
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth()
                    .then(if (withLine) Modifier else Modifier.tap { AiJob.flipGroup(members) })
                    .padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T(
                    label, size = 12,
                    color = if (hit) s.ink else s.inkFaint,
                    modifier = Modifier.weight(1f), maxLines = 1,
                )
                T("${members.size} 人 · $lines 句", size = 9, color = s.inkFaint)
                if (!withLine) {
                    Spacer(Modifier.width(10.dp))
                    Tick(hit, "发", "不发")
                }
                Text(
                    if (open) "˅" else "›",
                    fontSize = 12.sp, color = s.inkFaint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .tap { opened = if (open) opened - label else opened + label }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                )
            }
            if (open) {
                members.forEach { n ->
                    val p = all.firstOrNull { it.name == n } ?: return@forEach
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        T(p.name, size = 11, color = s.inkDim, modifier = Modifier.weight(1f), maxLines = 1)
                        T("${p.lines} 句", size = 9, color = s.inkFaint)
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
        }
        items(rest, key = { it.name }) { p ->
        val hit = p.name in AiJob.sent
        Column(
            Modifier.fillMaxWidth()
                /* 分档，是用户定的：· 简单 —— 每行点一下「发 / 留」，人是这儿定的；· 详细 —— 只换那一句台词，人不动。 */
                .then(
                    if (withLine) Modifier else Modifier.tap { AiJob.flip(p.name) }
                )
                .padding(vertical = 7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(
                    p.name, size = 12,
                    color = if (hit) s.ink else s.inkFaint,
                    modifier = Modifier.weight(1f), maxLines = 1,
                )
                T("${p.lines} 句", size = 9, color = s.inkFaint)
                if (!withLine) {
                    Spacer(Modifier.width(10.dp))
                    /* 两个字都要能读出「现在是什么状态」。 */
                    Tick(hit, "发", "不发")
                }
            }
            if (withLine) {
                Spacer(Modifier.height(2.dp))
                val one = AiJob.sampleOf(p)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(
                        if (one.isBlank()) "（他这一句还没挑）" else "「" + one + "」",
                        size = 10, color = s.inkFaint,
                        modifier = Modifier.weight(1f), maxLines = 2,
                    )
                    Text(
                        "换",
                        fontSize = 10.sp,
                        color = s.flame,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .tap { onPick(p.name) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
        }
    }

    Spacer(Modifier.height(12.dp))
    Btn("给 AI 的话", onAsk, BtnKind.GHOST, Modifier.fillMaxWidth())

    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("返回", { AiJob.back() }, BtnKind.GHOST, Modifier.weight(1f))
        Btn("开排", {
            AiJob.done = 0
            AiJob.startedAt = 0L
            AiJob.run()
        }, BtnKind.PRIMARY, Modifier.weight(1f), enabled = AiJob.sent.isNotEmpty())
    }
}

/** 「给 AI 的话」。两件事：准不准它自己造、准它用哪几副；底下一段是这一趟真会发出去的原文。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AskSheet(onClose: () -> Unit) {
    val s = LocalSkin.current
    val drop = AiJob.mode == AiJob.Mode.DROP
    Sheet("给 AI 的话", onClose) {
        /* 思考开不开、想多深。关掉就是不给它思考那一段，回的会短也会糙。 */
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T("思考", size = 13, modifier = Modifier.weight(1f))
            Pill(AiJob.think) { AiJob.thinkTo(it) }
        }
        if (AiJob.think) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("思考强度", size = 13, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                listOf("low" to "低", "high" to "中", "max" to "高").forEach { (v, label) ->
                    PickChip(label, AiJob.depth == v, {
                        AiJob.depthTo(if (AiJob.depth == v) "" else v)
                    })
                }
            }
        }
        /* 认不出是哪家的接口：让用户自己指一套字段，乱发会 400。 */
        if (AiJob.autoWire().isEmpty()) {
            Spacer(Modifier.height(10.dp))
            T("这一路认不出是哪家，思考参数由你指", size = 11, color = s.inkFaint)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                listOf("thinking" to "thinking.type", "enable" to "enable_thinking", "effort" to "reasoning_effort").forEach { (v, label) ->
                    PickChip(label, (AiJob.curWire() ?: "") == v, {
                        AiJob.wireTo(if ((AiJob.curWire() ?: "") == v) "" else v)
                    })
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(s.hairSoft))
        Spacer(Modifier.height(12.dp))
        if (!drop) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T("让 AI 新造音色", size = 13, modifier = Modifier.weight(1f))
                Pill(AiJob.design, { AiJob.design = it })
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(s.hairSoft))

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("让 AI 使用的音色", size = 13, modifier = Modifier.weight(1f))
                T(
                    "${AiJob.voiceUse.size} / ${AiJob.voiceAll.size}",
                    size = 10, color = s.inkFaint,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (AiJob.voiceAll.isEmpty()) {
                T("音色库里一副都没有。先去定音里开一路声源。", size = 11, color = s.inkFaint)
            } else {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    AiJob.voiceAll.forEach { n ->
                        PickChip(
                            n,
                            n in AiJob.voiceUse,
                            {
                                AiJob.voiceUse =
                                    if (n in AiJob.voiceUse) AiJob.voiceUse - n else AiJob.voiceUse + n
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("全给", { AiJob.voiceUse = AiJob.voiceAll.toSet() }, BtnKind.GHOST)
                    Btn("一副不给", { AiJob.voiceUse = emptySet() }, BtnKind.GHOST)
                }
            }

            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(s.hairSoft))
            Spacer(Modifier.height(12.dp))
        }
        T("发出去的整段", size = 13)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(s.panelSink)
                .padding(10.dp)
        ) {
            T(AiJob.preview(), size = 9, color = s.inkDim, maxLines = 400)
        }
    }
}

/** 剔掉的词。点一行捞回来，句子按存根回原主。 */
@Composable
private fun OffSheet(
    names: List<String>,
    onBack: (String) -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    Sheet("剔掉的词", onClose) {
        T(
            if (names.isEmpty()) "这本书还没剔过词。"
            else "一共 ${names.size} 个。点一行就捞回来，他那几句也跟着回去。",
            size = 11, color = s.inkFaint,
        )
        Spacer(Modifier.height(10.dp))
        if (names.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(names.size) { i ->
                val n = names[i]
                Row(
                    Modifier.fillMaxWidth()
                        .tap { onBack(n) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T(n, size = 13, modifier = Modifier.weight(1f))
                    Text("捞回来 ›", fontSize = 11.sp, color = s.flame)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
            }
        }
    }
}

/** 剔完那一屏：列出来，能留下几个；落盘另点。 */
@Composable
private fun ColumnScope.StepDrop(
    s: com.pagefold.reader.kit.Skin,
    onApply: () -> Unit,
    onClose: () -> Unit,
) {
    val all = AiJob.dropped
    val keep = AiJob.keepDrop
    if (all.isEmpty()) {
        T("这一轮一个都没剔。", size = 13)
        Spacer(Modifier.height(8.dp))
        T("名单里没有它认成「不是人名」的词。", size = 10, color = s.inkFaint)
        Spacer(Modifier.weight(1f))
        Btn("知道了", onClose, BtnKind.PRIMARY, Modifier.fillMaxWidth())
        return
    }
    T("剔掉 ${AiJob.dropNow().size} 个 · 留下 ${keep.size} 个", size = 13)
    Spacer(Modifier.height(8.dp))
    T(
        "点一行就留下它。留下的不算「不是人名」，以后照旧认人、句子留在原主名下。",
        size = 10, color = s.inkFaint,
    )
    Spacer(Modifier.height(10.dp))
    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
        items(all.size) { i ->
            val d = all[i]
            val out = d.name !in keep
            Row(
                Modifier.fillMaxWidth()
                    .tap { AiJob.keepIt(d.name, out) }
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T(d.name, size = 13, color = if (out) s.inkFaint else s.ink)
                if (d.why.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    T(d.why, size = 9, color = s.inkFaint, maxLines = 1,
                        modifier = Modifier.weight(1f))
                } else {
                    Spacer(Modifier.width(1.dp).weight(1f))
                }
                T(if (out) "剔掉" else "留下", size = 10, color = if (out) s.warn else s.ok)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("都不剔", { AiJob.dissolve() }, BtnKind.GHOST, Modifier.weight(1f))
        Btn("用这些", onApply, BtnKind.PRIMARY, Modifier.weight(1f))
    }
    Spacer(Modifier.height(8.dp))
}

/** 剔掉了谁。一行一个，点一下从剔除里捞回来。 */
@Composable
private fun SkipSheet(onClose: () -> Unit) {
    val s = LocalSkin.current
    val skipped = AiJob.casted.sortedByDescending { n ->
        AiJob.pool.firstOrNull { it.name == n }?.lines ?: 0
    }
    Sheet("已经分过组的 ${skipped.size} 个", onClose) {
        if (skipped.isEmpty()) {
            T("这本书还没分过组。", size = 11, color = s.inkFaint)
            return@Sheet
        }
        T("点一行就从剔除里捞回来，再点一下放回去。", size = 10, color = s.inkFaint)
        Spacer(Modifier.height(6.dp))
        skipped.forEach { n ->
            val back = n in AiJob.back
            Row(
                Modifier.fillMaxWidth()
                    .tap { AiJob.backTo(n, !back) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                T(
                    n, size = 12,
                    color = if (back) s.flame else s.inkDim,
                    modifier = Modifier.weight(1f), maxLines = 1,
                )
                T(
                    if (back) "捞回来了" else "剔掉",
                    size = 9, color = if (back) s.flame else s.inkFaint,
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.04f)))
        }
        Spacer(Modifier.height(10.dp))
        Btn("都捞回来", {
            AiJob.casted.forEach { AiJob.backTo(it, true) }
        }, BtnKind.GHOST, Modifier.fillMaxWidth())
    }
}

/** 给一个人挑那句台词。从他全部的话里取，不按章分组。 */
@Composable
private fun PickLineSheet(who: String, onClose: () -> Unit) {
    val s = LocalSkin.current
    val bookId = AiJob.bookId
    val ctx = LocalContext.current
    val cand = remember(who, ctx) {
        if (bookId.isBlank()) emptyList()
        else com.pagefold.reader.book.Lines.head(ctx, bookId, who, 24)
    }
    var draft by remember(who) { mutableStateOf("") }
    Sheet("给「$who」挑一句", onClose) {
        if (cand.isEmpty()) {
            T("句库里没有他的话。手写一句也行。", size = 10, color = s.inkFaint)
        } else {
            cand.forEach { q ->
                Row(
                    Modifier.fillMaxWidth()
                        .tap {
                            AiJob.setPick1(who, q.text)
                            onClose()
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T("「" + q.text + "」", size = 11, color = s.inkDim,
                        modifier = Modifier.weight(1f), maxLines = 2)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.04f)))
            }
        }
        Spacer(Modifier.height(10.dp))
        Field(draft, "也可以自己写一句", 0) { draft = it }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("用这一句", {
                AiJob.setPick1(who, draft)
                onClose()
            }, BtnKind.PRIMARY, Modifier.weight(1f), enabled = draft.isNotBlank())
            Btn("不要这一句", {
                AiJob.setPick1(who, "")
                onClose()
            }, BtnKind.GHOST, Modifier.weight(1f))
        }
    }
}

/** 运行中那一屏：一张对话纸。 */
@Composable
private fun ColumnScope.StepTalk(s: com.pagefold.reader.kit.Skin, onAbort: () -> Unit) {
    var tick by remember { mutableStateOf(0) }
    val live = AiJob.err == null && !AiJob.paused
    LaunchedEffect(live) {
        while (live) {
            kotlinx.coroutines.delay(1000)
            tick++
        }
    }
    val secs = AiJob.seconds() + tick * 0L
    val frac = if (AiJob.total <= 0) 0f else AiJob.done.toFloat() / AiJob.total

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(AiJob.stage.ifBlank { "第 ${AiJob.done + 1} 批，正在发" }, size = 12)
            Spacer(Modifier.height(3.dp))
            T(
                (if (AiJob.brief.isNotBlank()) AiJob.brief else "一共 ${AiJob.total} 批") +
                    if (secs > 0) " · 已过 $secs 秒" else "",
                size = 10, color = s.inkFaint,
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(s.ink.copy(alpha = 0.1f))) {
        Box(Modifier.fillMaxWidth(frac).height(3.dp).background(s.flame))
    }
    Spacer(Modifier.height(12.dp))

    /* 一批一张，第一批在上，新的接在底下。滑走了就不跟，滑回底部再跟上。 */
    val state = rememberLazyListState()
    val list = AiJob.turns
    var follow by remember { mutableStateOf(true) }
    val dragged by state.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) follow = false }
    LaunchedEffect(Unit) {
        snapshotFlow { state.canScrollForward }.collect { can -> if (!can) follow = true }
    }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(100)
            if (follow) runCatching { state.scrollBy(240f) }
        }
    }
    if (AiJob.turns.isEmpty()) {
        /* 第一批还没发出去：先给一句话，别让人对着空白等。 */
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
            T("正在发出第一批…", size = 11, color = s.inkFaint)
        }
    } else LazyColumn(Modifier.fillMaxWidth().weight(1f), state = state) {
        /* 正着铺：第一批在最上，新的一批接在底下。 */
        items(list.size) { slot ->
            val t = list[slot]
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                /* 发出去的那一段：折着，点开才看全文。 */
                var open by remember(t.ask) { mutableStateOf(false) }
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(s.panelSink)
                        .tap { open = !open }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    /* 折起来那一行要写清这一批发的是哪几句，只写字数等于没写。 */
                    T(
                        "发出去 · " + t.note.ifBlank { "${t.ask.length} 字" } +
                            if (open) "（点一下收起来）" else "（点一下看全文）",
                        size = 9, color = s.inkFaint,
                    )
                    Spacer(Modifier.height(3.dp))
                    T(
                        if (open) t.ask else gist(),
                        size = 10, color = s.inkDim,
                        maxLines = if (open) Int.MAX_VALUE else 4,
                    )
                }
                Spacer(Modifier.height(6.dp))
                /* 推理模型的思考原文。有就摊开给人看，跟它在别处那个样子一样。 */
                if (t.think.isNotBlank()) {
                    var mind0 by remember(t.ask) { mutableStateOf(t.say.isBlank()) }
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(s.panelSink)
                            .tap { mind0 = !mind0 }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        T(
                            "思考了 " + String.format("%.1f", t.thinkSec) + " 秒" +
                                if (mind0) "（点一下收起来）" else "（点一下看）",
                            size = 9, color = s.inkFaint,
                        )
                        if (mind0) {
                            Spacer(Modifier.height(3.dp))
                            T(t.think, size = 10, color = s.inkDim, maxLines = Int.MAX_VALUE)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, s.hair, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    /* 折起来那一行写清这一批判出来几句。 */
                    T(
                        if (!t.done) {
                            if (t.think.isNotBlank() && t.say.isBlank()) "它正在想… 已有 ${t.thinkSec.toInt()} 秒"
                            else "它正在回…"
                        }
                        else if (t.got == 0) "它回的话 · 这一句都没判出来"
                        else if (t.got > 0) "它回的话 · 认出 ${t.got} 句"
                        else "它回的话",
                        size = 9,
                        color = if (t.done && t.got == 0) s.warn else s.inkFaint,
                    )
                    Spacer(Modifier.height(3.dp))
                    T(
                        t.say.ifBlank { if (t.think.isNotBlank()) "（还在想，答案还没开始）" else "…" },
                        size = 10, color = s.ink,
                        maxLines = Int.MAX_VALUE,
                    )
                }
            }
        }
    }

    AiJob.err?.let { e ->
        Spacer(Modifier.height(8.dp))
        T(e, size = 11, color = s.bad)
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (AiJob.paused || AiJob.err != null) {
            Btn("接着发", { AiJob.run() }, BtnKind.PRIMARY, Modifier.weight(1f))
        } else {
            Btn("暂停", { AiJob.pause() }, BtnKind.PRIMARY, Modifier.weight(1f))
        }
        Btn("收起", { AiJob.close() }, BtnKind.GHOST, Modifier.weight(1f))
        Btn("退出", onAbort, BtnKind.GHOST, Modifier.weight(0.7f))
    }
    Spacer(Modifier.height(6.dp))
    T(
        if (AiJob.paused || AiJob.err != null) "停在这儿了。接着发从第 ${AiJob.done + 1} 批走，不重发。"
        else "收起也照样发。这一轮发完会停，剩下的下一轮再来。",
        size = 10, color = s.inkFaint,
    )
}

/** 折起来那几行：书名，加上这一趟让它做什么。音色表和名单每批都在，折着的时候不占地方。 */
private fun gist(): String {
    val head = AiJob.ask.lineSequence().filter { it.isNotBlank() }.take(3).joinToString("\n").trim()
    return "书名：" + AiJob.title.ifBlank { "这本书" } + "\n" + head
}

/** 第三档的「发哪些」：按章挑。 */
@Composable
private fun ColumnScope.StepUnsurePick(
    s: com.pagefold.reader.kit.Skin,
    chapters: List<com.pagefold.reader.book.Chapter>,
) {
    /* 章号 → 几句。章号是 0 起的，跟句库同一套。 */
    val byCh = remember(AiJob.unsureAll) { AiJob.unsureByCh() }
    val chosen = AiJob.unsureChosen()
    val chars = AiJob.unsureChars()
    var openCh by remember { mutableStateOf<Int?>(null) }
    /* 这两格填的是书里写的章号，跟界面上那几行标题是同一套编号。 */
    var from by remember { mutableStateOf(AiJob.unsureFrom.toString()) }
    var to by remember {
        mutableStateOf(if (AiJob.unsureTo == Int.MAX_VALUE) "" else AiJob.unsureTo.toString())
    }

    fun applyRange() {
        val lo = from.trim().toIntOrNull()
        val hi = to.trim().toIntOrNull()
        if (lo != null) AiJob.setFrom(lo)
        if (hi != null) AiJob.setTo(hi)
        AiJob.rangeOn()
    }

    /* 字数按千分位写。 */
    val charsText = if (chars >= 10_000) "约 ${chars / 1000} 千字" else "约 $chars 字"
    T("发 $chosen 句 · $charsText", size = 13)
    Spacer(Modifier.height(4.dp))
    T(
        "范围按书里写的章号填，跟下面那几行对得上：1 到 2 就是第1章和第2章。" +
            "一轮最多 ${AiJob.ROUND_ASKS} 句，超了自动停，下一轮接着来。点章名进去可以只挑那几句。",
        size = 10, color = s.inkFaint,
    )
    Spacer(Modifier.height(10.dp))

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Field(from, "第几章", 0) { t -> from = t.filter { c -> c.isDigit() }.take(5) }
        }
        Spacer(Modifier.width(6.dp))
        T("到", size = 11, color = s.inkFaint)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f)) {
            Field(to, "第几章", 0) { t -> to = t.filter { c -> c.isDigit() }.take(5) }
        }
        Spacer(Modifier.width(8.dp))
        Btn("只发这个范围", { applyRange() }, BtnKind.GHOST, Modifier.width(110.dp))
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("全发", { AiJob.allChapters(true) }, BtnKind.GHOST, Modifier.weight(1f))
        Btn("都不发", { AiJob.allChapters(false) }, BtnKind.GHOST, Modifier.weight(1f))
    }
    Spacer(Modifier.height(8.dp))

    val at = openCh
    if (at == null) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(byCh.entries.toList(), key = { it.key }) { e ->
                val hit = e.key in AiJob.unsureOn
                /* 一整行点了是进这一章看句子；整章发不发看右边那个勾，两件事不抢同一块。 */
                Row(
                    Modifier.fillMaxWidth()
                        .tap { openCh = e.key }
                        .padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T(
                        /* 一行写完章号和标题，别在标题前面再拼一个号。 */
                        chName(chapters, e.key, 24),
                        size = 12, color = if (hit) s.ink else s.inkFaint,
                        modifier = Modifier.weight(1f), maxLines = 1,
                    )
                    T("${e.value} 句", size = 9, color = s.inkFaint)
                    Spacer(Modifier.width(8.dp))
                    T("挑句 ›", size = 9, color = s.flame)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.tap { AiJob.flipChapter(e.key) }) { Tick(hit, "发", "不发") }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
            }
        }
    } else {
        val list = remember(at, AiJob.unsureAll) { AiJob.unsureAll.filter { it.ch == at } }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            T(chName(chapters, at) + " · ${list.size} 句", size = 11, modifier = Modifier.weight(1f))
            T("回章列表 ›", size = 10, color = s.flame, modifier = Modifier.tap { openCh = null })
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(list, key = { "${it.ch}:${it.at}" }) { q ->
                val on = AiJob.lineOn(q.ch, q.at)
                Row(
                    Modifier.fillMaxWidth()
                        .tap { AiJob.flipLine(q.ch, q.at) }
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        T(q.text, size = 11, color = if (on) s.ink else s.inkFaint, maxLines = 3)
                    }
                    Spacer(Modifier.width(8.dp))
                    Tick(on, "发", "不发")
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("返回", { AiJob.back() }, BtnKind.GHOST, Modifier.weight(1f))
        Btn(
            "开始（$chosen 句）",
            { AiJob.run() },
            BtnKind.PRIMARY,
            Modifier.weight(1f),
            enabled = chosen > 0,
        )
    }
}

/** 一个能点翻的小标签。人名增删那一排用它。 */
@Composable
private fun FlowAction(text: String, on: Boolean, s: com.pagefold.reader.kit.Skin, tap: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .tap { tap() }
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(text, size = 12, color = if (on) s.ink else s.inkFaint, modifier = Modifier.weight(1f), maxLines = 1)
        T(if (on) "要" else "不要", size = 10, color = if (on) s.flame else s.inkFaint)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
}

/** 第五步（没认出那一档）：这一句判给了谁。点一行可以改，也可以划掉。 */
@Composable
private fun ColumnScope.StepUnsure(
    s: com.pagefold.reader.kit.Skin,
    /** 章名照书里写，「序」不许写成第 1 章。 */
    chapters: List<com.pagefold.reader.book.Chapter>,
    onApply: () -> Unit,
    onQuit: () -> Unit,
) {
    val rows = AiJob.says
    T("认出 ${rows.size} 句", size = 14)
    Spacer(Modifier.height(4.dp))
    T("点一行可以换人；划掉的那句留着不动，下次还能再排。", size = 10, color = s.inkFaint)

    /* 它自己报上来的两个人名。点一下是要或不要。 */
    if (AiJob.addNames.isNotEmpty() || AiJob.dropNames.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        AiJob.addNames.forEach { n ->
            FlowAction(
                text = "加上「$n」",
                on = n !in AiJob.skipAdd,
                s = s,
            ) { AiJob.skipAdd = if (n in AiJob.skipAdd) AiJob.skipAdd - n else AiJob.skipAdd + n }
        }
        AiJob.dropNames.forEach { n ->
            FlowAction(
                text = "去掉「$n」",
                on = n !in AiJob.skipDrop,
                s = s,
            ) { AiJob.skipDrop = if (n in AiJob.skipDrop) AiJob.skipDrop - n else AiJob.skipDrop + n }
        }
    }
    Spacer(Modifier.height(10.dp))
    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
        items(rows, key = { "${it.ch}:${it.at}" }) { q ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    T(chName(chapters, q.ch), size = 9, color = s.inkFaint, maxLines = 1)
                    Spacer(Modifier.height(3.dp))
                    T(q.text, size = 11, color = s.inkDim, maxLines = 2)
                }
                Spacer(Modifier.width(8.dp))
                T(q.who, size = 11, color = s.flame, maxLines = 1)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.05f)))
        }
    }
    Spacer(Modifier.height(12.dp))
    val left = AiJob.unsureLeft()
    if (left > 0) {
        T(
            "这一轮发完了，还剩 $left 句没发。这一份先用着；剩下的下一轮再从那儿挑。",
            size = 10, color = s.inkFaint,
        )
        Spacer(Modifier.height(8.dp))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("不看了", onQuit, BtnKind.GHOST, Modifier.weight(1f))
        /* 剩下的还多时，主按钮是「再来一轮」。 */
        if (left > 0) {
            Btn("再来一轮（$left 句）", { AiJob.againRound() }, BtnKind.PRIMARY, Modifier.weight(1.4f))
            Btn("就先这样", onApply, BtnKind.GHOST, Modifier.weight(1f), enabled = rows.isNotEmpty())
        } else {
            Btn("就用这些", onApply, BtnKind.PRIMARY, Modifier.weight(1f), enabled = rows.isNotEmpty())
        }
    }
}

/** 第五步：结果。摆法跟派角那一页一样：左边人，右边音色。 */
@Composable
private fun ColumnScope.StepPlan(
    s: com.pagefold.reader.kit.Skin,
    onApply: () -> Unit,
    onQuit: () -> Unit,
    onEdit: (String) -> Unit,
) {
    val p = AiJob.plan ?: return
    val on = p.groups.filter { it.name in AiJob.use }
    val newN = on.count { it.desc.isNotBlank() }
    val heads = on.sumOf { it.members.size }

    T(
        "新建 $newN 副音色 · $heads 个角色 · ${on.size} 组",
        size = 14,
    )
    Spacer(Modifier.height(10.dp))

    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
        items(p.groups, key = { it.name }) { g ->
            val hit = g.name in AiJob.use
            Row(
                Modifier.fillMaxWidth()
                    .tap { AiJob.use = if (hit) AiJob.use - g.name else AiJob.use + g.name }
                    .padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                /* 左：人。多人的组把人数写在名字后面。 */
                Column(Modifier.weight(1f)) {
                    T(
                        g.name + if (g.members.size > 1) " · ${g.members.size} 人" else "",
                        size = 13, color = if (hit) s.ink else s.inkFaint, maxLines = 1,
                    )
                    val more = g.members.filter { it != g.name }
                    if (more.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        T(more.joinToString("、"), size = 10, color = s.inkFaint, maxLines = 1)
                    }
                }
                Spacer(Modifier.width(10.dp))
                /* 右：音色。现造的可以点进去改 —— 它只是一个描述，还没造出来；现成的那几副是音色库里的东西，这一页不该改它（要换就在上面那一列点别组）。 */
                if (g.desc.isNotBlank()) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, s.flame.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .tap { onEdit(g.name) }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        T("现造", size = 10, color = s.flame)
                        Spacer(Modifier.width(4.dp))
                        T("改", size = 10, color = s.flame)
                    }
                } else {
                    T(
                        g.voice.ifBlank { "对白那副" },
                        size = 11, color = if (hit) s.inkDim else s.inkFaint, maxLines = 1,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Tick(hit, "用", "不用")
            }
            if (g.desc.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                T(g.desc, size = 10, color = s.inkFaint, maxLines = 1)
                Spacer(Modifier.height(6.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.06f)))
        }

        if (p.drop.isNotEmpty()) {
            item(key = "dropHead") {
                Spacer(Modifier.height(14.dp))
                T("它判成不是人名的 ${p.drop.size} 个", size = 11, color = s.inkDim)
                Spacer(Modifier.height(2.dp))
                T(
                    "勾上「留下」：还是发出去，跟着对白那副音色念。不勾就是这次不用它们，表里不会多出这个人。",
                    size = 10, color = s.inkFaint,
                )
                Spacer(Modifier.height(4.dp))
            }
            items(p.drop, key = { "d" + it.name }) { d ->
                val held = d.name in AiJob.keep
                Row(
                    Modifier.fillMaxWidth()
                        .tap { AiJob.keep = if (held) AiJob.keep - d.name else AiJob.keep + d.name }
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    T(d.name, size = 12, color = if (held) s.ink else s.inkDim, modifier = Modifier.weight(1f))
                    T(d.why, size = 10, color = s.inkFaint, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    Tick(held, "留下", "不要")
                }
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("就用这些", onApply, BtnKind.PRIMARY, Modifier.weight(1f), enabled = on.isNotEmpty())
        Btn("退出", onQuit, BtnKind.GHOST, Modifier.weight(1f))
    }
}
