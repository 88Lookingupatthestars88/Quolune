package com.pagefold.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagefold.reader.App
import com.pagefold.reader.field.Settings
import com.pagefold.reader.kit.Btn
import com.pagefold.reader.kit.BtnKind
import com.pagefold.reader.kit.Hint
import com.pagefold.reader.kit.LocalSkin
import com.pagefold.reader.kit.Masthead
import com.pagefold.reader.kit.Ornament
import com.pagefold.reader.kit.SealMark
import com.pagefold.reader.kit.Sz
import com.pagefold.reader.kit.tap
import com.pagefold.reader.voice.Audition
import com.pagefold.reader.voice.Catalog
import com.pagefold.reader.voice.Voice
import com.pagefold.reader.voice.Why
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.pagefold.reader.kit.LocalListRoom

/** 试听。只有单句：挑一副音色、写一句话、点试听。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreviewScreen(
    s: Settings,
    app: App,
    list: androidx.compose.foundation.lazy.LazyListState,
) {
    val skin = LocalSkin.current
    val scope = rememberCoroutineScope()

    var custom by remember { mutableStateOf(app.box.custom()) }

    /* 池子：现在开着的声源底下的全部音色。 */
    val pool = remember(custom, s.enginesJson, com.pagefold.reader.voice.SysCache.rev) {
        Catalog.ours(s.engines, custom)
    }

    /* 一进这一页，手上就得先有一副音色。 */
    val want = remember(pool, s.defaultVoice) {
        pool.firstOrNull { it.name == s.defaultVoice } ?: pool.firstOrNull()
    }
    var pick by remember { mutableStateOf(want) }
    /* 跟音色页那一句是同一份。 */
    var text by remember(s.probeLine) { mutableStateOf(s.probeLine) }
    var style by remember { mutableStateOf(s.style) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    /*
* 这一页也能改这副音色怎么念，不用跳去音色页。
*/
    var rev by remember { mutableStateOf(0) }
    val probe = pick
    // 播没播上由 [Audition] 说了算，这一页不留副本。
    val playing = probe != null && Audition.playingId == probe.id
    val proto = probe?.let { protoOf(it, s.engines) }.orEmpty()
    val model = probe?.let { modelOf(it, s.engines) }.orEmpty()
    /** 这一副能调的所有项。调门单独摆在这一页上半截，不在「这一副怎么念」里。 */
    val allKnobs = if (probe == null) emptyList()
                   else com.pagefold.reader.field.Caps.of(proto, model, probe.kind)
    val wantsMood = com.pagefold.reader.field.Knob.MOOD in allKnobs
    val knobs = allKnobs.filter { it != com.pagefold.reader.field.Knob.MOOD }
    val savedTune = remember(probe?.id, s.speed, s.pitch, rev) {
        if (probe != null && app.vtune.has(probe.id)) app.vtune.of(probe.id)
        else com.pagefold.reader.field.Vt()
    }
    var draft by remember(probe?.id, rev) { mutableStateOf(savedTune) }
    val tuneDirty = draft != savedTune
    // 在这一页开关声源，手上这副可能就没了。只补这一种情况，第一帧不走这里。
    LaunchedEffect(pool) {
        val cur = pick
        if (cur == null || pool.none { it.id == cur.id }) pick = want
    }

    fun stop() {
        Audition.stop()
    }

    // 试听不随页面销毁，切到别的页照样念完

    fun say() {
        val v = pick ?: return
        if (text.isBlank()) return
        scope.launch {
            stop()
            busy = true
            err = null
            /* 这一句留到下次：音色页那边也用同一份。 */
            app.field.edit { it.copy(probeLine = text) }
            val clip = withContext(Dispatchers.IO) {
                runCatching {
                    app.synth.make(
                        s.copy(style = style.trim().ifBlank { s.style }), v, text,
                        com.pagefold.reader.book.Cue.of(text, null, null, style, !s.cue),
                        one = if (knobs.isEmpty()) null else draft,
                    )
                }
                    .getOrElse { err = Why.say(it, ""); null }
            }
            busy = false
            if (clip == null) return@launch
            val tune = if (probe != null && app.vtune.has(probe.id)) app.vtune.of(probe.id) else null
            val mute = if (knobs.isEmpty()) tune else draft
            if (Audition.play(v.id, clip.file.absolutePath, mute?.speed ?: 100, mute?.pitch ?: 100)) {
                app.synth.notePlayed(clip, text, v.name, trial = true)
            } else {
                err = "声音存下来了，播放器解不开这一段"
            }
        }
    }

    LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(bottom = LocalListRoom.current), contentPadding = PaddingValues(bottom = 26.dp)) {

        item {
            Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                Masthead(title = "选择你喜欢的声音", word = "听着舒服，就好。") {
                    SealMark("试听", 42.dp)
                }
                Ornament(Modifier.padding(horizontal = Sz.gutter).padding(top = 2.dp))
            }
        }

        // 音色
        item { BlockLabel("音色") }
        item {
            if (pool.isEmpty()) {
                Box(Modifier.padding(horizontal = Sz.gutter)) {
                    Hint("还没有可用的音色。到「定音」里打开一副音色，这里才有可选的。")
                }
            } else {
                // 点了哪一副，哪一副排到最前。这个顺序在 LazyRow 外面算，里面不能调 remember。
                val ordered = run {
                    val head = pool.filter { it.id == pick?.id }
                    head + pool.filterNot { it.id == pick?.id }
                }
                // 顺序变了还不够：这一排自己的滚动位置留在原处，
                // 挑中的那副可能就停在左边看不见的地方。把这一排拉回开头。
                val row = androidx.compose.foundation.lazy.rememberLazyListState()
                LaunchedEffect(pick?.id) { row.animateScrollToItem(0) }

                LazyRow(
                    state = row,
                    contentPadding = PaddingValues(horizontal = Sz.gutter),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ordered, key = { it.id }) { v ->
                        val on = v.id == pick?.id
                        val shape = RoundedCornerShape(skin.rChip)
                        Column(
                            Modifier
                                .clip(shape)
                                .background(if (on) skin.accentSoft else skin.surfaceHi)
                                .border(
                                    1.dp,
                                    if (on) skin.flame.copy(alpha = 0.72f) else skin.hairSoft,
                                    shape
                                )
                                .tap { pick = v }
                                .padding(horizontal = 13.dp, vertical = 9.dp)
                        ) {
                            Text(
                                v.name, fontSize = 13.sp,
                                color = if (on) skin.flame else skin.ink, maxLines = 1
                            )
                            if (v.desc.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    v.desc, fontSize = 11.sp,
                                    color = if (on) skin.flame.copy(alpha = 0.7f) else skin.inkFaint,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(96.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 试听一句
        item { BlockLabel("试听一句") }
        item {
            Box(Modifier.padding(horizontal = Sz.gutter)) {
                com.pagefold.reader.kit.Field(
                    value = text,
                    onChange = { text = it.take(160) },
                    placeholder = "写一句想听的",
                    singleLine = false,
                    maxLines = 5,
                    minHeight = 84.dp,
                )
            }
        }

        // 情绪。不认这一格的引擎不摆，摆了也只能是白按。
        if (wantsMood) run {
            item { BlockLabel("情绪") }
            item {
                Column(Modifier.padding(horizontal = Sz.gutter)) {
                    val customMood = style !in STYLES
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        (STYLES + "自定义").forEach { st ->
                            val customOption = st == "自定义"
                            val selected = if (customOption) customMood else style == st
                            val shape = RoundedCornerShape(skin.rChip)
                            Box(
                                Modifier
                                    .clip(shape)
                                    .background(if (selected) skin.flame else skin.surfaceHi)
                                    .border(
                                        1.dp,
                                        if (selected) Color.Transparent else skin.hairSoft,
                                        shape,
                                    )
                                    .tap {
                                        style = if (customOption) {
                                            if (customMood) style else ""
                                        } else {
                                            st
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 11.dp),
                            ) {
                                Text(
                                    st,
                                    fontSize = Sz.label.sp,
                                    color = if (selected) skin.onFlame else skin.inkDim,
                                )
                            }
                        }
                    }
                    if (customMood) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "自定义语气",
                            fontSize = Sz.micro.sp,
                            color = skin.inkFaint,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        val shape = RoundedCornerShape(skin.rChip)
                        Box(
                            Modifier.fillMaxWidth()
                                .clip(shape)
                                .background(skin.surfaceHi)
                                .border(1.dp, skin.hairSoft, shape)
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                        ) {
                            BasicTextField(
                                value = style,
                                onValueChange = { style = it.take(80) },
                                singleLine = false,
                                maxLines = 3,
                                textStyle = TextStyle(
                                    color = skin.ink,
                                    fontSize = Sz.label.sp,
                                    lineHeight = 19.sp,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        if (probe != null && knobs.isNotEmpty()) {
            item { BlockLabel("这一副怎么念") }
            item {
                Column(Modifier.padding(horizontal = Sz.gutter)) {
                    TuneRows(knobs, proto, model, draft) { draft = it }
                    if (tuneDirty) {
                        Spacer(Modifier.height(10.dp))
                        Btn(
                            "存下",
                            {
                                app.vtune.put(probe.id, draft)
                                rev++
                            },
                            BtnKind.GHOST,
                            Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        item {
            Column(Modifier.padding(horizontal = Sz.gutter, vertical = 18.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn(
                        if (busy) "合成中" else "试听",
                        { if (!busy) say() },
                        modifier = Modifier.weight(1f),
                        enabled = !busy && pick != null
                    )
                    if (playing || busy) {
                        Btn("停止", { stop(); busy = false }, BtnKind.GHOST)
                    }
                }
                err?.let {
                    Spacer(Modifier.height(10.dp))
                    Hint(it)
                }
            }
        }
    }
}

@Composable
private fun BlockLabel(name: String) {
    val s = LocalSkin.current
    Text(
        name, fontSize = 11.sp, color = s.inkFaint,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = Sz.gutter, end = Sz.gutter, top = 18.dp, bottom = 8.dp)
    )
}
