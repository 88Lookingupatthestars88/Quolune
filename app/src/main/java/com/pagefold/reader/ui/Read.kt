package com.pagefold.reader.ui

import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagefold.reader.kit.Glyph
import com.pagefold.reader.App
import com.pagefold.reader.book.BookMeta
import com.pagefold.reader.book.Cast
import com.pagefold.reader.book.Ban
import com.pagefold.reader.book.CastProfile
import com.pagefold.reader.book.Chapter
import com.pagefold.reader.book.Chapters
import com.pagefold.reader.book.Line
import com.pagefold.reader.book.Parse
import com.pagefold.reader.book.RuleCodec
import com.pagefold.reader.voice.AutoCast
import com.pagefold.reader.field.Settings
import com.pagefold.reader.field.TurnMode
import com.pagefold.reader.kit.Btn
import com.pagefold.reader.kit.BtnKind
import com.pagefold.reader.kit.IconBtn
import com.pagefold.reader.kit.LocalSkin
import com.pagefold.reader.kit.PickChip
import com.pagefold.reader.kit.Paper
import com.pagefold.reader.kit.T
import com.pagefold.reader.kit.tap
import com.pagefold.reader.kit.Wheel
import com.pagefold.reader.play.BookPlayer
import com.pagefold.reader.play.Feed
import com.pagefold.reader.play.Sleep
import com.pagefold.reader.voice.Catalog
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

// ───────────────────────── 书的骨架：章 → 段 → 块 ─────────────────────────

/** 眼睛停在哪。退出这一页时按它落盘。 */
private class EyePos {
    var on = false
    var ch = 0
    /** 这一章里的第几个字。 */
    var rel = 0
    var progress = 0f
    var no = 0
    /** 这一章叫什么（序、第七十章 一封信）。 */
    var name = ""
    var len = 1
}

private class Atlas(
    val text: String,
    val chStart: IntArray,
    val chEnd: IntArray,
    val chTitle: Array<String>,
    val pFrom: IntArray,
    val pTo: IntArray,
    val pCh: IntArray,
    val bFrom: IntArray,
    val bTo: IntArray,
    val bParaFrom: IntArray,
    val bParaTo: IntArray,
) {
    val bCount: Int get() = bFrom.size

    fun chOfAbs(abs: Int): Int {
        if (chStart.isEmpty()) return 0
        var lo = 0
        var hi = chStart.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (chStart[mid] <= abs) lo = mid else hi = mid - 1
        }
        return lo
    }

    fun pStartOf(ch: Int): Int {
        if (pCh.isEmpty()) return 0
        var lo = 0
        var hi = pCh.size
        while (lo < hi) {
            val m = (lo + hi) / 2
            if (pCh[m] < ch) lo = m + 1 else hi = m
        }
        return lo
    }

    fun pEndOf(ch: Int): Int {
        if (pCh.isEmpty()) return 0
        var lo = 0
        var hi = pCh.size
        while (lo < hi) {
            val m = (lo + hi) / 2
            if (pCh[m] <= ch) lo = m + 1 else hi = m
        }
        return lo
    }

    fun blockOf(abs: Int): Int {
        if (bCount == 0) return 0
        var lo = 0
        var hi = bCount - 1
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (bTo[mid] > abs) hi = mid else lo = mid + 1
        }
        return lo
    }

    companion object {
        /* 一块多大：一屏约七百字，取 700 字 / 5 段，比一屏矮。 */
        private const val BLOCK_CHARS = 700
        private const val BLOCK_PARAS = 5

        fun build(text: String, chapters: List<Chapter>): Atlas {
            val n = chapters.size
            val cs = IntArray(n)
            val ce = IntArray(n)
            val ct = Array(n) { "" }
            val pf = ArrayList<Int>(8192)
            val pt = ArrayList<Int>(8192)
            val pc = ArrayList<Int>(8192)
            val bf = ArrayList<Int>(1024)
            val bt = ArrayList<Int>(1024)
            val bp = ArrayList<Int>(2048)

            chapters.forEachIndexed { ci, c ->
                val a0 = c.start.coerceIn(0, text.length)
                val b0 = c.end.coerceIn(0, text.length)
                cs[ci] = a0
                ce[ci] = b0
                ct[ci] = c.title

                var head = -1
                var tail = -1
                var chars = 0
                var paras = 0
                var segFrom = -1

                fun shut() {
                    if (head >= 0 && tail > head) {
                        bf.add(head); bt.add(tail)
                        bp.add(segFrom); bp.add(pf.size)
                    }
                    head = -1; tail = -1; chars = 0; paras = 0; segFrom = -1
                }

                var p = a0
                while (p < b0) {
                    var nl = text.indexOf('\n', p)
                    if (nl < 0 || nl > b0) nl = b0
                    var a = p
                    var b = nl
                    while (a < b && text[a].isWhitespace()) a++
                    while (b > a && text[b - 1].isWhitespace()) b--
                    if (b > a) {
                        if (head < 0) { head = a; segFrom = pf.size }
                        tail = b
                        chars += b - a
                        paras++
                        pf.add(a); pt.add(b); pc.add(ci)
                        if (chars >= BLOCK_CHARS || paras >= BLOCK_PARAS) shut()
                    }
                    if (nl >= b0) break
                    p = nl + 1
                }
                shut()
            }

            return Atlas(
                text, cs, ce, ct,
                pf.toIntArray(), pt.toIntArray(), pc.toIntArray(),
                bf.toIntArray(), bt.toIntArray(),
                bp.filterIndexed { i, _ -> i % 2 == 0 }.toIntArray(),
                bp.filterIndexed { i, _ -> i % 2 == 1 }.toIntArray(),
            )
        }
    }
}

private class Slot<T>(var v: T? = null)

/**
 * 底色。选区与朗读高亮都由每一块自己画，父层那张表里的坐标可能已经过期。
 *
 * @param dotId 起点落在哪一块，[dotLocal] 是块内下标；cap 同。
 * @param order 块在屏上的先后。
 * @param markLo 正在念的那一句的原文范围，尾不含；−1 = 不在念。
 */
private class Inks(
    /** 起点：落在哪一块、块内第几个字。 */
    val dotId: Long,
    val dotLocal: Int,
    val capId: Long,
    val capLocal: Int,
    /** 正在念的那一句，原文范围，尾不含。 */
    val markLo: Int,
    val markHi: Int,
    val selColor: Color,
    val hlColor: Color,
) {
    val on: Boolean get() = dotLocal >= 0 && capLocal >= 0
    val marking: Boolean get() = markLo >= 0 && markHi > markLo

    /** 两头哪一头在书里靠前。按块的先后比，块内下标只在同一块时才用得上。 */
    val dotFirst: Boolean
        get() = if (dotId == capId) dotLocal <= capLocal
        else pieceOrder(dotId) <= pieceOrder(capId)

    /** 起点那一头的块序。 */
    val loOrd: Long get() = minOf(pieceOrder(dotId), pieceOrder(capId))

    /** 终点那一头的块序。 */
    val hiOrd: Long get() = maxOf(pieceOrder(dotId), pieceOrder(capId))
}

private class SelPiece(
    /** 这一块的身份。翻页那一档是「哪一章的第几页」，滚动那一档是块号取负。 */
    val id: Long,
    val laid: Laid,
    /** [laid] 里这一块的起点。 */
    val from: Int,
    /** 这一块盖住的全书范围，尾不含。 */
    val bookFrom: Int,
    val bookTo: Int,
    lay0: TextLayoutResult,
    box0: Rect,
) {
    /* 排版结果和位置都会变，做成状态：滚动时只重画，不重组整页。 */
    var lay by mutableStateOf(lay0)
    var box by mutableStateOf(box0)

    /** 这一块画出来的字数。页尾换行被掐掉了，可能比 `to - from` 短。 */
    val len: Int get() = lay.layoutInput.text.length

    /** 块内第 [i] 个字对应全书哪个字。只有复制和「从这里读」用得到。 */
    fun absOf(i: Int): Int = laid.abs(from + i.coerceIn(0, len))

    /**
     * 压着第 [i] 个字的手柄落在哪儿（窗口坐标）。[tail] = 取字框右沿。
     * [at] 是这一块此刻的框：滚动那一档由 [boxNow] 现算，不沿用上次布局记下的。
     * 零宽字符取不到字框时退回这一行，工具条要有个落点才画得出来。
     */
    fun handleAt(i: Int, tail: Boolean, at: Rect = box): Offset? {
        if (len <= 0) return null
        val k = i.coerceIn(0, len - 1)
        val r = runCatching { lay.getBoundingBox(k) }.getOrNull()
        if (r != null && r.right > r.left) {
            return Offset(at.left + if (tail) r.right else r.left, at.top + r.bottom)
        }
        val line = runCatching { lay.getLineForOffset(k) }.getOrNull() ?: return null
        val bot = runCatching { lay.getLineBottom(line) }.getOrNull() ?: return null
        val left = runCatching { lay.getLineLeft(line) }.getOrNull() ?: 0f
        val right = runCatching { lay.getLineRight(line) }.getOrNull() ?: left
        return Offset(at.left + if (tail) right else left, at.top + bot)
    }
}


/** 块在屏上的先后。翻页那一档按「章与页」，滚动那一档按块号。 */
private fun pieceOrder(id: Long): Long = if (id < 0) -id else id

private fun cellId(ch: Int, page: Int): Long =
    (ch.toLong() shl 32) or (page.toLong() and 0xffffffffL)

/** 一章排好的字。它是「长出来的」，不是一次排完的。 */
private class Laid(
    private val a: Atlas,
    private val ch: Int,
    private val style: TextStyle,
    private var marks: java.util.SortedMap<Int, String>?,
    private var tagColor: Color,
    /** 从第几段排到第几段（Atlas 的段索引）。默认整章。 */
    private val segFrom: Int = a.pStartOf(ch),
    private val segTo: Int = a.pEndOf(ch),
    /** 块首补不补一行章名。空 = 不补。 */
    private val title0: String = "",
    /** 「段间距」那一格：两段之间多空出来的高度，0 = 贴住。见 [gapSp]。 */
    private val paraGap: Int = 0,
) {
    private val sb = StringBuilder(1 shl 15)
    private val ss = ArrayList<Int>(512)
    private val sa = ArrayList<Int>(512)
    private val tf = ArrayList<Int>(32)
    private val tt = ArrayList<Int>(32)
    private val ta = ArrayList<Int>(32)
    private val gt = ArrayList<Int>(512)
    private val gn = ArrayList<Int>(512)

    /** 段间那条空行在这串字里的位置（[GAP] 那个字符的下标）。 */
    private val gaps = ArrayList<Int>(64)

    /** 段与段之间多空出来的高度（sp）。 */
    val gapSp: Float = paraGap.coerceIn(0, 40).toFloat()

    /** 那条空行里每一行的高度，是 [gapSp] 的一半。 */
    private val gapLineSp: Float get() = gapSp / 2f
    /** 每个签是不是「未识别出」。跟 tf/tt/ta 一一对应。 */
    private val tu = ArrayList<Boolean>(512)

    val headLen: Int
    private var k: Int
    private val stop: Int

    /** 全章都排完了。 */
    var built = false
        private set

    /** 章名那一段在原文里的起点。排版把它写成标题，正文那一段不排。 */
    private var leadFrom = -1

    /** 这一章在全书里的起点。 */
    val chapterStart: Int get() = a.chStart.getOrElse(ch) { 0 }

    /** 这一章从第几个段到第几个段（滚动那一档用一小块）。 */
    init {
        var s0 = segFrom.coerceIn(0, a.pFrom.size)
        val e0 = segTo.coerceIn(s0, a.pFrom.size)
        var t = title0.trim()
        /* 这一块前面写不写章名。整章排版时 t 是空的，章首那一行常就是章名。 */
        if (t.isEmpty() && s0 == a.pStartOf(ch) && s0 < e0) {
            t = a.chTitle.getOrElse(ch) { "" }.trim()
        }
        if (t.isNotEmpty()) {
            sb.append(t).append("\n\n")
            /* 正文第一段就是这行章名，别再排一遍（否则屏幕上两行标题）。 */
            if (s0 < e0) {
                val ct = a.text.substring(
                    a.pFrom[s0].coerceIn(0, a.text.length),
                    a.pTo[s0].coerceIn(0, a.text.length)
                ).trim()
                if (ct == t || (ct.length in 8..60 && ct.endsWith(t))) {
                    leadFrom = a.pFrom[s0]
                    s0++
                }
            }
        }
        k = s0
        stop = e0
        headLen = sb.length
    }

    /** 排好的那串字现在有多长。 */
    val len: Int get() = sb.length

    /** 整本书的原文。核对换算时用。 */
    val atlasText: String get() = a.text

    /** 已经排到第几个段（相对块首）。 */
    val segDone: Int get() = k - segFrom

    /** 再长 n 个字符（或者长到全章排完）。 */
    fun grow(n: Int) {
        var guard = 0
        while (!built && sb.length < n && guard++ < 100_000) step()
    }

    /** 整章排完。只有「退到上一章最后一页」这种一次性动作才该叫它。 */
    fun growAll() {
        var guard = 0
        while (!built && guard++ < 100_000) step()
    }

    private fun step() {
        if (k >= stop) { built = true; return }
        if (sb.length > headLen) {
            /* 段间那条空行：一个换行收掉上一段，再单起一段只放一个零宽字符。 */
            sb.append('\n')
            if (gapSp > 0f) {
                gaps.add(sb.length)
                sb.append(GAP)
                sb.append('\n')
            }
        }
        val p0 = a.pFrom[k]
        val p1 = a.pTo[k]
        sb.append(INDENT)
        ss.add(sb.length)
        sa.add(p0)
        gt.add(tf.size)
        /* 名字签挂在每一句的引号前，不挂在段首。 */
        if (marks == null || marks!!.isEmpty() || p1 <= p0) {
            gn.add(0)
            sb.append(a.text, p0, p1)
        } else {
            var cur = p0
            var n = 0
            for (e in marks!!.subMap(p0, p1)) {
                val at = e.key
                if (at < cur) continue
                sb.append(a.text, cur, at)
                tf.add(sb.length)
                tu.add(e.value == UNKNOWN)
                sb.append(e.value).append('·')
                tt.add(sb.length)
                ta.add(at)
                cur = at
                n++
            }
            sb.append(a.text, cur, p1)
            gn.add(n)
        }
        k++
        if (k >= stop) built = true
    }

    /** 点到的这一格落在哪个名字签上。不在任何签上就是 null。 */
    fun tagAt(r: Int): Int? {
        /* 签子的位置是递增的，二分找最后一个 from <= r 的。 */
        var lo = 0
        var hi = tf.size - 1
        while (lo <= hi) {
            val m = (lo + hi) / 2
            if (tf[m] <= r) lo = m + 1 else hi = m - 1
        }
        val i = hi
        if (i < 0) return null
        return if (r < tt[i]) ta[i] else null
    }

    /** 从 [r0] 往后跳过段间的换行与空行，落在下一个真正的字上。 */
    fun skipGaps(r0: Int): Int {
        var r = r0.coerceIn(0, sb.length)
        while (r < sb.length && (sb[r] == '\n' || sb[r] == GAP)) r++
        return r
    }

    /** 原文位置 → 排好的那串字里的位置。 */
    fun rendered(abs: Int): Int {
        if (sa.isEmpty()) return 0
        /* 章名那一段没排进正文，回它自己那一段；落到第一段头上就成了念章名、亮正文。 */
        if (leadFrom >= 0 && abs < sa[0]) {
            return (abs - leadFrom).coerceIn(0, headLen - 2)
        }
        if (abs <= sa[0]) return ss[0]
        var lo = 0
        var hi = sa.size - 1
        while (lo < hi) {
            val m = (lo + hi + 1) / 2
            if (sa[m] <= abs) lo = m else hi = m - 1
        }
        var r = ss[lo] + (abs - sa[lo])
        if (lo < gt.size) {
            var i = gt[lo]
            val end = i + gn[lo]
            while (i < end) {
                if (ta[i] < abs) r += tt[i] - tf[i]
                i++
            }
        }
        return r.coerceIn(0, sb.length)
    }

    /** 排好的那串字里的位置 → 原文位置。 */
    fun abs(r: Int): Int {
        if (ss.isEmpty()) return 0
        tagAt(r)?.let { return it }
        /* 落在页首那一行章名上：它不排进正文，位置回到章名那一段的起点。 */
        if (r < headLen) return if (leadFrom >= 0) leadFrom else sa[0]
        var lo = 0
        var hi = ss.size - 1
        while (lo < hi) {
            val m = (lo + hi + 1) / 2
            if (ss[m] <= r) lo = m else hi = m - 1
        }
        var shift = 0
        if (lo < gt.size) {
            var i = gt[lo]
            val end = i + gn[lo]
            while (i < end) {
                if (tf[i] < r) shift += tt[i] - tf[i]
                i++
            }
        }
        return (sa[lo] + (r - ss[lo] - shift)).coerceAtLeast(0)
    }

    // 全书位置 [abs] → 章内第几个字。存档、[Feed]、切句用的都是章内偏移。
    fun relIn(r: Int): Int {
        val base = a.chStart.getOrElse(ch) { 0 }
        val end = a.chEnd.getOrElse(ch) { base }
        return (abs(r) - base).coerceIn(0, (end - base).coerceAtLeast(0))
    }

    /** 第一个位置 ≥ [r] 的空行下标（[gaps] 是递增的，二分）。 */
    private fun gapFrom(r: Int): Int {
        var lo = 0
        var hi = gaps.size
        while (lo < hi) {
            val m = (lo + hi) / 2
            if (gaps[m] < r) lo = m + 1 else hi = m
        }
        return lo
    }

    /** 切出 [from, to) 这一段，连样式一起带上。 */
    fun slice(from: Int, to: Int): AnnotatedString {
        var s0 = from.coerceIn(0, sb.length)
        var s1 = to.coerceIn(s0, sb.length)
        while (s1 > s0 && sb[s1 - 1] == '\n') s1--
        /* 尾巴上正好是一条段间空行时，整条掐掉。 */
        if (s1 - 2 >= s0 && sb[s1 - 1] == GAP && sb[s1 - 2] == '\n') s1 -= 2
        if (s1 <= s0) return AnnotatedString("")
        val sub = sb.substring(s0, s1)
        return buildAnnotatedString {
            append(sub)
            /* 段间距写在这几条空行自己的段落样式上。 */
            val gs = ParagraphStyle(
                lineHeight = gapLineSp.sp,
                lineHeightStyle = LineHeightStyle(
                    LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None,
                ),
            )
            var gi = gapFrom(s0)
            while (gi < gaps.size && gaps[gi] < s1) {
                val g = gaps[gi] - s0
                /* 样式连后面那个换行一起盖。 */
                val e = (g + 2).coerceAtMost(s1 - s0)
                if (e > g) {
                    /* 这个零宽字符自己极小：给它 19sp 的字号，这一行至少一个字高。 */
                    addStyle(SpanStyle(fontSize = 1.sp), g, e)
                    addStyle(gs, g, e)
                }
                gi++
            }

            /* 章名那一段放大加粗。范围夹在本段里，越界会让 addStyle 抛。 */
            val hEnd = (headLen - 2 - s0).coerceAtMost(s1 - s0)
            if (headLen > 2 && s0 < headLen - 2 && hEnd > 0) {
                addStyle(
                    SpanStyle(fontSize = style.fontSize * 1.34f, fontWeight = FontWeight.Bold),
                    0, hEnd,
                )
            }
            /* 签子要一眼看得见：0.78 倍、加粗、满朱色。 */
            val c = if (tagColor == Color.Unspecified) Color(0xFF8C3A2E) else tagColor
            /* 「未识别出」压淡一档：它是一个待办，不该跟真的名字一样抢眼。 */
            val mute = c.copy(alpha = 0.48f)
            for (i in tf.indices) {
                val f = tf[i]
                if (f >= s1) break
                val t = tt[i]
                if (t <= s0) continue
                addStyle(
                    SpanStyle(
                        fontSize = style.fontSize * 0.78f,
                        fontWeight = FontWeight.Bold,
                        color = if (i < tu.size && tu[i]) mute else c,
                        letterSpacing = androidx.compose.ui.unit.TextUnit(
                            0.4f, androidx.compose.ui.unit.TextUnitType.Sp
                        ),
                    ),
                    (f - s0).coerceAtLeast(0), (t - s0).coerceAtMost(s1 - s0),
                )
            }
        }
    }
}

private const val INDENT = "\u3000\u3000"

/** 段与段之间那条空行里放的字符。 */
private const val GAP = '\u200B'

/** 开着「标出谁在说话」、可这一句没认出人来时，挂的那个签。 */
private const val UNKNOWN = "没认出"

/** 「读的时候标出谁在说话」那一遍最多算这么多字。一章五十万字时整章扫完要几十秒，眼前这几页早翻过去了。 */
private const val MARK_CAP = 150_000

/** 一上来先切几页。够铺满第一屏。 */
private const val FIRST = 6

/** 一帧最多切几页。再多这一帧就跟不上手指了。 */
private const val PER_FRAME = 6

/** 眼前这一页往后备多少页。往前是整章，落到最后一页得先知道一共几页。 */
private const val AHEAD = 100

/** 页表留几个章。 */
private const val KEEP_CH = 18

/** 站在这几页以内就先把上一章整章切完：往回翻才不用等。 */
private const val BACK_URGENT = 4

/** 翻页那一档屏上的三格：前一页、这一页、后一页。 */
private data class Trio(
    val prev: Pair<Int, Int>?,
    val at: Pair<Int, Int>,
    val next: Pair<Int, Int>?,
)

private class Pg(val start: Int, val end: Int, val lines: Int = 0)

/** 真正拿去画的那串字：掐掉页尾的换行。 */
private fun pageBody(loom: Laid, from: Int, to: Int): AnnotatedString = loom.slice(from, to)

/**
* 接着往下切页。
*
* @param from0  从这串字里的哪个位置接着切（第一次传 0）
* @param maxNew 这一趟最多再切几页
* @return 下一次该从哪儿接着切；等于 text.length 就是切完了
*/
private fun splitInto(
    m: TextMeasurer,
    loom: Laid,
    style: TextStyle,
    w: Int,
    h: Int,
    out: MutableList<Pg>,
    from0: Int,
    maxNew: Int,
    ss: List<com.pagefold.reader.book.Sentence>? = null,
): Int {
    if (loom.len <= 0 && loom.built) {
        if (out.isEmpty()) out.add(Pg(0, 0))
        return 0
    }
    if (w <= 0 || h <= 0) {
        loom.growAll()
        out.add(Pg(0, loom.len))
        return loom.len
    }

    val cs = Constraints(maxWidth = w)
    var from = from0.coerceIn(0, loom.len)
    var added = 0
    while (added < maxNew) {
        /* 先保证手上这 700 字排出来了。 */
        loom.grow(from + 700)
        val total = loom.len
        if (from >= total) break
        // 段与段之间那个换行、还有那条空行，上一页已经用掉了，页首不该再吃一遍。
        from = loom.skipGaps(from)
        if (from >= total) break

        var span = 700
        var page: Pg? = null
        while (page == null) {
            loom.grow(from + span)
            val total2 = loom.len
            val upto = (from + span).coerceAtMost(total2)
            val piece = loom.slice(from, upto)
            val lay = runCatching {
                m.measure(piece, style = style, constraints = cs)
            }.getOrNull()
            if (lay == null) {
                loom.growAll()
                out.add(Pg(from, loom.len, 0))
                return loom.len
            }

            // 这一页能完整放下几行。行底超过 h 的不算。
            var use = -1
            while (use + 1 < lay.lineCount && lay.getLineBottom(use + 1) <= h) use++

            val atEnd = upto >= total2
            if (use < 0 && !atEnd && span < 65536) {
                // 一行都放不下，是这段前缀太短，不是页面太矮。
                span *= 2
                continue
            }
            if (use + 1 >= lay.lineCount && !atEnd && span < 65536) {
                // 前缀用光了还没填满一页，得再多给一点才能算出这一页收在哪儿。
                span *= 2
                continue
            }
            if (use < 0) use = 0

            /* 落点取第 use 行的可见行尾：visibleEnd = true 把行尾的换行和空白掐掉。 */
            var e = from + lay.getLineEnd(use, visibleEnd = true)
            if (e <= from) e = (from + 1).coerceAtMost(total2)

            /* 落到「真正要画的那串字」自己的排版上。 */
            var guard = 0
            while (guard++ < 6) {
                val body = pageBody(loom, from, e)
                val t2 = runCatching {
                    m.measure(body, style = style, constraints = cs)
                }.getOrNull()
                if (t2 == null || t2.lineCount <= 0) {
                    page = Pg(from, e, 1)
                    break
                }
                // 这段字自己排下来，最后一条底边还落在 h 之内的行是第几行。
                var fit = -1
                while (fit + 1 < t2.lineCount && t2.getLineBottom(fit + 1) <= h) fit++
                if (fit == t2.lineCount - 1) {
                    // 全放得下。就收到这里，行数按它自己数的来，画的时候按这个数收住。
                    page = Pg(from, e, t2.lineCount)
                    break
                }
                if (fit < 0) {
                    // 一行都放不下（页高比一行还矮），收一个字，宁可留白，不许丢字。
                    page = Pg(from, (from + 1).coerceAtMost(total2), 1)
                    break
                }
                val cut = from + t2.getLineEnd(fit, visibleEnd = true)
                e = if (cut > from) cut.coerceAtMost(total2)
                else (from + 1).coerceAtMost(total2)
            }
            if (page == null) page = Pg(from, e, 0)
            /* 页尾落在句子中间：把这一句整个挪到下一页。整句比一页还长时不动。 */
            if (ss != null && page.end > page.start && page.end >= loom.headLen) {
                val rel = loom.abs(page.end) - loom.chapterStart
                if (rel >= 0) {
                    val si = com.pagefold.reader.book.Sentences.at(ss, rel)
                    val one = ss.getOrNull(si)
                    if (one != null && rel > one.srcStart && rel < one.srcEnd) {
                        val at = loom.rendered(loom.chapterStart + one.srcStart)
                        if (at > page.start && at < page.end) {
                            val body = pageBody(loom, page.start, at)
                            val t3 = runCatching {
                                m.measure(body, style = style, constraints = cs)
                            }.getOrNull()
                            page = Pg(page.start, at, if (t3 != null && t3.lineCount > 0) t3.lineCount else page.lines)
                        }
                    }
                }
            }
        }
        out.add(page)
        added++
        from = page.end
    }
    return from
}

/** 排好的章留着，翻回来直接用。 */
private class ChapterCache(
    private val a: Atlas,
    private val style: TextStyle,
    private val w: Int,
    private val h: Int,
    private val measurer: TextMeasurer,
    /** 「段间距」那一格。它变了，排好的页和页数全变，缓存得跟着换一份。 */
    private val paraGap: Int,
) {
    private val lays = LinkedHashMap<Int, Laid>()

    /** 已经切出来的页。会长，不是一次切完。 */
    private val pgs = LinkedHashMap<Int, ArrayList<Pg>>()
    /** 这一章的页已经切到章尾。 */
    private val done = HashSet<Int>()
    /** 每章已经切到第几个字。 */
    private val at = HashMap<Int, Int>()

    /** 页表长了一点。读它的地方靠这个跟着刷新。 */
    var ver by mutableIntStateOf(0)
        private set

    /** 页表被丢过几次。页表和页码一起没了，读页的地方拿它当信号重新落位。 */
    var resets by mutableIntStateOf(0)
        private set

    /**
     * 页表被丢之前眼睛停在哪（全书偏移）。丢页表不动它，
     * 重排之后拿它把页码找回来。
     */
    var eyeAbs: Int = -1

    /** 名字签：按章取。上下滚那一档一屏跨几章。 */
    var marksOf: ((Int) -> java.util.SortedMap<Int, String>?)? = null
        private set

    /** 这一章的行表。切页按句界对齐时用。 */
    var sentOf: ((Int) -> List<Line>?)? = null

    /** 每章各句的起点，按章缓存。 */
    private val sents = HashMap<Int, List<com.pagefold.reader.book.Sentence>>()

    fun sentList(ch: Int): List<com.pagefold.reader.book.Sentence>? {
        sents[ch]?.let { return it }
        val lines = sentOf?.invoke(ch) ?: return null
        if (lines.isEmpty()) return null
        val ss = runCatching { com.pagefold.reader.book.Sentences.of(lines) }.getOrDefault(emptyList())
        if (ss.isEmpty()) return null
        if (sents.size > 8) sents.clear()
        sents[ch] = ss
        return ss
    }

    /**
     * 换一次签子来源。[sig] 是这个闭包的「第几版」（算完一章、开关换了都会变）。
     *
     * 逐章比对签表，只丢真变了的那一章。整本一起丢的话，眼前这一章的页表也没了，
     * 页码会先被按到剩几页的地方，等补页追上才落回去。
     *
     * @param keepCh 眼睛停在哪一章。它被丢了就一次切回原页数
     */
    fun tags(sig: Int, f: ((Int) -> java.util.SortedMap<Int, String>?)?, keepCh: Int = -1) {
        if (tagSig == sig && markSet) return
        tagSig = sig
        markSet = true
        marksOf = f
        /* 丢之前先记下眼前这一章有几页。 */
        val want = if (keepCh >= 0) pgs[keepCh]?.size ?: 0 else 0
        (pgs.keys + lays.keys).toList().forEach { k ->
            val now = f?.invoke(k)
            /* 同一份签表就是没变。算完一章，Marks 换一份新的。 */
            if (tagRef[k] === now) return@forEach
            tagRef[k] = now
            dropOne(k)
        }
        if (want > 0 && keepCh !in done) grow(keepCh, want, Int.MAX_VALUE)
    }

    /** 丢掉一章排好的东西。下次读到它时按现在的签子重排。 */
    private fun dropOne(k: Int) {
        lays.remove(k)
        pgs.remove(k)
        at.remove(k)
        done.remove(k)
        sents.remove(k)
        ver++
        resets++
    }

    /** 每一章上一次用的是哪一份签表，用来认出「这一章变了」。 */
    private val tagRef = HashMap<Int, java.util.SortedMap<Int, String>?>()

    private var tagSig = Int.MIN_VALUE
    private var markSet = false

    var tagColor: Color = Color.Unspecified

    fun laid(ch: Int): Laid {
        lays[ch]?.let { return it }
        val m = marksOf?.invoke(ch)
        /* 整章那块只建壳，不排。翻到哪页长到哪页，见 [Laid.grow]。 */
        val v = Laid(a, ch, style, m, tagColor, paraGap = paraGap)
        if (lays.size > 18) {
            val first = lays.keys.firstOrNull()
            if (first != null && first != ch) lays.remove(first)
        }
        lays[ch] = v
        return v
    }

    /** 现在能画的那几页。第一次读它的时候先切一页。 */
    fun pages(ch: Int): List<Pg> {
        ver
        val got = pgs[ch]
        if (got != null && got.isNotEmpty()) return got
        grow(ch, 1)
        return pgs[ch] ?: ArrayList<Pg>(1).apply { add(Pg(0, 0)) }
    }

    /** 补到 [want] 页。一次最多切 [PER_FRAME] 页，返回这一趟切了几页。 */
    fun ensure(ch: Int, want: Int): Int {
        ver
        if (ch in done) return 0
        if ((pgs[ch]?.size ?: 0) >= want) return 0
        return grow(ch, want)
    }

    /** 这一章切到章尾了没有。 */
    fun allPages(ch: Int): Boolean = ch in done

    /** 已切出来的第 [i] 页。不触发切页，只读。 */
    fun pageAt(ch: Int, i: Int): Pg? = pgs[ch]?.getOrNull(i)

    /** 这一章已经切出几页。不触发切页。 */
    fun pageTotal(ch: Int): Int = pgs[ch]?.size ?: 0

    /** 这一章「排好的那串字」里 [absInLaid] 落在第几页。只认已切出来的页。 */
    fun pageOf(ch: Int, absInLaid: Int): Int {
        ver
        pages(ch)
        val list = pgs[ch] ?: return 0
        var i = 0
        for (k in list.indices) if (list[k].start <= absInLaid) i = k else break
        return i.coerceIn(0, (list.size - 1).coerceAtLeast(0))
    }

    /**
     * 把这一章切到盖住 [absInLaid] 为止。
     *
     * @return 已经盖住了就 true；还得再切一轮就 false，下一帧接着调。
     */
    fun reach(ch: Int, absInLaid: Int): Boolean {
        ver
        pages(ch)
        val list = pgs[ch] ?: return true
        val last = list.lastOrNull() ?: return true
        if (ch in done || last.end > absInLaid) return true
        grow(ch, list.size + 1)
        return false
    }

    /**
     * 接着切页。一次最多 [cap] 页，剩下的下一帧再来。
     *
     * @param cap 这一趟的页数上限。重排眼前这一章时传大数，一次切满
     */
    private fun grow(ch: Int, want: Int, cap: Int = PER_FRAME): Int {
        if (ch in done) return 0
        val loom = laid(ch)
        val list = pgs.getOrPut(ch) { ArrayList<Pg>(64) }
        var from = at[ch] ?: 0
        var n = 0
        val ss = sentList(ch)
        while (ch !in done && list.size < want && n < cap) {
            from = splitInto(measurer, loom, style, w, h, list, from, 1, ss)
            at[ch] = from
            n++
            /* 全章排完、页也切到头了，才算这一章切完。 */
            if (loom.built && from >= loom.len) {
                done += ch
                if (list.isEmpty()) list.add(Pg(0, loom.len))
            }
        }
        if (n > 0) {
            trim(ch)
            ver++
        }
        return n
    }

    /** 页表只留这么多个章。再多就把最早进表的那个丢掉。 */
    private fun trim(ch: Int) {
        if (pgs.size <= KEEP_CH) return
        val first = pgs.keys.firstOrNull { it != ch } ?: return
        pgs.remove(first); at.remove(first); done.remove(first); lays.remove(first)
    }

    /** 替邻章铺第一屏。不替它切整章：邻章要是很长，翻过去不该等。 */
    fun warmOne(k: Int) {
        if (k in 0 until a.chStart.size) {
            laid(k)
            ensure(k, FIRST)
        }
    }
}

private fun sigOf(style: TextStyle, w: Int, h: Int, paraGap: Int): String =
    "${style.fontSize.value}|${style.lineHeight.value}|$w|$h|$paraGap"

// ───────────────────────── 阅读页 ─────────────────────────

@Composable
fun ReadScreen(
    book: BookMeta,
    settings: Settings,
    app: App,
    onBack: () -> Unit,
    /** 落好位之后直接开口念。只做一次。 */
    autoPlay: Boolean = false,
) {
    val s = LocalSkin.current
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()

    val full by produceState<String?>(null, book.id) {
        value = withContext(Dispatchers.IO) { app.shelf.read(book.id) }
    }
    // 目录要切五万行，每次打开都重跑就是「载入极慢」的根。切一次，落盘，下次直接读。
    val chapters by produceState<List<Chapter>>(emptyList(), full, book.id) {
        val t = full
        value = if (t == null) emptyList() else withContext(Dispatchers.IO) { Chapters.of(app, book, t) }
        /* 切出来的章数跟架上记的对不上就回写一次：架上不能写一套、书里是另一套。 */
        if (value.isNotEmpty()) app.shelf.setChapters(book.id, value.size)
    }
    /* 每章在书里叫第几章。「序」占着目录第一个位置，但它不是第 1 章，页脚、书架、听书台都读这一份。 */
    val chNos = remember(chapters) { com.pagefold.reader.book.ChapterNo.of(chapters) }

    val atlas by produceState<Atlas?>(null, full, chapters) {
        val t = full
        value = if (t == null || chapters.isEmpty()) null
        else withContext(Dispatchers.Default) { Atlas.build(t, chapters) }
    }

    /*
     * 传进来的那份是书房那一刻的快照。按盘上记的再读一次：
     * 退出再进来要落在真正停下的地方，而不是书房列表建起来那一刻的地方。
     */
    val meta0 = remember(book.id) { app.shelf.find(book.id) ?: book }
    var ch by remember(book.id) { mutableIntStateOf(meta0.chapterIndex) }
    // 上次读到哪儿，存的是这一章里的第几个字。字偏移不能当页号用。
    var restoreAt by remember(book.id) { mutableIntStateOf(meta0.charOffset) }
    /* 打开时的位置。存一份不动，restoreAt 会被翻页消费掉。 */
    val startOffset = remember(book.id) { meta0.charOffset }
    /*
     * 这一回听到哪一句（章、章内第几个字）。按播放时接着它念，不存盘。
     * 页面上没有它（翻走了）就从这一页第一个字起。
     */
    var lastHeard by remember(book.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    /* 眼睛停在哪儿。见 [EyePos]。 */
    val eye = remember(book.id) { EyePos() }
    /* 别处点了「跳到这一章的某个字」：章内偏移，−1 = 没有请求。 */
    var wantAt by remember(book.id) { mutableIntStateOf(-1) }
    /* 从「没认出」跳过来的那一句，绝对偏移。负 = 不闪。 */
    var flashFrom by remember(book.id) { mutableIntStateOf(-1) }
    var flashTo by remember(book.id) { mutableIntStateOf(-1) }
    /* 只有从「没认出」点过来才闪。一进书按存档落位那一下不该闪。 */
    var jumpFlash by remember(book.id) { mutableStateOf(false) }
    LaunchedEffect(flashFrom) {
        if (flashFrom < 0) return@LaunchedEffect
        delay(1600)
        flashFrom = -1
        flashTo = -1
    }
    var page by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(1) }

    /* 耳朵落在哪儿。播着的时候以 [BookPlayer.flow] 为准，停着的时候这一对说话。 */
    var earCh by remember(book.id) {
        mutableIntStateOf(
            BookPlayer.seat?.takeIf { it.id == book.id }?.chapter
                ?: if (book.heard) book.hearCh else -1
        )
    }
    var earOff by remember(book.id) {
        mutableIntStateOf(
            BookPlayer.seat?.takeIf { it.id == book.id }?.src
                ?: if (book.heard) book.hearOff else -1
        )
    }
    // 翻法切换时用来强制「重新落位」一次，见下面那个 LaunchedEffect。
    var modeTick by remember { mutableIntStateOf(0) }

    /*
     * 等目录到位再落位。带 autoPlay 进来的是「继续听」：落在耳朵那一处。
     * 不带的时候落在眼睛那一处（阅读位置）。
     */
    LaunchedEffect(chapters.size) {
        if (chapters.isNotEmpty()) {
            val heard = autoPlay && earCh in 0 until chapters.size && earOff >= 0
            ch = (if (heard) earCh else meta0.chapterIndex).coerceIn(0, chapters.size - 1)
            restoreAt = if (heard) earOff else meta0.charOffset
        }
    }

    /* 退出这一页时按眼睛停的地方落一次盘。 */
    DisposableEffect(book.id) {
        onDispose {
            if (eye.on) {
                runCatching { app.shelf.touch(book.id, eye.ch, eye.rel, eye.progress, eye.no, eye.name) }
            }
        }
    }

    var desk by remember { mutableStateOf(false) }
    var toc by remember { mutableStateOf(false) }
    var bookSet by remember { mutableStateOf(false) }
    var castOpen by remember { mutableStateOf(false) }
    /** 点开的那个名字签（那一段的全书偏移）。null = 没开。 */
    var whoAbs by remember { mutableStateOf<Int?>(null) }
    /* 顶上那条横幅点进来的：这一页要把派角纸撑开。 */
    LaunchedEffect(com.pagefold.reader.voice.AiJob.wantCast) {
        if (com.pagefold.reader.voice.AiJob.wantCast) {
            com.pagefold.reader.voice.AiJob.wantCast = false
            com.pagefold.reader.voice.AiJob.show()
            bookSet = false
            castOpen = true
        }
    }
    var rateOpen by remember { mutableStateOf(false) }
    var timerOpen by remember { mutableStateOf(false) }
    var stopOpen by remember { mutableStateOf(false) }

    var armed by remember(book.id) { mutableStateOf(false) }
    // 这一回有没有按存档落好位。落好之前正文不画。
    var placed by remember(book.id) { mutableStateOf(false) }
    var settled by remember(book.id) { mutableStateOf(false) }
    var cacheRef by remember { mutableStateOf<ChapterCache?>(null) }
    // 刚拖过进度条：这几秒不跟着念的位置滚。
    var quietUntil by remember { mutableLongStateOf(0L) }
    // 最近一次滑动结束的时刻。「滑一下顺手把控制条带出来」就是没有这一格的后果。
    var scrollAt by remember { mutableLongStateOf(0L) }
    // 收选区那一刻的时间戳。同一次抬手里别的点击不处理。
    var shutAt by remember { mutableLongStateOf(0L) }
    /* 最近一次翻页的时刻。翻页的抬手不算点空白。 */
    var flipAt by remember { mutableLongStateOf(0L) }
    /* 控制条顶边在窗口里的位置。收起时是 [Float.MAX_VALUE]，正文不用给它让位。 */
    var deskTopWin by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    /*
     * 从后台回来、翻法切换、手指松手：都要按耳朵重新对一次。
     * 跟读那条循环只认「句子变了」，状态没变就永远不动，所以得有个数把它叫醒。
     */
    var alignTick by remember { mutableIntStateOf(0) }

    /* 身份 → 这一块在屏幕上的样子。选区的底色和手柄全按它算。 */
    val pieces = remember { androidx.compose.runtime.mutableStateMapOf<Long, SelPiece>() }
    /* 正文的选区。放在 [putPiece] 前面：重排要按它决定收不收。 */
    val sel = remember(book.id) { Sel { id, i -> pieces[id]?.absOf(i) ?: -1 } }
    /* 块的位置或排版换过就加一，底色与手柄跟着重算。 */
    fun putPiece(k: Long, p: SelPiece?) {
        if (p == null) {
            pieces.remove(k)
            return
        }
        val old = pieces[k]
        /*
         * 换了排版或换了段落范围就整块换掉：块内下标记的是旧排版，留着就指到别的字上。
         * 滚动时块被回收再画出来，内容一样的两份换掉不影响下标，所以不在这里收选区。
         */
        if (old == null || old.laid !== p.laid || old.from != p.from) {
            pieces[k] = p
        } else {
            old.lay = p.lay
            old.box = p.box
        }
    }
    // 程序自己发起的滚动，别当成用户手动划走。
    var autoScroll by remember { mutableStateOf(false) }
    var listTop by remember { mutableFloatStateOf(0f) }
    var userMoved by remember { mutableStateOf(false) }

    var castVer by remember { mutableIntStateOf(0) }
    // 刚改过音色或调门。这一趟要按新音色重念，并且从正在念的那一句接上。
    var recue by remember { mutableStateOf(false) }
    var bookNow by remember { mutableStateOf(book) }

    /** 这一本真正会用的音色、调门。界面写的和念出来的是同一份。 */
    val castNow = remember(
        bookNow.castJson, settings.castJson, settings.narratorVoice, settings.defaultVoice,
        settings.engines, settings.mimoKey, castVer,
    ) {
        profileOf(app, bookNow, com.pagefold.reader.field.Tune.apply(settings, bookNow.tuneJson))
    }

    /** 定音那一套为底，这本书自己的改动盖上去。整页所有「读法」都看这一个。 */
    val effNow = remember(settings, bookNow.tuneJson) {
        com.pagefold.reader.field.Tune.apply(settings, bookNow.tuneJson)
    }

    var sleepLeft by remember { mutableIntStateOf(Sleep.leftSec()) }
    /* 这一本的念速从它自己的档案里读回来。手上的 book 可能是进这一页之前的快照，按 id 再取一次。 */
    var bookRate by remember(book.id) {
        val saved = app.shelf.find(book.id)?.rate ?: book.rate
        mutableIntStateOf(saved.takeIf { it in 50..300 } ?: 0)
    }
    LaunchedEffect(bookNow.rate) {
        val r = bookNow.rate
        if (r in 50..300 && r != bookRate) bookRate = r
    }

    /** 备货在后台自己跑，界面只读它的实况。别的书在备时不当自己这一本。 */
    val prepAll by com.pagefold.reader.play.Prep.flow.collectAsState()
    val prep = prepAll.takeIf { it.book == book.id }

    val bar = remember { BookBar2() }
    val list = rememberLazyListState()

    /* 正文那一层在窗口里的起点。手柄按窗口坐标画。 */
    var rootAt by remember { mutableStateOf(Offset.Zero) }
    /* 阅读页的宽度。工具条按它夹在屏幕里。 */
    var rootW by remember { mutableFloatStateOf(0f) }
    /* 整个阅读页的高度。翻页那一档没有 LazyColumn，拖到边缘按它判。 */
    var screenH by remember { mutableFloatStateOf(0f) }
    /* 选中工具条自己占的那块，窗口坐标。点在它身上不算点空白。 */
    var barRect by remember { mutableStateOf(Rect.Zero) }
    /* 选区那层判「点了一下」用的：按下时刻、按下位置、走了多远。 */
    var downAt by remember { mutableLongStateOf(0L) }
    var downFrom by remember { mutableStateOf(Offset.Zero) }
    var farMoved by remember { mutableFloatStateOf(0f) }
    /* 手柄能按到多大一圈。 */
    val handleSlop = with(LocalDensity.current) { 30.dp.toPx() }
    /* 手柄拖到边缘时该怎么滚。翻页、滚动两档各接各的。 */
    val edgeLatch = remember { Edge() }
    /* 正在拖手柄。这时候不收选区。 */
    var dragging by remember { mutableStateOf(false) }
    val densityNow = LocalDensity.current

    /* 这一抬手算不算「点了一下」：手没在滑、刚滑完、刚翻页那两下不算。 */
    val canTap: () -> Boolean = {
        val now = System.currentTimeMillis()
        now - shutAt > 350 &&
            !list.isScrollInProgress &&
            now - scrollAt > 260 &&
            now - flipAt > 320
    }

    /*
     * 点一下正文：选区开着就收掉，没有选区才开合控制条。
     * 只有这一条路会收选区，拖手柄、拖页面、按名签都不碰它。
     */
    fun tapBlank() {
        if (!canTap()) return
        if (sel.on) {
            shutAt = System.currentTimeMillis()
            sel.clear()
        } else {
            desk = !desk
        }
    }

    val ps by BookPlayer.flow.collectAsState()
    /* 别的书在念的时候，这一页的「在念」不算数：按钮不该动到别人的声音。 */
    val playing = ps.playing && BookPlayer.owns(book.id)
    /* 通知栏改了念速：这一页的数字跟上。两处写的是同一份书架档案。 */
    LaunchedEffect(ps.rate, ps.total) {
        val r = ps.rate
        if (r in 50..300 && r != bookRate && BookPlayer.holds(book.id)) bookRate = r
    }

    /** 把「第几章、第几个字」落盘。滚动、翻页两条路共用这一处算法。 */
    fun saveAt(a: Atlas, c: Int, rel: Int) {
        if (c !in a.chStart.indices) return
        val base0 = a.chStart[c]
        val off = rel.coerceIn(0, (a.chEnd.getOrElse(c) { base0 } - base0).coerceAtLeast(0))
        val abs = (base0 + off).coerceIn(0, a.text.length)
        app.shelf.touch(
            book.id, c, off, abs.toFloat() / a.text.length.coerceAtLeast(1),
                    chNos.getOrElse(c) { 0 },
            chapters.getOrNull(c)?.title?.trim().orEmpty(),
        )
    }

    /* 听到哪儿由 [Feed.onPos] 单独写进书架，不从这里取：这里记的是眼睛。 */


    val rate = if (bookRate in 50..300) bookRate else settings.rate

    /* 正文版式一律取 effNow（定音为底，叠上这本书自己那几格），不取 settings。 */
    val bodyStyle = remember(effNow.fontSize, effNow.lineGap, s.ink, s.titleFont) {
        TextStyle(
            fontSize = effNow.fontSize.sp,
            lineHeight = (effNow.fontSize * effNow.lineGap / 100f).sp,
            color = s.ink,
            fontFamily = s.titleFont,
        )
    }

    /* 这一句是谁在说话。开关在派角页，只算对白那一句。 */
    val cbMark = remember(bookNow.castJson, settings.castJson) {
        runCatching {
            com.pagefold.reader.book.RuleCodec
                .fromJson(bookNow.castJson.ifBlank { settings.castJson })
        }.getOrDefault(com.pagefold.reader.book.CastBook())
    }
    val markOn = cbMark.mark
    /* 书 + 角色表 = 一份账。 */
    val castKey = remember(bookNow.castJson, settings.castJson) {
        (bookNow.castJson.ifBlank { settings.castJson }).hashCode().toString(16)
    }
    var castKeySeen by remember(book.id) { mutableStateOf(castKey) }
    LaunchedEffect(castKey, book.id) {
        if (castKeySeen != castKey) {
            castKeySeen = castKey
            com.pagefold.reader.book.Marks.dropBook(book.id)
        }
    }
    /* 这本书的账。名字签、朗读的说话人都照它来，句库怎么写的，正文就怎么显示。 */
    val whoMap = remember(book.id, castKey, com.pagefold.reader.book.Lines.tick.intValue) {
        com.pagefold.reader.book.Who.byChapter(app, book.id)
    }
    val markTick = com.pagefold.reader.book.Marks.tick()
    fun tagOf(k: Int): java.util.SortedMap<Int, String>? =
        if (markOn) com.pagefold.reader.book.Marks.get(com.pagefold.reader.book.Marks.key(book.id, castKey, k))
        else null

    /* 滚动那一档当前看的是哪一章。算签的优先级按它来，先算眼前这一章。 */
    var seenCh by remember { mutableIntStateOf(0) }
    /* 眼前这一章最靠前，之后是滚动时看到的那一章，再往后才是上下邻居。
* chapters 进 key：进书那一刻 full 先到、chapters 还空着。 */
    LaunchedEffect(ch, full, chapters, seenCh, markOn, castKey) {
        if (!markOn) return@LaunchedEffect
        val t = full ?: return@LaunchedEffect
        if (chapters.isEmpty()) return@LaunchedEffect
        val cb = cbMark
        val order = intArrayOf(ch, seenCh, ch + 1, ch - 1, ch + 2).filter { it in chapters.indices }

        /* 盘上有账的先捞回来。大书重进时，这几章的规则不用再跑一遍。 */
        withContext(Dispatchers.IO) {
            com.pagefold.reader.book.Marks.preload(
                book.id, castKey,
                order.filter { com.pagefold.reader.book.Marks.get(com.pagefold.reader.book.Marks.key(book.id, castKey, it)) == null },
            )
        }

        /* 角色表和规则只摊一份，几章共用。 */
        val prof = profileOf(app, bookNow, effNow)
        val first = ch.coerceIn(0, chapters.size - 1)
        /* 攒着的是「章号、键、这一章的签」。 */
        val later = ArrayList<Triple<Int, String, java.util.TreeMap<Int, String>>>(4)

        for (k in order) {
            val mk = com.pagefold.reader.book.Marks.key(book.id, castKey, k)
            if (com.pagefold.reader.book.Marks.get(mk) != null) continue
            if (!com.pagefold.reader.book.Marks.claim(mk)) continue
            val body = try {
                withContext(Dispatchers.Default) {
                    runCatching { cutMarks(t, chapters[k], cb, prof, k, whoMap[k].orEmpty()) }
                        .getOrDefault(java.util.TreeMap())
                }
            } finally {
                /* 被取消也得摘记号，否则这一章在这个进程里再也不会算。 */
                com.pagefold.reader.book.Marks.yield(mk)
            }
            /* 取消时不落账：落一个空表等于给这一章盖上「没人说话」的章。 */
            currentCoroutineContext().ensureActive()

            if (k == first) {
                /* 眼前这一章先亮出来，别等五章都算完。 */
                com.pagefold.reader.book.Marks.put(mk, body)
                withContext(Dispatchers.IO) {
                    com.pagefold.reader.book.Marks.toDisk(book.id, castKey, k, body)
                }
            } else {
                later += Triple(k, mk, body)
            }
        }

        /* 前后那几章攒一起再落账：正文只重排一次。 */
        if (later.isNotEmpty()) {
            com.pagefold.reader.book.Marks.putAll(later.associate { it.second to it.third })
            withContext(Dispatchers.IO) {
                later.forEach { (k, _, body) ->
                    com.pagefold.reader.book.Marks.toDisk(book.id, castKey, k, body)
                }
            }
        }
    }

    /* 点名字签要开的那张纸上，得知道「这一句现在归谁」。 */
    fun whoAt(abs: Int): String? {
        var lo = 0
        var hi = chapters.size - 1
        while (lo < hi) {
            val m = (lo + hi + 1) / 2
            if (chapters[m].start <= abs) lo = m else hi = m - 1
        }
        return tagOf(lo)?.get(abs)
    }

    val feed = remember(full, chapters, bookNow.castJson, castVer, whoMap, settings.castJson, settings.rulesJson, effNow.chunkChars) {
        val t = full ?: ""
        val cache = LinkedHashMap<Int, List<Line>>()
        val p = profileOf(app, bookNow, effNow)
        val chunk = effNow.chunkChars.coerceIn(200, 2000)
        fun build(i: Int): List<Line> {
            val c = chapters.getOrNull(i)
            val text = if (c == null) "" else
                t.substring(c.start.coerceIn(0, t.length), c.end.coerceIn(0, t.length))
            if (text.isBlank()) return emptyList()
            /* 单句改派和账都要跟着念的那条路走。 */
            val pins = cbMark.pins.filter { it.ch == i }.associate { it.at to it.who }
            val row = whoMap[i]
            return Cast.plan(text, p, chunk).map { ln ->
                val got = pins[ln.srcStart] ?: row?.get(ln.srcStart) ?: return@map ln
                ln.copy(speaker = if (got == com.pagefold.reader.book.Lines.UNSURE) "" else got)
            }
        }
        Feed(
            book = bookNow.title,
            id = book.id,
            count = chapters.size,
            titleOf = { i -> chapters.getOrNull(i)?.title ?: "" },
            linesOf = { i ->
                cache[i] ?: run {
                    val ls = withContext(Dispatchers.Default) { build(i) }
                    if (cache.size > 6) cache.clear()
                    cache[i] = ls
                    ls
                }
            },
            linesNow = { i ->
                cache[i] ?: run {
                    val ls = runCatching { build(i) }.getOrDefault(emptyList())
                    if (cache.size > 6) cache.clear()
                    cache[i] = ls
                    ls
                }
            },
            /* 听到哪儿只写耳朵那一格。眼睛那一格由翻页、滚动两条路写。 */
            onPos = { c, off ->
                earCh = c
                earOff = off
                lastHeard = c to off
                app.shelf.hear(book.id, c, off)
            },
        )
    }

    /** 松手。同一次抬手里的点击不算「点空白」。 */
    fun longEnd() {
        shutAt = System.currentTimeMillis()
    }

    /** 选中那一段的字。段首空白和空行收掉，一段一行。端点取全书位置，块被回收也取得出。 */
    fun copySel() {
        val a2 = atlas ?: return
        if (!sel.on) return
        val from0 = sel.loAbs.coerceIn(0, a2.text.length)
        val to0 = sel.hiAbs.coerceIn(from0, a2.text.length)
        val raw = a2.text.substring(from0, to0)
        val text = raw.split('\n').joinToString("\n") { it.trim() }.trim()
        val cm = app.getSystemService(android.content.ClipboardManager::class.java)
        cm.setPrimaryClip(android.content.ClipData.newPlainText("正文", text))
    }

    /**
     * 手柄拖出这一屏时，一帧该走多少（像素）。手指还在屏内就是 0。
     */
    fun edgeAmount(p: Offset): Float {
        /* 滚动那一档按列表视口；翻页那一档没有列表，按整页。 */
        val vh = list.layoutInfo.viewportSize.height
        val top = if (vh > 0) listTop else 0f
        val bottom = if (vh > 0) top + vh else screenH
        if (bottom - top <= 0) return 0f
        /* 出去越远走得越快。 */
        val ramp = (bottom - top).coerceAtLeast(1f)
        val over = when {
            p.y < top -> top - p.y
            p.y > bottom -> p.y - bottom
            else -> return 0f
        }
        val k = (over / ramp).coerceIn(0.3f, 1f)
        return if (p.y < top) -22f * k else 22f * k
    }

    /**
     * 这一块此刻在窗口里的框。
     *
     * 滚动那一档按列表的当前位置现算：块自己的 `box` 是上一次布局回调记下的，
     * 滚过之后就不作数了。翻页那一档不滚，用记下的那一份。
     */
    fun boxNow(id: Long): Rect? {
        val p = pieces[id] ?: return null
        if (id >= 0) return p.box
        val bi = (-id - 1).toInt()
        val vi = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == bi } ?: return null
        /* 高度取列表这一项自己量的：块里重排过之后记下的那份就不作数了。 */
        val top = listTop + vi.offset
        return Rect(p.box.left, top, p.box.right, top + vi.size.toFloat())
    }

    /**
     * 窗口坐标这一点是不是压在某一块的字上。空白处那一下靠它让路。
     *
     * 高度只认文字自己那一段：滚动那一档的列表项底下还带着段间距，
     * 拿整项的高度算，块与块之间的空行会被当成字。
     */
    fun onText(p: Offset): Boolean = pieces.values.any { pc ->
        val r = boxNow(pc.id) ?: return@any false
        p.x >= r.left && p.x < r.right && p.y >= r.top && p.y < r.top + pc.box.height
    }

    /* 上一帧那个滚动还没跑完：这一帧不再发，免得几次 scrollBy 互相顶。 */
    val edgeBusy = remember { mutableStateOf(false) }

    /**
     * 手指落在哪一块的哪个字上：块身份、全书偏移。
     *
     * 滚动那一档全部在列表自己的坐标系里算：可视范围用 [LazyListLayoutInfo]
     * 的 viewportStartOffset / viewportEndOffset，块的上下沿用 visibleItemsInfo.offset，
     * 手指的 y 只减一次 [listTop]。两边同一套，不会因为内边距差出几行。
     * 三页并排时各自的框不重叠，按框认块就够。
     */
    fun hitAt(p: Offset): Pair<Long, Int>? {
        val li = list.layoutInfo
        if (li.viewportSize.height > 0) {
            val yIn = p.y - listTop
            val vTop = li.viewportStartOffset.toFloat()
            val vBot = li.viewportEndOffset.toFloat()
            val y = yIn.coerceIn(vTop, (vBot - 1f).coerceAtLeast(vTop))
            val vis = li.visibleItemsInfo
            val vi = vis.firstOrNull { y >= it.offset && y < it.offset + it.size }
                ?: vis.minByOrNull { kotlin.math.abs(it.offset - y) }
            if (vi != null) {
                val bid = -(vi.index + 1).toLong()
                val piece = pieces[bid]
                val at = boxNow(bid)
                if (piece != null && at != null && piece.len > 0) {
                    val local = Offset(
                        (p.x.coerceIn(at.left, (at.right - 1f).coerceAtLeast(at.left)) - at.left),
                        (y - at.top).coerceIn(0f, (at.height - 1f).coerceAtLeast(0f)),
                    )
                    val off = runCatching { piece.lay.getOffsetForPosition(local) }.getOrNull()
                    if (off != null && off in 0 until piece.len) return piece.id to off
                }
            }
        }
        /* 翻页那一档：一屏只有一块正文，按框认就够。 */
        val hit = pieces.values.firstOrNull { it.box.contains(p) } ?: return null
        val local = Offset(p.x - hit.box.left, p.y - hit.box.top)
        val off = runCatching { hit.lay.getOffsetForPosition(local) }.getOrNull() ?: return null
        if (off < 0 || off >= hit.len) return null
        return hit.id to off
    }

    /*
     * 手柄越过屏幕上下沿：滚一小步，端点落到屏幕最上／最下一行。
     * 手指还在可视范围里就什么都不做，那时端点由 [hitAt] 一对一跟着手指。
     * 上一帧那个滚动还没跑完就不再发，免得几次 scrollBy 互相顶、看着一卡一卡。
     */
    fun edgeStep(which: Int, p: Offset) {
        val li = list.layoutInfo
        if (li.viewportSize.height <= 0) return
        val yIn = p.y - listTop
        val vTop = li.viewportStartOffset.toFloat()
        val vBot = li.viewportEndOffset.toFloat()
        val up = yIn < vTop
        val dn = yIn > vBot
        if (!up && !dn) return
        if (edgeBusy.value) return
        edgeBusy.value = true
        val step = with(densityNow) { 4.dp.toPx() }
        scope.launch {
            runCatching { list.scrollBy(if (up) -step else step) }
            edgeBusy.value = false
        }
        val vis = li.visibleItemsInfo
        val vi = (if (up) vis.firstOrNull() else vis.lastOrNull()) ?: return
        val bid = -(vi.index + 1).toLong()
        val piece = pieces[bid] ?: return
        val at = boxNow(bid) ?: return
        val yWin = if (up) at.top + 1f else at.bottom - 1f
        val line = runCatching { piece.lay.getLineForVerticalPosition(yWin - at.top) }.getOrNull()
            ?: return
        val off = runCatching { piece.lay.getLineStart(line) }.getOrNull() ?: return
        if (off !in 0 until piece.len) return
        if (which == 0) sel.moveDot(bid, off) else sel.moveCap(bid, off)
    }

    // 换了音色：还从这一句这儿念，只是换个人。
    LaunchedEffect(recue, castVer) {
        if (!recue) return@LaunchedEffect
        recue = false
        val st = BookPlayer.flow.value
        if (st.total <= 0) return@LaunchedEffect
        val c = st.chapter.coerceAtLeast(0)
        val at = st.srcStart.coerceAtLeast(0)
        feed.rate = rate
        beginAt(app, feed, c, at, effNow, bookNow.tuneJson)
    }

    DisposableEffect(Unit) { onDispose { BookPlayer.onChapter = null } }
    LaunchedEffect(book.id) {
        BookPlayer.onChapter = { c ->
            /*
             * 只换章号，不动页码：页码由跟读那条按正在念的那一句算。
             * 这里清 restoreAt / wantAt 会把画面打回章首，念完一章像从开头重来。
             */
            if (BookPlayer.owns(book.id) && c in chapters.indices) ch = c
        }
    }

    // 睡眠定时：每秒走一格，到点就停。暂停也照走，它只认墙上那个时刻。
    LaunchedEffect(Unit) {
        while (true) {
            sleepLeft = Sleep.leftSec()
            delay(1000)
        }
    }

    BackHandler {
        when {
            sel.on -> sel.clear()
            castOpen -> castOpen = false
            bookSet -> bookSet = false
            toc -> toc = false
            rateOpen -> rateOpen = false
            timerOpen -> timerOpen = false
            stopOpen -> stopOpen = false
            desk -> desk = false
            else -> onBack()
        }
    }

    // 滑动的起止时刻：判这一抬手是不是滑动，也分清手划走的和跟读滚的。
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }.collect { moving ->
            scrollAt = System.currentTimeMillis()
            if (moving) {
                if (!autoScroll) {
                    userMoved = true
                    /* 拖页面不收选区：只有点一下才收。跟读自己滚的那种也不算。 */
                }
            } else if (userMoved) {
                userMoved = false
                quietUntil = System.currentTimeMillis() + 1800
            }
        }
    }

    // 换了书或重排了，索引与位置一概作废。
    LaunchedEffect(atlas, bodyStyle) { pieces.clear() }

    /* 换翻法：块身份从「章与页」换成块号，两边对不上，表清掉，选区一起收。 */
    LaunchedEffect(effNow.turn) {
        pieces.clear()
        sel.clear()
    }

    /* 上下滚这一档的「跳到第几个字」。 */
    LaunchedEffect(ch, restoreAt, effNow.turn, atlas) {
        val a = atlas ?: return@LaunchedEffect
        if (effNow.turn == TurnMode.FLIP) return@LaunchedEffect
        val at = restoreAt
        if (at < 0) return@LaunchedEffect
        val abs = a.chStart.getOrElse(ch) { 0 } + at
        restoreAt = -1
        runCatching { list.scrollToItem(a.blockOf(abs)) }
        if (jumpFlash) {
            jumpFlash = false
            flashFrom = abs
            flashTo = abs + 80
        }
    }

    LaunchedEffect(atlas) {
        val a = atlas ?: return@LaunchedEffect
        if (effNow.turn != TurnMode.FLIP) {
            val abs = a.chStart.getOrElse(meta0.chapterIndex) { 0 } + meta0.charOffset
            list.scrollToItem(a.blockOf(abs))
        }
        delay(50)
        settled = true
        delay(160)
        armed = true
    }

    /* 「接着听」那颗圆钮进来的：落在存档那一句，然后直接开口。 */
    var kicked by remember(book.id) { mutableStateOf(false) }

    /**
     * 眼睛停在哪儿：章节、章内第几个字。
     * 翻页那一档按页码折算，滚动那一档取屏幕上的第一块。
     */
    fun eyePoint(): Pair<Int, Int> {
        val a2 = atlas
        val cc = cacheRef
        if (a2 == null || cc == null) return ch to startOffset.coerceAtLeast(0)
        if (effNow.turn != TurnMode.FLIP) {
            val abs = a2.bFrom.getOrNull(list.firstVisibleItemIndex)
            if (abs != null) {
                val c = a2.chOfAbs(abs)
                if (c in chapters.indices) {
                    return c to (abs - a2.chStart.getOrElse(c) { 0 }).coerceAtLeast(0)
                }
            }
            return ch to startOffset.coerceAtLeast(0)
        }
        val pgs = cc.pages(ch)
        val pg = pgs.getOrNull(page.coerceIn(0, (pgs.size - 1).coerceAtLeast(0)))
            ?: return ch to startOffset.coerceAtLeast(0)
        return ch to cc.laid(ch).relIn(pg.start)
    }

    /** 耳朵停在哪一句：这一场在这本书上就用它，不在就用存档那一对。 */
    fun earPoint(): Pair<Int, Int> =
        if (BookPlayer.owns(book.id) && BookPlayer.flow.value.srcStart >= 0) {
            BookPlayer.flow.value.chapter to BookPlayer.flow.value.srcStart
        } else earCh to earOff

    /**
     * 开讲的落点：第几章、章内第几个字、眼睛是不是还停在耳朵那一句上。
     * 落在同一页（滚动档是同一屏）就接着听；翻到别处就从眼睛这一处起。
     */
    fun listenPoint(): Triple<Int, Int, Boolean> {
        val (eyeCh, eyeAt) = eyePoint()
        val (hCh, hOff) = earPoint()
        if (hCh != eyeCh || hOff < 0) return Triple(eyeCh, eyeAt, false)
        val a2 = atlas
        val cc = cacheRef
        if (a2 == null || cc == null) return Triple(hCh, hOff, true)
        val base = a2.chStart.getOrElse(eyeCh) { 0 }
        val same = if (effNow.turn == TurnMode.FLIP) {
            val ld = cc.laid(eyeCh)
            val absE = base + eyeAt
            val absH = base + hOff
            val chEnd = a2.chEnd.getOrElse(eyeCh) { base }
            /* 越界时 rendered 夹回章首，比出来是假的。 */
            if (absE !in base..chEnd || absH !in base..chEnd) false
            else {
                ld.grow((absH - base).coerceAtLeast(0) + 300)
                cc.pageOf(eyeCh, ld.rendered(absH)) == cc.pageOf(eyeCh, ld.rendered(absE))
            }
        } else {
            val vis = list.layoutInfo.visibleItemsInfo
            val top = vis.firstOrNull()?.index ?: list.firstVisibleItemIndex
            val bot = vis.lastOrNull()?.index ?: top
            a2.blockOf(base + hOff) in top..bot
        }
        return if (same) Triple(hCh, hOff, true) else Triple(eyeCh, eyeAt, false)
    }

    /** 把画面挪到 abs 那一句上。翻页那一档换页，滚动那一档滚到那一块。 */
    fun followLine(a2: Atlas, cc: ChapterCache, c: Int, abs: Int) {
        if (c !in chapters.indices) return
        if (effNow.turn == TurnMode.FLIP) {
            val ld = cc.laid(c)
            /* 这一章刚建出来还没排到这句：先排过去，rendered 才有真值。 */
            ld.grow((abs - a2.chStart.getOrElse(c) { 0 }).coerceAtLeast(0) + 300)
            page = cc.pageOf(c, ld.rendered(abs)).coerceAtLeast(0)
            wantAt = -1
        } else {
            autoScroll = true
            scope.launch {
                runCatching { list.scrollToItem(a2.blockOf(abs)) }
                delay(120)
                autoScroll = false
            }
        }
    }

    /** 没有这一场的时候，按正文的句子走一步。跨章就翻到邻章的头一句或末一句。 */
    fun stepLocal(delta: Int) {
        val a2 = atlas ?: return
        val cc = cacheRef ?: return
        scope.launch {
            var c = earCh.takeIf { it in chapters.indices } ?: ch
            var base = if (earCh == c && earOff >= 0) earOff else {
                val pgs = cc.pages(c)
                val pg = pgs.getOrNull(page.coerceIn(0, (pgs.size - 1).coerceAtLeast(0)))
                if (pg == null) 0 else cc.laid(c).relIn(pg.start)
            }
            var raw = withContext(Dispatchers.IO) { feed.linesOf(c) }
            if (raw.isEmpty()) return@launch
            var sents = withContext(Dispatchers.Default) {
                com.pagefold.reader.book.Sentences.of(raw)
            }
            if (sents.isEmpty()) return@launch
            var i = com.pagefold.reader.book.Sentences.at(sents, base) + delta
            if (i < 0) {
                if (c <= 0) return@launch
                c -= 1
                raw = withContext(Dispatchers.IO) { feed.linesOf(c) }
                sents = withContext(Dispatchers.Default) {
                    com.pagefold.reader.book.Sentences.of(raw)
                }
                if (sents.isEmpty()) return@launch
                i = sents.size - 1
            } else if (i >= sents.size) {
                if (c + 1 >= chapters.size) return@launch
                c += 1
                raw = withContext(Dispatchers.IO) { feed.linesOf(c) }
                sents = withContext(Dispatchers.Default) {
                    com.pagefold.reader.book.Sentences.of(raw)
                }
                if (sents.isEmpty()) return@launch
                i = 0
            }
            val want = sents[i]
            earCh = c
            earOff = want.srcStart
            app.shelf.hear(book.id, c, want.srcStart)
            BookPlayer.forgetSeat()
            if (c != ch) {
                ch = c
                restoreAt = want.srcStart
                wantAt = want.srcStart
            }
            followLine(a2, cc, c, a2.chStart.getOrElse(c) { 0 } + want.srcStart)
        }
    }

    /** 上一句 / 下一句。这一场还在就交给播放器，它只挪位置不出声；已经不听了就在正文里走一步。 */
    fun stepLine(delta: Int) {
        val live = BookPlayer.flow.value
        if (live.total > 0 && live.book == bookNow.title && BookPlayer.holder != null) {
            /* 画面由跟读那条带过去，它盯着 srcStart。 */
            BookPlayer.holder?.seekLine(delta)
            return
        }
        stepLocal(delta)
    }

    /**
     * 按中间那颗键开口。这一页里听到过哪一句就接着它，没有就从这一页第一个字起。
     * 只看内存里那一条，不读存档，重新进书不算「这一回听过」。
     */
    fun startFromHere() {
        val a2 = atlas
        /* 这一回没听过就从书架记下的听位置接着；它不在这一页才退到眼睛这一处。 */
        val lh = lastHeard ?: if (earCh in chapters.indices && earOff >= 0) {
            earCh to earOff
        } else null
        if (a2 != null && lh != null && lh.first in chapters.indices && lh.second >= 0) {
            val base = a2.chStart.getOrElse(lh.first) { 0 }
            val abs = base + lh.second
            val here = if (effNow.turn == TurnMode.FLIP) {
                val cc = cacheRef
                val pg = cc?.pageAt(ch, page)
                if (cc != null && pg != null && lh.first == ch) {
                    val c0 = a2.chStart.getOrElse(ch) { 0 }
                    val s0 = c0 + cc.laid(ch).relIn(pg.start)
                    val s1 = c0 + cc.laid(ch).relIn(pg.end)
                    abs in s0 until (s1.coerceAtLeast(s0 + 1))
                } else false
            } else {
                val bi = a2.blockOf(abs)
                list.layoutInfo.visibleItemsInfo.any { it.index == bi }
            }
            if (here) {
                scope.launch {
                    feed.rate = rate
                    beginAt(app, feed, lh.first, lh.second, effNow, bookNow.tuneJson)
                }
                return
            }
        }
        val (c0, r0) = eyePoint()
        scope.launch {
            feed.rate = rate
            beginAt(app, feed, c0, r0, effNow, bookNow.tuneJson)
        }
    }

    /**
     * 开口。fromStore = 从收听位置起（书库那张卡进来只认这一处）；
     * 否则看眼睛与耳朵在不在同一处：在就续这一场，不在就从眼睛这一处起。
     */
    fun startListen(fromStore: Boolean = false) {
        if (fromStore) {
            if (BookPlayer.holds(book.id)) {
                BookPlayer.holder?.resumeNow()
                return
            }
            val (c1, r1) = earPoint().let { (c, o) ->
                if (c in chapters.indices && o >= 0) c to o else ch to startOffset.coerceAtLeast(0)
            }
            scope.launch {
                feed.rate = rate
                beginAt(app, feed, c1, r1, effNow, bookNow.tuneJson)
            }
            return
        }
        val (c0, r0, same) = listenPoint()
        if (same && BookPlayer.holds(book.id)) {
            BookPlayer.holder?.resumeNow()
            return
        }
        scope.launch {
            feed.rate = rate
            beginAt(app, feed, c0, r0, effNow, bookNow.tuneJson)
        }
    }

    LaunchedEffect(armed, atlas) {
        if (!autoPlay || kicked) return@LaunchedEffect
        if (!armed) return@LaunchedEffect
        if (atlas == null) return@LaunchedEffect
        /* 这一格不能进 key：一改就从外面把这一场取消掉，念到一半被掐。 */
        kicked = true
        startListen(fromStore = true)
    }

    var landAt by remember(book.id) { mutableStateOf(-1 to -1) }

    /** 耳朵落回眼睛这一处。只在没有这一场的时候落；收听位置不归眼睛写。 */
    fun landHere() {
        if (!armed || !placed) return
        /* 从书库进来那一次，耳朵的位置还没交给播放器，这一步跳过。 */
        if (autoPlay && !kicked) return
        if (ps.total > 0) return
        val (c, off) = eyePoint()
        if (c !in chapters.indices || off < 0) return
        if (landAt == (c to off)) return
        landAt = c to off
        earCh = c
        earOff = off
    }

    LaunchedEffect(ps.total, ch, page, atlas, placed) { landHere() }
    /* 滚动那一档没有页码，跟着屏幕上第一块走。 */
    LaunchedEffect(atlas, armed, effNow.turn) {
        if (!armed || effNow.turn == TurnMode.FLIP) return@LaunchedEffect
        snapshotFlow { list.firstVisibleItemIndex }.collect {
            delay(400)
            landHere()
        }
    }

    /* 换翻法：左右翻 ↔ 上下滚。 */
    var lastTurn by remember { mutableStateOf(effNow.turn) }
    LaunchedEffect(effNow.turn) {
        if (lastTurn == effNow.turn) return@LaunchedEffect
        lastTurn = effNow.turn
        val at = atlas ?: return@LaunchedEffect
        if (effNow.turn == TurnMode.FLIP) {
            // 记住现在眼睛停在哪个字上
            val bi = list.firstVisibleItemIndex
            val abs = at.bFrom.getOrNull(bi) ?: return@LaunchedEffect
            val c = at.chOfAbs(abs)
            ch = c
            restoreAt = (abs - at.chStart.getOrElse(c) { 0 }).coerceAtLeast(0)
            wantAt = -1
            modeTick++
        } else {
            // 从翻页切回滚动：按「当前页的头一个字」放
            val abs = at.chStart.getOrElse(ch) { 0 } + when {
                ps.chapter == ch && ps.srcStart >= 0 -> ps.srcStart
                restoreAt > 0 -> restoreAt
                else -> 0
            }
            restoreAt = -1
            runCatching { list.scrollToItem(at.blockOf(abs)) }
        }
    }

    LaunchedEffect(atlas, armed, effNow.turn) {
        val a = atlas ?: return@LaunchedEffect
        if (!armed || effNow.turn == TurnMode.FLIP) return@LaunchedEffect
        snapshotFlow { list.firstVisibleItemIndex }.collect { bi ->
            delay(600)
            if (bi !in a.bFrom.indices) return@collect
            val abs = a.bFrom[bi]
            val c = a.chOfAbs(abs)
            saveAt(a, c, abs - a.chStart[c])
        }
    }

    /* 念到哪儿就把进度写回书架。 */
    val chapterTitle = chapters.getOrNull(ch)?.title ?: book.title
    val leftCh = (chapters.size - ch - 1).coerceAtLeast(0)

    // 这一段是不是「我这本书在念」。念的是别人的书，就别在自己身上画高亮：
    // 不然会出现「高亮在这一段，声音还是上一本」。
    val mine = BookPlayer.owns(book.id)
    val hlFrom by remember(ps.srcStart, ps.chapter, ps.total, atlas, mine) {
        derivedStateOf {
            val a = atlas
            if (a == null || ps.total <= 0 || !mine || ps.srcStart < 0) -1
            else (a.chStart.getOrElse(ps.chapter) { 0 } + ps.srcStart).coerceIn(0, a.text.length)
        }
    }
    val hlTo by remember(ps.srcEnd, ps.chapter, ps.total, atlas, mine) {
        derivedStateOf {
            val a = atlas
            if (a == null || ps.total <= 0 || !mine || ps.srcEnd <= ps.srcStart) -1
            else (a.chStart.getOrElse(ps.chapter) { 0 } + ps.srcEnd).coerceIn(0, a.text.length)
        }
    }

    /* 闪着的那一句优先于「正在念的那一句」：刚从「没认出」跳过来，眼睛要找的是它。 */
    val markFrom = if (flashFrom >= 0) flashFrom else hlFrom
    val markTo = if (flashFrom >= 0) flashTo else hlTo

    /* 每一块自己铺底色用的一份。选区开着时只有选区那一份，念着的时候才是朗读那一份。 */
    val inksNow = remember(
        sel.dotId, sel.dotLocal, sel.capId, sel.capLocal, sel.on,
        markFrom, markTo, s.flame,
    ) {
        Inks(
            dotId = sel.dotId, dotLocal = if (sel.on) sel.dotLocal else -1,
            capId = sel.capId, capLocal = if (sel.on) sel.capLocal else -1,
            markLo = markFrom, markHi = markTo,
            selColor = s.flame.copy(alpha = 0.22f),
            hlColor = s.flame.copy(alpha = 0.18f),
        )
    }

    /* 铺不铺这一层纸色。阅读这一页挑了图的时候，图是 Root 那层 BgLayer 画的，在这一层下面。 */
    val hasOwnBg = remember(settings.bgJson, settings.shelfBg) {
        com.pagefold.reader.field.BgSpec.decode(settings.bg("reader")) != null
    }
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned {
                rootAt = it.positionInWindow()
                screenH = it.size.height.toFloat()
                rootW = it.size.width.toFloat()
            }
            .then(if (hasOwnBg) Modifier else Modifier.background(s.ground))
            /*
             * 正文盖不到的地方也要能点：章末、页脚、块与块之间的空行。
             * 只旁观，不消费事件；那一下落在字上、落在工具条上、已经被别人接走的，都不归这里管。
             */
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var far = 0f
                    var eaten = false
                    var released = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (ch.isConsumed) eaten = true
                        val away = (ch.position - down.position).getDistance()
                        if (away > far) far = away
                        if (!ch.pressed) { released = true; break }
                    }
                    val wp = down.position + rootAt
                    /* 控制条开着的时候，只有落在它上面那些区域才收：点它自己身上不该把它关掉。 */
                    val aboveDesk = !desk || wp.y < deskTopWin
                    if (released && !eaten && far < viewConfiguration.touchSlop &&
                        !onText(wp) && !barRect.contains(wp) && (sel.on || aboveDesk)
                    ) tapBlank()
                }
            }
    ) {
        CompositionLocalProvider(LocalTextToolbar provides bar) {
            BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                val padH = effNow.padH.dp
                val density = LocalDensity.current
                /* 宽度和高度都直接从约束的像素值来，不经 Dp 来回换算。 */
                val wpx = with(density) {
                    (constraints.maxWidth - padH.roundToPx() * 2).coerceAtLeast(1)
                }
                /* 正文可用高度，按逐边取整算，跟布局走同一条路。 */
                val hpx = with(density) {
                    val padTopPx = 14.dp.roundToPx()
                    val padBottomPx = 26.dp.roundToPx()
                    (constraints.maxHeight - padTopPx - padBottomPx).coerceAtLeast(1)
                }
                val sig = sigOf(bodyStyle, wpx, hpx, effNow.paraGap)
                val a = atlas

                // 本章、上一章、下一章一起备好。翻过去是一瞬间的事，不是「正在加载」。
                // 排版器只能在主线程用，所以这里不切线程，一帧一帧地量。
                val cache = a?.let { at ->
                    remember(at, sig) { ChapterCache(at, bodyStyle, wpx, hpx, measurer, effNow.paraGap) }
                }
                cache?.sentOf = { k -> feed.linesNow?.invoke(k) }
                cache?.let { c ->
                    /* 签子插在正文里，算出一章字就变，断行和页码跟着变，整块重排。 */
                    c.tags(
                        sig = if (markOn) markTick + 1 else 0,
                        f = if (markOn) ({ k: Int -> tagOf(k) }) else null,
                        keepCh = ch,
                    )
                    if (c.tagColor != s.flame) c.tagColor = s.flame.copy(alpha = 0.85f)
                }
                // 底下的控制条也要按页走，所以把这份排好的页露出去。
                LaunchedEffect(cache) { cacheRef = cache }
                /* 铺纸：眼前这一屏先出来，再铺邻章的第一屏。一帧切一点，手指不等它。 */
                LaunchedEffect(cache, ch, chapters.size) {
                    val c = cache ?: return@LaunchedEffect
                    c.warmOne(ch)
                    withFrameNanos { }
                    if (ch > 0) c.warmOne(ch - 1)
                    withFrameNanos { }
                    if (ch + 1 < chapters.size) c.warmOne(ch + 1)
                }

                if (effNow.turn == TurnMode.FLIP) {
                    if (cache == null || a == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            T("正在铺纸…", size = 12, color = s.inkFaint)
                        }
                    } else {
                        /*
                         * 三页并排：前一页、这一页、后一页。手指拖多少整条挪多少，
                         * 松手按「拖过一小段」或「甩得够快」换页，其余弹回。
                         */
                        val pw = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val pass = pw * 0.16f
                        val fling = with(density) { 150.dp.toPx() }
                        val titleOf: (Int) -> String = { c ->
                            chapters.getOrNull(c)?.title?.trim().takeUnless { it.isNullOrEmpty() }
                                ?: book.title
                        }

                        /* 前一页：本章上一页；到章首取上一章最后一页，那一章没切完就先不给。 */
                        fun prevOf(c: Int, p: Int): Pair<Int, Int>? {
                            if (p > 0) return c to (p - 1)
                            for (k in c - 1 downTo 0) {
                                if (!cache.allPages(k)) return null
                                val n = cache.pageTotal(k)
                                if (n > 0) return k to (n - 1)
                            }
                            return null
                        }

                        /* 后一页：本章下一页；切到章尾才接下一章第一页。 */
                        fun nextOf(c: Int, p: Int): Pair<Int, Int>? {
                            if (p + 1 < cache.pageTotal(c)) return c to (p + 1)
                            if (!cache.allPages(c)) return null
                            for (k in c + 1 until chapters.size) {
                                if (cache.pageTotal(k) > 0) return k to 0
                            }
                            return null
                        }

                        /*
                         * 屏上这三格的内容。页表多切出一页就重算一遍；
                         * 三个值没变就不通知，别处的组合与副作用不受影响。
                         */
                        val trio by remember(cache) {
                            derivedStateOf {
                                @Suppress("UNUSED_VARIABLE") val v = cache.ver
                                Trio(prevOf(ch, page), ch to page, nextOf(ch, page))
                            }
                        }

                        var drag by remember(cache) { mutableFloatStateOf(0f) }
                        var settling by remember(cache) { mutableStateOf(false) }

                        /*
                         * 收位移。收完把三格内容与位移在同一份快照里提交：
                         * 早一帧换内容会露出新页跑到旧位置，晚一帧会露出旧页。
                         */
                        suspend fun glide(to: Float, target: Pair<Int, Int>?) {
                            settling = true
                            val from = drag
                            val dist = kotlin.math.abs(to - from)
                            if (dist < 1f) {
                                Snapshot.withMutableSnapshot {
                                    if (target != null) { ch = target.first; page = target.second }
                                    drag = 0f
                                }
                                settling = false
                                return
                            }
                            val ms = 90f + dist / pw * 170f
                            var t0 = 0L
                            withFrameNanos { t0 = it }
                            while (true) {
                                var now = 0L
                                withFrameNanos { now = it }
                                val k = ((now - t0) / 1_000_000f / ms).coerceIn(0f, 1f)
                                drag = from + (to - from) * (1f - (1f - k) * (1f - k))
                                if (k >= 1f) break
                            }
                            Snapshot.withMutableSnapshot {
                                if (target != null) { ch = target.first; page = target.second }
                                drag = 0f
                            }
                            settling = false
                        }

                        /* 翻一页：正数往后。没有相邻页就原地弹回。选区开着也翻，端点按书里的位置留着。 */
                        val turn: (Int) -> Unit = { d ->
                            if (!settling) {
                                flipAt = System.currentTimeMillis()
                                val t = if (d > 0) nextOf(ch, page) else prevOf(ch, page)
                                scope.launch { glide(if (t == null) 0f else -d * pw, t) }
                            }
                        }

                        /*
                         * 念到哪就落到哪一页。相邻页走跟手那套滑动，方向按目标在左还是在右；
                         * 隔了两页以上直接落过去，屏上只铺前后各一页，滑动会露出空白。
                         */
                        LaunchedEffect(cache, a, book.id, alignTick) {
                            var last = -1 to -1
                            /*
                             * 用 collect：每来一句都试一次。挡着的时候（手在拖、面板开着）
                             * 不记「已经对齐」，等手松了下一句还来。
                             */
                            BookPlayer.flow.collect { st ->
                                /* 不认 playing：暂停着按「上一句 / 下一句」位置也会动，那一页照样要翻过去。 */
                                if (st.srcStart < 0) return@collect
                                if (!BookPlayer.owns(book.id)) return@collect
                                val at0 = st.chapter to st.srcStart
                                if (at0 == last) return@collect
                                /* 手指正拉着这一页：等它落定再说，别从半路接管。 */
                                if (sel.on || settling || dragging) return@collect
                                if (kotlin.math.abs(drag) > 1f) return@collect
                                if (st.chapter !in chapters.indices) return@collect
                                last = at0
                                val c2 = st.chapter
                                val base2 = a.chStart.getOrElse(c2) { 0 }
                                val abs = base2 + st.srcStart
                                val ld2 = cache.laid(c2)
                                ld2.grow((abs - base2).coerceAtLeast(0) + 300)
                                val r2 = ld2.rendered(abs)
                                var guard = 0
                                while (!cache.reach(c2, r2) && guard++ < 600) withFrameNanos { }
                                val p2 = cache.pageOf(c2, r2).coerceAtLeast(0)
                                if (c2 == ch && p2 == page) return@collect
                                if (c2 == ch) {
                                    val nx = nextOf(ch, page)
                                    val pv = prevOf(ch, page)
                                    if (nx == (c2 to p2)) {
                                        scope.launch { glide(-pw, nx) }
                                        return@collect
                                    }
                                    if (pv == (c2 to p2)) {
                                        scope.launch { glide(pw, pv) }
                                        return@collect
                                    }
                                }
                                Snapshot.withMutableSnapshot {
                                    ch = c2; page = p2; drag = 0f
                                }
                            }
                        }

                        /*
                         * 落地：把存档那个字翻成第几页。第一帧就摆出这一页，然后才备前后。
                         * 只认排版与翻法，页数增长不算，否则会把自己重启掉、落位永远做不完。
                         */
                        LaunchedEffect(cache, modeTick, chapters.size) {
                            if (chapters.isEmpty()) return@LaunchedEffect
                            ch = ch.coerceIn(0, chapters.size - 1)
                            cache.ensure(ch, FIRST)
                            val at = restoreAt
                            val abs = a.chStart.getOrElse(ch) { 0 } + at.coerceAtLeast(0)
                            if (at >= 0) {
                                val ld = cache.laid(ch)
                                ld.grow(at.coerceAtLeast(0) + 300)
                                val r = ld.rendered(abs)
                                var guard = 0
                                while (!cache.reach(ch, r) && guard++ < 600) withFrameNanos { }
                                page = cache.pageOf(ch, r)
                                restoreAt = -1
                                if (jumpFlash) {
                                    jumpFlash = false
                                    flashFrom = abs
                                    flashTo = abs + 80
                                }
                            }
                            cache.ensure(ch, page + 2)
                            pageCount = cache.pageTotal(ch).coerceAtLeast(1)
                            wantAt = -1
                            placed = true
                        }

                        /*
                         * 备页。站得靠前就先切上一章整章：往回翻只能落在上一章最后一页，
                         * 那一章没切完，[prevOf] 只能弹回。其余时候往后推 [AHEAD] 页。
                         */
                        val nowCh by rememberUpdatedState(ch)
                        val nowPage by rememberUpdatedState(page)
                        LaunchedEffect(cache) {
                            var guard = 0
                            while (isActive && guard++ < 200000) {
                                val c = nowCh
                                val p0 = nowPage
                                var did = 0
                                if (c > 0 && !cache.allPages(c - 1) && p0 <= BACK_URGENT) {
                                    did = cache.ensure(c - 1, Int.MAX_VALUE)
                                }
                                if (did == 0) did = cache.ensure(c, p0 + AHEAD + 1)
                                if (did == 0 && c > 0 && !cache.allPages(c - 1)) {
                                    did = cache.ensure(c - 1, Int.MAX_VALUE)
                                }
                                if (did == 0 && cache.allPages(c) && c + 1 < chapters.size) {
                                    did = cache.ensure(c + 1, FIRST)
                                }
                                if (did == 0) {
                                    delay(60)
                                    continue
                                }
                                withFrameNanos { }
                            }
                        }

                        /* 底栏那一条进度按薄页数算。切出新页不必立刻改，翻到才重算。 */
                        LaunchedEffect(ch) {
                            pageCount = cache.pageTotal(ch).coerceAtLeast(1)
                        }

                        /* 眼睛停在哪一页，把这一页第一个字记下来，重排时拿它回位。 */
                        LaunchedEffect(ch, page) {
                            val pg = cache.pageAt(ch, page) ?: return@LaunchedEffect
                            cache.eyeAbs = cache.laid(ch).abs(pg.start)
                        }

                        /* 眼睛停在哪一页就记哪儿：底栏、退出存档、下次进来落位都读这一份。 */
                        LaunchedEffect(armed, placed, ch) {
                            if (!armed || !placed) return@LaunchedEffect
                            snapshotFlow { page }.collectLatest { p0 ->
                                if (restoreAt >= 0) return@collectLatest
                                /* 这一页先切出来：拿不到页就不记，免得把空位置写进存档。 */
                                var guard = 0
                                while (cache.pageAt(ch, p0) == null && guard++ < 60) withFrameNanos { }
                                val pg = cache.pageAt(ch, p0) ?: return@collectLatest
                                val rel0 = cache.laid(ch).relIn(pg.start)
                                val base = a.chStart.getOrElse(ch) { 0 }
                                eye.on = true
                                eye.ch = ch
                                eye.rel = rel0
                                eye.len = a.text.length.coerceAtLeast(1)
                                eye.progress =
                                    ((base + rel0).coerceIn(0, a.text.length)).toFloat() / eye.len
                                eye.no = chNos.getOrElse(ch) { 0 }
                                eye.name = chapters.getOrNull(ch)?.title?.trim().orEmpty()
                                delay(500)
                                withContext(Dispatchers.IO) { saveAt(a, ch, rel0) }
                            }
                        }

                        /*
                         * 别处点了「跳到这一章的某个字」：先把它切出来，再按页表算页码。
                         * 页数在切完之前一直在长，拿页号当目标会落错。
                         */
                        LaunchedEffect(armed, ch, wantAt) {
                            if (!armed) return@LaunchedEffect
                            val at0 = wantAt
                            if (at0 < 0) return@LaunchedEffect
                            wantAt = -1
                            val ld = cache.laid(ch)
                            ld.grow(at0.coerceAtLeast(0) + 300)
                            val r = ld.rendered(a.chStart.getOrElse(ch) { 0 } + at0)
                            var guard = 0
                            while (!cache.reach(ch, r) && guard++ < 600) withFrameNanos { }
                            page = cache.pageOf(ch, r).coerceAtLeast(0)
                        }

                        /* 手指拖多少整条挪多少；松手交给 [glide]。选区开着照拖，端点按全书位置留着。 */
                        val dragger = rememberDraggableState { delta ->
                            if (!settling) {
                                drag = (drag + delta).coerceIn(-pw, pw)
                            }
                        }

                        Box(
                            Modifier
                                .fillMaxSize()
                                .clipToBounds()
                                .draggable(
                                    state = dragger,
                                    orientation = Orientation.Horizontal,
                                    enabled = !settling,
                                    onDragStopped = { v ->
                                        val nx = nextOf(ch, page)
                                        val pv = prevOf(ch, page)
                                        when {
                                            v < -fling || drag < -pass ->
                                                scope.launch { glide(if (nx == null) 0f else -pw, nx) }
                                            v > fling || drag > pass ->
                                                scope.launch { glide(if (pv == null) 0f else pw, pv) }
                                            else -> scope.launch { glide(0f, null) }
                                        }
                                    },
                                )
                        ) {
                            PageCell(
                                cache = cache, cell = trio.prev,
                                style = bodyStyle, padH = padH, faint = s.inkFaint,
                                dx = { drag - pw },
                                titleOf = titleOf,
                                onPiece = { k, pc -> putPiece(k, pc) },
                                onTag = { abs -> whoAbs = abs },
                                onLongPick = { id0, a0, a1 -> sel.pick(id0, a0, a1) },
                                onLongStretchTo = { id0, i0 -> sel.moveCap(id0, i0) },
                                onLongStretch = { p ->
                                    hitAt(p)?.let { (id0, i0) -> sel.moveCap(id0, i0) }
                                },
                                onLongEnd = { longEnd() },
                                onTap = { tapBlank() },
                                canTap = { canTap() },
                                inks = inksNow,
                                onHandleMove = { which, at ->
                                    dragging = true
                                    val (k0, i0) = hitAt(at) ?: return@PageCell
                                    if (which == 0) sel.moveDot(k0, i0) else sel.moveCap(k0, i0)
                                },
                                onHandleDrop = { dragging = false; longEnd() },
                                onHandlePush = { which, at ->
                                    /* 上下滚：只在越过屏幕上下沿时滚一小步；翻页档照旧按页翻。 */
                                    if (effNow.turn == TurnMode.FLIP) {
                                        edgeLatch.push(edgeAmount(at))
                                    } else {
                                        edgeStep(which, at)
                                    }
                                },
                                handleColor = s.flame,
                            )
                            PageCell(
                                cache = cache, cell = trio.at,
                                style = bodyStyle, padH = padH, faint = s.inkFaint,
                                dx = { drag },
                                titleOf = titleOf,
                                onPiece = { k, pc -> putPiece(k, pc) },
                                onTag = { abs -> whoAbs = abs },
                                onLongPick = { id0, a0, a1 -> sel.pick(id0, a0, a1) },
                                onLongStretchTo = { id0, i0 -> sel.moveCap(id0, i0) },
                                onLongStretch = { p ->
                                    hitAt(p)?.let { (id0, i0) -> sel.moveCap(id0, i0) }
                                },
                                onLongEnd = { longEnd() },
                                onTap = { tapBlank() },
                                canTap = { canTap() },
                                inks = inksNow,
                                onHandleMove = { which, at ->
                                    dragging = true
                                    val (k0, i0) = hitAt(at) ?: return@PageCell
                                    if (which == 0) sel.moveDot(k0, i0) else sel.moveCap(k0, i0)
                                },
                                onHandleDrop = { dragging = false; longEnd() },
                                onHandlePush = { which, at ->
                                    /* 上下滚：只在越过屏幕上下沿时滚一小步；翻页档照旧按页翻。 */
                                    if (effNow.turn == TurnMode.FLIP) {
                                        edgeLatch.push(edgeAmount(at))
                                    } else {
                                        edgeStep(which, at)
                                    }
                                },
                                handleColor = s.flame,
                            )
                            PageCell(
                                cache = cache, cell = trio.next,
                                style = bodyStyle, padH = padH, faint = s.inkFaint,
                                dx = { drag + pw },
                                titleOf = titleOf,
                                onPiece = { k, pc -> putPiece(k, pc) },
                                onTag = { abs -> whoAbs = abs },
                                onLongPick = { id0, a0, a1 -> sel.pick(id0, a0, a1) },
                                onLongStretchTo = { id0, i0 -> sel.moveCap(id0, i0) },
                                onLongStretch = { p ->
                                    hitAt(p)?.let { (id0, i0) -> sel.moveCap(id0, i0) }
                                },
                                onLongEnd = { longEnd() },
                                onTap = { tapBlank() },
                                canTap = { canTap() },
                                inks = inksNow,
                                onHandleMove = { which, at ->
                                    dragging = true
                                    val (k0, i0) = hitAt(at) ?: return@PageCell
                                    if (which == 0) sel.moveDot(k0, i0) else sel.moveCap(k0, i0)
                                },
                                onHandleDrop = { dragging = false; longEnd() },
                                onHandlePush = { which, at ->
                                    /* 上下滚：只在越过屏幕上下沿时滚一小步；翻页档照旧按页翻。 */
                                    if (effNow.turn == TurnMode.FLIP) {
                                        edgeLatch.push(edgeAmount(at))
                                    } else {
                                        edgeStep(which, at)
                                    }
                                },
                                handleColor = s.flame,
                            )
                        }

                        /*
                         * 手柄拖出这一屏，攒够一页就翻。翻过一次之后，手指要回到屏里
                         * 才认下一次。
                         */
                        var edgeAcc by remember(cache) { mutableFloatStateOf(0f) }
                        var edgeArmed by remember(cache) { mutableStateOf(true) }
                        edgeLatch.push = { d ->
                            if (d == 0f) {
                                edgeAcc = 0f
                                edgeArmed = true
                            } else {
                                edgeAcc += d
                                if (edgeArmed && kotlin.math.abs(edgeAcc) >= 14f) {
                                    val dir = if (edgeAcc < 0f) -1 else 1
                                    edgeAcc = 0f
                                    edgeArmed = false
                                    /* 先算目标：动画结束后才动这一格，那时 ch 已经换了。 */
                                    val t0 = if (dir > 0) nextOf(ch, page) else prevOf(ch, page)
                                    turn(dir)
                                    /* 拖着手柄翻过去了：被拖那一头跟到新页的头一个字。新页还没画出来，
                                       位置按页表算，不等那一块上报。 */
                                    if (t0 != null && sel.on) {
                                        val pg0 = cache.pageAt(t0.first, t0.second)
                                        if (pg0 != null) {
                                            sel.moveCapAt(
                                                cellId(t0.first, t0.second), 0,
                                                cache.laid(t0.first).abs(pg0.start),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (a == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            T("正在铺纸…", size = 12, color = s.inkFaint)
                        }
                    } else {
                        // 上下滚的时候，「第几回、第几页」都得跟着眼睛走。
                        LaunchedEffect(list) {
                            snapshotFlow { list.firstVisibleItemIndex }.collect { bi ->
                                // 刚拖完条，滚过去的路上会路过大半本书。
                                // 这一秒内照滚动位置反算页码，条子会被一路拽着走。
                                if (System.currentTimeMillis() < quietUntil) return@collect
                                val abs = a.bFrom.getOrNull(bi) ?: return@collect
                                val c = a.chOfAbs(abs)
                                if (c != ch) ch = c
                                if (cache == null) return@collect
                                val pgs = cache.pages(c)
                                if (pgs.isEmpty()) return@collect
                                val ld = cache.laid(c)
                                // 夹在这一回的正文范围里。页表里记的是排版后那串字的位置，不是全书位置。
                                // 块会跨过章尾，不夹的话最后一页会被顶到 100%。
                                pageCount = pgs.size
                                page = pgs.indexOfLast { ld.abs(it.start) <= abs }
                                    .coerceIn(0, pgs.size - 1)
                            }
                        }
                        // 念到哪，屏幕跟到哪。同一页内不重启滚动动画，一句一句排着队滚。
                        /* 把正在念的那个字摆到屏幕上。已经在舒服的那一带就不动，每句都滚反而晃。 */
                        suspend fun follow(abs: Int) {
                            val bi = a.blockOf(abs).coerceIn(0, (a.bCount - 1).coerceAtLeast(0))
                            val vh = list.layoutInfo.viewportSize.height
                            if (vh <= 0) return
                            val want = (vh * 0.22f).toInt()
                            val bandLo = (vh * 0.10f).toInt()
                            /* 控制条展开时，底下那一条不算「看得见」。 */
                            val bandHi = (vh * 0.55f).toInt().coerceAtMost(
                                if (deskTopWin < Float.MAX_VALUE / 2f) {
                                    (deskTopWin - listTop - 24f).toInt()
                                } else Int.MAX_VALUE
                            )

                            val bid = -(bi + 1).toLong()
                            var rec = pieces[bid]
                            if (rec == null) {
                                // 这一块还没画出来。先把它滚进视口，等它画完再来一次。
                                autoScroll = true
                                runCatching { list.scrollToItem(bi) }
                                withFrameNanos { }
                                withFrameNanos { }
                                autoScroll = false
                                rec = pieces[bid]
                            }
                            if (rec == null) return

                            /* 落在块外时给 −1，别拿夹取后的值画。 */
                            val r = if (abs < rec.bookFrom || abs > rec.bookTo) -1
                                else (rec.laid.rendered(abs) - rec.from).coerceIn(0, rec.len)
                            val box = runCatching {
                                if (r >= 0) rec.lay.getBoundingBox(r) else null
                            }.getOrNull()
                            val y = box?.top ?: 0f          // 这一行离块顶的像素

                            /* 这一行现在就在那一带里：不动。 */
                            val topNow = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == bi }
                            if (topNow != null && box != null) {
                                val curTop = topNow.offset + y
                                val curBot = topNow.offset + box.bottom
                                if (curTop >= bandLo && curBot <= bandHi) return
                            }

                            /* 目标位置不能是负数。 */
                            val target = ((y - want).toInt()).coerceIn(0, y.toInt().coerceAtLeast(0))
                            /* 走到这儿说明这一块整块不在视口里，滚过去。 */
                            autoScroll = true
                            runCatching { list.animateScrollToItem(bi, target) }
                            delay(120)
                            autoScroll = false
                        }

                        /*
                         * 念到哪就摆到哪儿。不在那一带才动，在就不动，不认方向、不认手指，
                         * 往上往下拖出去，念到下一句都会被拉回来。
                         */
                        LaunchedEffect(list, a, book.id, alignTick) {
                            BookPlayer.flow.collect { st ->
                                /* 同上：暂停着挪位置，画面也得跟过去。 */
                                if (st.srcStart < 0) return@collect
                                if (!BookPlayer.owns(book.id)) return@collect
                                if (sel.on || dragging) return@collect
                                if (list.isScrollInProgress) return@collect
                                if (System.currentTimeMillis() < quietUntil) return@collect
                                if (st.chapter !in chapters.indices) return@collect
                                val abs = a.chStart.getOrElse(st.chapter) { 0 } + st.srcStart
                                follow(abs)
                            }
                        }
                        LazyColumn(
                            state = list,
                            /* 选字的时候照样能滚。锁滚动能防选区错位，但拖手柄到屏幕边缘就选不下去了。 */
                            modifier = Modifier
                                .fillMaxSize()
                                // 记下列表在窗口里的纵向起点。选区那套坐标是「窗口坐标」，
                                // 要减掉这个才能和可视区比。
                                .onGloballyPositioned { c -> listTop = c.positionInWindow().y },
                            contentPadding = PaddingValues(start = padH, end = padH, top = 4.dp, bottom = 180.dp),
                        ) {
                            items(count = a.bCount, key = { k -> a.bFrom[k] }) { bi ->
                                /* 这一块的章、这一章的签。章一换或签子重算，块自己重排。 */
                                val bc = runCatching { a.pCh[a.bParaFrom[bi]] }.getOrDefault(0)
                                BlockText(
                                    a = a, bi = bi, style = bodyStyle,
                                    tag = if (markOn) tagOf(bc) else null,
                                    tagSig = if (markOn) markTick + 1 else 0,
                                    paraGap = effNow.paraGap,
                                    onTag = { abs -> whoAbs = abs },
                                    onLongPick = { id0, a0, a1 -> sel.pick(id0, a0, a1) },
                                    onLongStretchTo = { id0, abs -> sel.moveCap(id0, abs) },
                                    onLongStretch = { p ->
                                    hitAt(p)?.let { (id0, abs) -> sel.moveCap(id0, abs) }
                                },
                                    onLongEnd = { longEnd() },
                                    id = -(bi + 1).toLong(),
                                    onPiece = { k, pc -> putPiece(k, pc) },
                                    onTap = { tapBlank() },
                                    canTap = { canTap() },
                                    inks = inksNow,
                                    onHandleMove = { which, at ->
                                        dragging = true
                                        val (k0, i0) = hitAt(at) ?: return@BlockText
                                        if (which == 0) sel.moveDot(k0, i0) else sel.moveCap(k0, i0)
                                    },
                                    onHandleDrop = { dragging = false; longEnd() },
                                    onHandlePush = { which, at ->
                                    /* 上下滚：只在越过屏幕上下沿时滚一小步；翻页档照旧按页翻。 */
                                    if (effNow.turn == TurnMode.FLIP) {
                                        edgeLatch.push(edgeAmount(at))
                                    } else {
                                        edgeStep(which, at)
                                    }
                                },
                                    handleColor = s.flame,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!settled) Box(
            Modifier.fillMaxSize().then(
                if (hasOwnBg) Modifier else Modifier.background(s.ground)
            )
        )

        val a = atlas
        AnimatedVisibility(
            visible = desk && !sel.on,
            enter = slideInVertically(tween(200)) { it } + fadeIn(),
            exit = slideOutVertically(tween(170)) { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(Modifier.onGloballyPositioned { deskTopWin = it.positionInWindow().y }) {
            Desk(
                title = chapterTitle,
                ch = ch,
                no = chNos.getOrElse(ch) { 0 },
                totalCh = chapters.size,
                chName = chapters.getOrNull(ch)?.title?.trim().orEmpty(),
                page = page,
                pageCount = pageCount,
                leftCh = leftCh,
                progress = if (effNow.turn == TurnMode.FLIP) {
                    if (pageCount <= 1) 0f else page.toFloat() / (pageCount - 1)
                } else if (pageCount <= 1) 0f else page.toFloat() / (pageCount - 1),
                playing = playing,
                rate = rate,
                stopChapters = settings.stopChapters,
                sleepLeft = sleepLeft,
                onBack = onBack,
                onToc = { toc = true },
                onSet = { bookSet = true },
                onSeek = { frac ->
                    /* 只挪画面不动声音：改播放位置会让正在念的那一句跳掉。 */
                    quietUntil = System.currentTimeMillis() + 2200
                    val n = pageCount.coerceAtLeast(1)
                    val target = (frac * (n - 1)).roundToInt().coerceIn(0, n - 1)
                    val a2 = atlas
                    val cc = cacheRef
                    var charAt = -1
                    if (a2 != null && cc != null) {
                        val pgs = cc.pages(ch)
                        val pg = pgs.getOrNull(target.coerceIn(0, pgs.size - 1))
                        if (pg != null) charAt = cc.laid(ch).relIn(pg.start)
                    }
                    page = target
                    wantAt = -1
                    if (effNow.turn != TurnMode.FLIP && a2 != null && charAt >= 0) {
                        val abs = a2.chStart.getOrElse(ch) { 0 } + charAt
                        scope.launch { list.scrollToItem(a2.blockOf(abs)) }
                    }
                },
                onPrevCh = {
                    if (ch > 0) {
                        ch -= 1; wantAt = 0; page = 0
                        val a2 = atlas
                        if (effNow.turn != TurnMode.FLIP && a2 != null) {
                            scope.launch { list.scrollToItem(a2.blockOf(a2.chStart.getOrElse(ch) { 0 })) }
                        }
                        /* 声音跟着走。只翻画面的话，跟读下一秒就把这一页拉回耳朵还在的那一章。 */
                        if (BookPlayer.holds(book.id)) BookPlayer.holder?.jump(ch)
                    }
                },
                onNextCh = {
                    if (ch + 1 < chapters.size) {
                        ch += 1; wantAt = 0; page = 0
                        val a2 = atlas
                        if (effNow.turn != TurnMode.FLIP && a2 != null) {
                            scope.launch { list.scrollToItem(a2.blockOf(a2.chStart.getOrElse(ch) { 0 })) }
                        }
                        if (BookPlayer.holds(book.id)) BookPlayer.holder?.jump(ch)
                    }
                },
                onPrevLine = { stepLine(-1) },
                onNextLine = { stepLine(1) },
                onPlay = {
                    if (playing) {
                        BookPlayer.holder?.pauseNow()
                    } else if (BookPlayer.holds(book.id)) {
                        /* 这一场还在：接着放那一条已经合成好的音频，不重新起一场。 */
                        BookPlayer.holder?.resumeNow()
                    } else {
                        startFromHere()
                    }
                },
                onRate = { rateOpen = true },
                onTimer = { timerOpen = true },
                onStopPick = { stopOpen = true },
                // 「不听了」：连通知一起收掉。
                onQuit = { BookPlayer.quit() },
                hasSession = mine,
            )
            }
        }

        /* 控制条收起时它那份顶边作废：正文不必给它让位。 */
        LaunchedEffect(desk, sel.on) {
            if (!(desk && !sel.on)) deskTopWin = Float.MAX_VALUE
        }

        /*
         * 回到前台时把跟读那两条叫醒一次。
         * 它们在后台被取消过，回来时流里没有新值，不叫就停在旧页面。
         */
        val life = LocalLifecycleOwner.current
        DisposableEffect(life) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) alignTick++
            }
            life.lifecycle.addObserver(obs)
            onDispose { life.lifecycle.removeObserver(obs) }
        }

        // 念多快 / 听到哪 / 定时关闭都挂在这一层。放进控制条那个 Box 会被它的高度裁掉。
        if (rateOpen) {
            SheetPop(title = "念多快", onClose = { rateOpen = false }) {
                RatePanel(
                    rate = rate,
                    onPick = { r ->
                        bookRate = r
                        app.shelf.setRate(book.id, r)
                        bookNow = bookNow.copy(rate = r)
                        BookPlayer.holder?.setRate(r)
                    },
                )
            }
        }
        /* 连听几章。数含此刻这一章，1 就是念完本章停。 */
        if (stopOpen) {
            SheetPop(title = "听到哪", onClose = { stopOpen = false }) {
                FlowChips(STOP_CHOICES.map { it to stopLabel(it) }, settings.stopChapters) { n ->
                    app.field.edit { it.copy(stopChapters = n) }
                    BookPlayer.holder?.setStopChapters(n)
                    stopOpen = false
                }
            }
        }
        /* 点名字签就地挑人，一步。 */
        whoAbs?.let { abs ->
            /* 这一签在哪一章。上下滚那一档一屏跨几章，签子可能来自下一章；按「当前读的那一章」存 pin，位置就偏了一整章，改了不生效。 */
            val pinCh = atlas?.chOfAbs(abs) ?: ch
            /* 候选人是这本书里数出来的所有人，不是「配过音色的角色表」。 */
            val cb0 = runCatching {
                com.pagefold.reader.book.RuleCodec
                    .fromJson(bookNow.castJson.ifBlank { settings.castJson })
            }.getOrDefault(com.pagefold.reader.book.CastBook())
            val roles = rowsOf(cb0).map { it.name }
            val cur = whoAt(abs)?.takeIf { it != UNKNOWN }
            com.pagefold.reader.ui.PickWho(
                title = "这一句谁在说",
                roles = roles,
                current = cur,
                onPick = { who ->
                    val cb = com.pagefold.reader.book.RuleCodec
                        .fromJson(bookNow.castJson.ifBlank { settings.castJson })
                    /* 这一句的原文，存进 pin 里给台账看。只取这一句，不整本读。 */
                    val e = runCatching {
                        val rel0 = (abs - (chapters.getOrNull(pinCh)?.start ?: 0)).coerceAtLeast(0)
                        app.shelf.readChapter(book.id, pinCh).let { lineSrc ->
                            if (rel0 in lineSrc.indices) {
                                var k = rel0
                                while (k < lineSrc.length && lineSrc[k] != '\u300D' &&
                                    lineSrc[k] != '\u201D' && lineSrc[k] != '\n'
                                ) k++
                                lineSrc.substring(rel0, k).take(120)
                            } else ""
                        }
                    }.getOrDefault("")
                    /* 签子上带的是全书偏移（跟 Laid 的坐标一致）。 */
                    val rel = (abs - (chapters.getOrNull(pinCh)?.start ?: 0)).coerceAtLeast(0)
                    val keep = cb.pins.filterNot { it.ch == pinCh && it.at == rel }
                    val next = cb.copy(pins = keep + com.pagefold.reader.book.Pin(pinCh, rel, who, e))
                    val json = com.pagefold.reader.book.RuleCodec.toJson(next)
                    app.shelf.setCast(book.id, json)
                    bookNow = bookNow.copy(castJson = json)
                    castVer++
                    recue = true
                    whoAbs = null
                },
                onClose = { whoAbs = null },
            )
        }

        if (timerOpen) {
            TimerPop(
                leftSec = sleepLeft,
                onStart = { sec ->
                    Sleep.startSec(sec)
                    sleepLeft = Sleep.leftSec()
                    timerOpen = false
                },
                onClear = {
                    Sleep.stop()
                    sleepLeft = 0
                    timerOpen = false
                },
                onClose = { timerOpen = false },
            )
        }


        /*
         * 选区工具条。位置由它自己算：它要读列表此刻滚到哪儿，
         * 读在这一层会让整页每滚一帧重组一次。
         */
        SelBar(
            sel = sel,
            pieces = pieces,
            list = list,
            listTop = listTop,
            rootAt = rootAt,
            rootW = rootW,
            screenH = screenH,
            onRect = { barRect = it },
            onCopy = {
                runCatching { copySel() }
                sel.clear()
            },
            onRead = {
                /* 先取起点再收选区：收完这几格就空了。起点取书里靠前那一头。 */
                val at = if (sel.on) sel.loAbs else -1
                val a2 = atlas
                sel.clear()
                scope.launch {
                    runCatching {
                        if (a2 == null || at < 0) {
                            startListen(fromStore = true)
                        } else {
                            val c2 = a2.chOfAbs(at)
                            feed.rate = rate
                            beginAt(
                                app, feed, c2,
                                (at - a2.chStart.getOrElse(c2) { 0 }).coerceAtLeast(0),
                                effNow, bookNow.tuneJson,
                            )
                        }
                    }
                }
            },
        )

        /* 两个球由字块自己画、自己接拖动，见 [TextBlock]。这一层不再摆球。 */

        if (toc) {
            TocSheet(
                titles = chapters.map { it.title },
                current = ch,
                onPick = { i ->
                    ch = i.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
                    /* 页码一起归零：同步那条按 (章, 页) 找下标，留着旧页码会落到新章的第三、四页。 */
                    page = 0
                    wantAt = 0
                    val a2 = atlas
                    if (effNow.turn != TurnMode.FLIP && a2 != null) {
                        scope.launch { list.scrollToItem(a2.blockOf(a2.chStart.getOrElse(ch) { 0 })) }
                    }
                    toc = false
                },
                onClose = { toc = false },
            )
        }
        if (bookSet) {
            BookSetSheet(
                settings = settings,
                book = bookNow,
                app = app,
                title = chapterTitle,
                onCast = { castOpen = true },
                narName = castNow.narratorVoice,
                diaName = castNow.defaultVoice,
                onVoice = { narrator, name ->
                    val base = RuleCodec.fromJson(bookNow.castJson.ifBlank { settings.castJson })
                    val next = if (narrator) base.copy(narrator = name) else base.copy(dialog = name)
                    val json = RuleCodec.toJson(next)
                    app.shelf.setCast(book.id, json)
                    bookNow = bookNow.copy(castJson = json)
                    castVer++
                    // 音色变了，旧那段音频就不作数了：缓存键里带音色，天然分开。
                    // 但正在放的那一段还是老音色，得从这一句重新开口。
                    recue = true
                },
                onStyle = { narrator, style ->
                    val base = RuleCodec.fromJson(bookNow.castJson.ifBlank { settings.castJson })
                    val next = if (narrator) base.copy(narratorStyle = style) else base.copy(dialogStyle = style)
                    val json = RuleCodec.toJson(next)
                    app.shelf.setCast(book.id, json)
                    bookNow = bookNow.copy(castJson = json)
                    castVer++
                    recue = true
                },
                prep = prep,
                chLabel = { c ->
                    com.pagefold.reader.book.ChapterNo.label(
                        chNos.getOrElse(c) { 0 }, c, chapters.getOrNull(c)?.title.orEmpty(),
                    )
                },
                chFull = { c ->
                    /* 目录里那一行原样写；没名的章写「第几章」。 */
                    chapters.getOrNull(c)?.title?.trim().orEmpty().ifBlank {
                        com.pagefold.reader.book.ChapterNo.label(
                            chNos.getOrElse(c) { 0 }, c, "",
                        )
                    }
                },
                chCount = chapters.size,
                nowCh = ch,
                onPrefetch = { wantFrom, wantEnd ->
                    /* 正在备的时候，这颗按钮是「停手」。备货在后台跑，不占这一场。 */
                    if (prep?.running == true) {
                        com.pagefold.reader.play.Prep.stop()
                    } else {
                        val last = (chapters.size - 1).coerceAtLeast(0)
                        val from = wantFrom.coerceIn(0, last)
                        val to = wantEnd.coerceIn(from, last)
                        com.pagefold.reader.play.Prep.start(
                            app, feed, book.id, from, to, effNow, bookNow.tuneJson,
                        )
                    }
                },
                onTune = { j ->
                    app.shelf.setTune(book.id, j)
                    bookNow = bookNow.copy(tuneJson = j)
                },
                onClose = { bookSet = false },
            )
        }
        if (castOpen) {
            /*
* 派角是一整屏：不透明底、自己吃状态栏，正文与控制条不露出来。
*/
            CastScreen(
                bookNow, app,
                onChanged = {
                    castVer++
                    bookNow = app.shelf.all().firstOrNull { it.id == book.id } ?: bookNow
                },
                /* 点「跳到书里」：翻到那一章那一句，两层都收掉，回正文。 */
                onJump = { c, at ->
                    /* 派角的改动是写进书架的那一份，这一页拿的还是进来时的旧快照。 */
                    bookNow = app.shelf.all().firstOrNull { it.id == book.id } ?: bookNow
                    castOpen = false
                    bookSet = false
                    wantAt = at
                    jumpFlash = true
                    ch = c.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
                },
                chapters = chapters,
                sheet = false,
                onBack = { castOpen = false },
            )
        }

        /* 一句话条。让开状态栏，横着留足边，四秒自己走。 */
        ps.error?.let { m ->
            var alive by remember(m) { mutableStateOf(true) }
            LaunchedEffect(m) {
                delay(4200)
                alive = false
                // 把这条从播放状态里撤掉，免得下次进页面又看见。
                BookPlayer.forget()
            }
            if (alive) {
                Box(
                    Modifier.align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 66.dp)
                ) {
                    Row(
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .background(s.surface)
                            .border(1.dp, s.bad.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) { T(m, size = 11, color = s.bad) }
                }
            }
        }
    }
}

private fun profileOf(app: App, book: BookMeta, s: Settings): CastProfile {
    val own = book.castJson.ifBlank { s.castJson }
    val cb = if (own.isNotBlank()) RuleCodec.fromJson(own) else null
    // 存下来的那个名字未必还在音色库里。
    // 先看它在不在音色库里，不在就按开着的声源给一副，再不行留空，空就是「未设置」。
    val pool = Catalog.ours(s.engines, app.box.custom())
    val narWant = cb?.narrator?.ifBlank { s.narratorVoice } ?: s.narratorVoice
    val diaWant = cb?.dialog?.ifBlank { s.defaultVoice } ?: s.defaultVoice
    /* 引擎认谁：勾上的名单 + 角色自己的名字。词表里点掉的词不算，那一格点的就是「别拿它认人」。 */
    val off = cb?.off.orEmpty().toSet()
    val known = LinkedHashSet<String>()
    val canon = LinkedHashMap<String, String>()
    cb?.pool?.filter { it.on }?.forEach { n ->
        if (n.name in off) return@forEach
        known += n.name
        n.alt.forEach { if (it.isNotBlank() && it !in off) { known += it; canon[it] = n.name } }
    }
    cb?.roles?.forEach { r ->
        if (r.name.isNotBlank() && r.name !in off && r.name !in cb.labels()) {
            known += r.name
            r.alt.forEach { if (it.isNotBlank() && it !in off) { known += it; canon[it] = r.name } }
        }
    }
    val ban = if (known.isEmpty()) null else Ban(
        names = known,
        gender = cb?.sex.orEmpty(),
        packs = cb?.packs.orEmpty(),
        extraVerb = cb?.extraVerb.orEmpty(),
        extraAdv = cb?.extraAdv.orEmpty(),
        extraTitle = cb?.extraTitle.orEmpty(),
        off = cb?.off.orEmpty(),
        canon = canon,
        /* 和句库同一份自称投票。 */
        self = com.pagefold.reader.book.Lines.selfOf(app, book.id),
    )
    return CastProfile(
        narratorVoice = AutoCast.resolve(pool, s.engines, narWant, dialog = false),
        defaultVoice = AutoCast.resolve(pool, s.engines, diaWant, dialog = true),
        narratorStyle = cb?.narratorStyle?.ifBlank { s.narratorStyle } ?: s.narratorStyle,
        dialogStyle = cb?.dialogStyle?.ifBlank { s.dialogStyle } ?: s.dialogStyle,
        rules = cb?.active().orEmpty(),
        voices = cb?.voiceMap().orEmpty(),
        styles = cb?.styleMap().orEmpty(),
        ban = ban,
    )
}

private suspend fun beginAt(
    app: App,
    feed: Feed,
    ch: Int,
    rel: Int,
    s: Settings,
    tune: String,
) {
    try {
        beginAtUnsafe(app, feed, ch, rel, s, tune)
    } catch (e: CancellationException) {
        /* 换章、退出去都会 cancel 这一场。取消不是「切句失败」，别报那句话。 */
        throw e
    } catch (e: Throwable) {
        /* 走到这儿是切句或取章出了问题，不是念不出来。 */
        BookPlayer.say("这一章还没切好句，先翻两页再开口")
    }
}

private suspend fun beginAtUnsafe(
    app: App,
    feed: Feed,
    ch: Int,
    rel: Int,
    s: Settings,
    tune: String,
) {
    val raw = withContext(Dispatchers.IO) { feed.linesOf(ch) }
    if (raw.isEmpty()) {
        BookPlayer.say("这一章没切出句子，先停在这儿")
        return
    }
    var at = raw.indexOfFirst { it.srcEnd > rel }
    if (at < 0) at = raw.size - 1
    val head = raw[at]
    val cut = (rel - head.srcStart).coerceIn(0, head.text.length)

    // 只用真正念得出来的音色。一副都没有就直说，别拿写死的名字去念。
    val pool = Catalog.ours(s.engines, app.box.custom())
    if (pool.isEmpty()) {
        BookPlayer.say("还没开音色。去定音里开一路声源。")
        return
    }

    val f2 = if (cut <= 0) feed else Feed(
        book = feed.book,
        id = feed.id,
        count = feed.count,
        titleOf = feed.titleOf,
        rate = feed.rate,
        onPos = feed.onPos,
        linesOf = { i ->
            val ls = feed.linesOf(i)
            // 空章节：整章空白，或者切句没切出东西。空表上 coerceIn 会抛。
            if (i != ch || ls.isEmpty()) ls
            else ls.toMutableList().also { m ->
                val l = m[at.coerceIn(0, m.size - 1)]
                val body = l.text.substring(cut.coerceAtMost(l.text.length))
                val lead = body.length - body.trimStart().length
                m[at.coerceIn(0, m.size - 1)] = l.copy(
                    text = body.trimStart(),
                    srcStart = (l.srcStart + cut + lead).coerceAtLeast(0),
                )
            }
        },
    )

    // 手上这一场念的是别的书就先停掉。
    val cur = BookPlayer.flow.value
    if (cur.book.isNotEmpty() && cur.book != f2.book) BookPlayer.holder?.stopNow()

    BookPlayer.run(app) {
        it.play(f2, ch, at.coerceIn(0, raw.size - 1), s, pool, tune = tune)
    }
}

// ───────────────────────── 正文 ─────────────────────────

@Composable
private fun BlockText(
    a: Atlas,
    bi: Int,
    style: TextStyle,
    onTap: () -> Unit,
    canTap: () -> Boolean,
    /** 这一块的身份，随位置一起交上去。 */
    id: Long,
    onPiece: (Long, SelPiece?) -> Unit,
    onTag: ((Int) -> Unit)? = null,
    /** 这一块的名字签，和它的「第几版」[tagSig]。 */
    tag: java.util.SortedMap<Int, String>? = null,
    tagSig: Int = 0,
    /** 「段间距」那一格。整章分块画，块内和块间都得按同一格走。 */
    paraGap: Int = 0,
    /** 长按落在一个词上：块身份、块内起止下标。 */
    onLongPick: ((Long, Int, Int) -> Unit)? = null,
    /** 长按后手指挪到哪儿：块身份、块内下标。 */
    onLongStretchTo: ((Long, Int) -> Unit)? = null,
    /** 长按后手指挪到哪儿（窗口坐标，拖出这一块时才用）。 */
    onLongStretch: ((Offset) -> Unit)? = null,
    /** 松手。 */
    onLongEnd: (() -> Unit)? = null,
    /** 这一块要铺的底色。 */
    inks: Inks? = null,
    /** 手柄：按住拖动、松手。 */
    onHandleMove: ((Int, Offset) -> Unit)? = null,
    onHandleDrop: (() -> Unit)? = null,
    /** 按住手柄不动时每帧推一次：哪一头、窗口坐标。滚不滚由调用方定。 */
    onHandlePush: ((Int, Offset) -> Unit)? = null,
    /** 手柄的颜色。 */
    handleColor: Color = Color.Unspecified,
) {
    val laid = remember(a, bi, style, tag, tagSig, paraGap) {
        val f = a.bParaFrom.getOrElse(bi) { 0 }
        val t = a.bParaTo.getOrElse(bi) { f }
        val c = if (f < a.pCh.size) a.pCh[f] else 0
        val title = if (f == a.pStartOf(c)) a.chTitle.getOrElse(c) { "" } else ""
        /* 块是段区间，不是整章，直接把这一块的段范围交给 Laid，别让它从章首排到章尾。 */
        Laid(a, c, style, tag, Color.Unspecified, f, t, title, paraGap).also { it.growAll() }
    }
    /* 块与块之间也是一条段界（一块正好收在段尾），底下补上同样的间距。 */
    val gap = with(LocalDensity.current) { laid.gapSp.sp.toDp() }
    DisposableEffect(id) { onDispose { onPiece(id, null) } }
    Box(Modifier.padding(bottom = gap)) {
        TextBlock(
            laid = laid, from = 0, to = laid.len, style = style,
            onTap = onTap, canTap = canTap,
            id = id, onPiece = onPiece, onTag = onTag,
            onLongPick = onLongPick, onLongStretchTo = onLongStretchTo,
            onLongStretch = onLongStretch, onLongEnd = onLongEnd,
            inks = inks,
            onHandleMove = onHandleMove, onHandleDrop = onHandleDrop,
            onHandlePush = onHandlePush,
            handleColor = handleColor,
        )
    }
}

/**
 * [from] 到 [to] 在排版结果里逐行的贴字矩形，坐标是文本局部。
 *
 * 行首尾的空白跳过：段首缩进和行尾留白不该被框进去。
 */
private fun TextLayoutResult.inkRects(from: Int, to: Int): List<Rect> {
    val text = layoutInput.text
    val n = text.length
    val a = from.coerceIn(0, n)
    val b = to.coerceIn(a, n)
    if (a >= b || lineCount <= 0) return emptyList()
    val la = getLineForOffset(a)
    val lb = getLineForOffset(b - 1)
    if (la < 0 || lb < la) return emptyList()
    val out = ArrayList<Rect>(lb - la + 1)
    for (line in la..lb) {
        if (line >= lineCount) break
        val s0 = maxOf(a, getLineStart(line))
        val e0 = minOf(b, getLineEnd(line, true))
        if (e0 <= s0) continue
        var i = s0
        while (i < e0 && text[i].isWhitespace()) i++
        var j = e0
        while (j > i && text[j - 1].isWhitespace()) j--
        if (j <= i) continue
        val l = runCatching { getBoundingBox(i) }.getOrNull() ?: continue
        val r = runCatching { getBoundingBox(j - 1) }.getOrNull() ?: continue
        if (r.right <= l.left) continue
        out.add(Rect(l.left, getLineTop(line), r.right, getLineBottom(line)))
    }
    return out
}

/** 翻页那一档的一格：正文加页脚。三格并排，靠外层的位移决定看见哪一格。 */
@Composable
private fun PageCell(
    cache: ChapterCache,
    cell: Pair<Int, Int>?,
    style: TextStyle,
    padH: androidx.compose.ui.unit.Dp,
    faint: Color,
    dx: () -> Float,
    titleOf: (Int) -> String,
    onPiece: (Long, SelPiece?) -> Unit,
    onTag: (Int) -> Unit,
    onLongPick: (Long, Int, Int) -> Unit,
    onLongStretchTo: (Long, Int) -> Unit,
    onLongStretch: (Offset) -> Unit,
    onLongEnd: () -> Unit,
    onTap: () -> Unit,
    canTap: () -> Boolean,
    /** 这一页要铺的底色。 */
    inks: Inks? = null,
    /** 手柄：按住拖动、松手。 */
    onHandleMove: ((Int, Offset) -> Unit)? = null,
    onHandleDrop: (() -> Unit)? = null,
    /** 按住手柄不动时每帧推一次：哪一头、窗口坐标。滚不滚由调用方定。 */
    onHandlePush: ((Int, Offset) -> Unit)? = null,
    /** 手柄的颜色。 */
    handleColor: Color = Color.Unspecified,
) {
    /* 页表多切出一页，这一格跟着换内容；只读不断言，别把它当重启条件。 */
    @Suppress("UNUSED_VARIABLE") val ver = cache.ver
    /* 这一页还没切出来：催一次。切页由备页那条路负责，这里只补缺。 */
    LaunchedEffect(cell) {
        if (cell != null && cache.pageAt(cell.first, cell.second) == null) {
            cache.ensure(cell.first, cell.second + 1)
        }
    }
    /* 页码越界或那一页还没切出来，就画这一章手上最后那一页：屏上不留空纸。 */
    val c0 = cell
    val total = if (c0 == null) 0 else cache.pageTotal(c0.first)
    val idx = if (c0 == null) -1 else c0.second.coerceIn(0, (total - 1).coerceAtLeast(0))
    val pg = if (c0 != null && idx >= 0) cache.pageAt(c0.first, idx) else null
    val myId = if (c0 != null && pg != null) cellId(c0.first, idx) else 0L
    /*
     * 这一格换页或退出组合时把旧页从 [pieces] 摘掉。
     * 不摘的话屏外那几页一直留在表里，选区会按它们各自的旧坐标一起铺出来。
     */
    DisposableEffect(myId) { onDispose { if (myId != 0L) onPiece(myId, null) } }
    Box(Modifier.fillMaxSize().offset { IntOffset(dx().roundToInt(), 0) }) {
        if (c0 != null && pg != null) {
            val ld = cache.laid(c0.first)
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(start = padH, end = padH, top = 14.dp, bottom = 26.dp)
                    .clipToBounds()
            ) {
                TextBlock(
                    laid = ld, from = pg.start, to = pg.end,
                    style = style,
                    lines = pg.lines,
                    onTag = onTag,
                    onLongPick = onLongPick,
                    onLongStretchTo = onLongStretchTo,
                    onLongStretch = onLongStretch,
                    onLongEnd = onLongEnd,
                    id = cellId(c0.first, idx),
                    onPiece = onPiece,
                    onTap = onTap,
                    canTap = canTap,
                    inks = inks,
                    onHandleMove = onHandleMove, onHandleDrop = onHandleDrop,
                    onHandlePush = onHandlePush,
                    handleColor = handleColor,
                )
            }
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = padH, end = padH, bottom = 10.dp)
                    .fillMaxWidth()
                    .height(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                /* 这一章切完才写总数。 */
                T(
                    if (cache.allPages(c0.first)) "${idx + 1} / $total" else "${idx + 1}",
                    size = 10, color = faint,
                )
                Spacer(Modifier.weight(1f))
                T(titleOf(c0.first), size = 10, color = faint, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TextBlock(
    laid: Laid,
    from: Int,
    to: Int,
    style: TextStyle,
    onTap: () -> Unit,
    canTap: () -> Boolean,
    /** 这一块的身份。 */
    id: Long,
    /** 这一块的位置、字数、排版结果交上去，选区的底色和手柄按它算。 */
    onPiece: (Long, SelPiece?) -> Unit,
    /** 这一页最多画几行。 */
    lines: Int = 0,
    /** 点到名字签上。参数是那一段的全书偏移。 */
    onTag: ((Int) -> Unit)? = null,
    /** 长按落在一个词上：块身份、全书起止偏移。 */
    onLongPick: ((Long, Int, Int) -> Unit)? = null,
    /** 长按后手指挪到哪儿：块身份、全书偏移（手指还压在这块上时用）。 */
    onLongStretchTo: ((Long, Int) -> Unit)? = null,
    /** 长按后手指挪到哪儿（窗口坐标，拖出这一块时才用）。 */
    onLongStretch: ((Offset) -> Unit)? = null,
    /** 松手。 */
    onLongEnd: (() -> Unit)? = null,
    /** 这一块要铺的底色。null = 没有。 */
    inks: Inks? = null,
    /** 手柄被按住、被拖动。参数＝哪一头（0 起点 / 1 终点）、窗口坐标。 */
    onHandleMove: ((Int, Offset) -> Unit)? = null,
    /** 手柄松手。 */
    onHandleDrop: (() -> Unit)? = null,
    /** 按住手柄不动时每帧推一次：哪一头、窗口坐标。滚不滚由调用方定。 */
    onHandlePush: ((Int, Offset) -> Unit)? = null,
    /** 手柄的颜色。 */
    handleColor: Color = Color.Unspecified,
) {
    val density0 = LocalDensity.current
    // 和切页那边用的是同一个取字法：掐掉页尾换行，两边量出来、画出来才是同一份。
    val body = remember(laid, from, to) { laid.slice(from, to) }
    val lay = remember(laid, from) { Slot<TextLayoutResult>() }
    var inWindow by remember { mutableStateOf(Rect.Zero) }
    val bookFrom = remember(laid, from) { laid.abs(from) }
    val bookTo = remember(laid, from, to) { laid.abs(to).coerceAtLeast(laid.abs(from) + 1) }
    /* 排版结果换一份就加一。上报放在副作用里，别在布局回调里写状态。 */
    var layVer by remember(laid, from) { mutableIntStateOf(0) }
    LaunchedEffect(layVer, inWindow) {
        val l = lay.v ?: return@LaunchedEffect
        if (inWindow.width <= 0f) return@LaunchedEffect
        onPiece(id, SelPiece(id, laid, from, bookFrom, bookTo, l, inWindow))
    }

    /** 这一块要铺的底色，坐标是本块排版结果里的坐标。选区优先于朗读高亮。 */
    val inkLocal: () -> List<Pair<androidx.compose.ui.geometry.Rect, Color>> = {
        val io = inks
        val l = lay.v
        val n = body.length
        if (io == null || l == null || n <= 0) emptyList()
        else if (io.on) {
            /*
             * 端点那一块用它自己记的块内下标，中间整块铺满。
             * 在不在选区里按块的先后认：[pieceOrder] 在两种翻法下都单调，
             * 不经过原文位置换算，那个换算在名字签与段间空行处会退回去，
             * 跨章选一段时中间的块就会被误判成「不在范围内」。
             */
            val me = pieceOrder(id)
            if (me < io.loOrd || me > io.hiOrd) emptyList()
            else {
                val both = io.dotId == id && io.capId == id
                val dFirst = io.dotFirst
                /* 中间那几块从正文起画：块首那两行是章名，不该跟着铺色。 */
                val mid = laid.headLen.coerceIn(0, n)
                val a = when {
                    both -> minOf(io.dotLocal, io.capLocal)
                    io.dotId == id -> if (dFirst) io.dotLocal else mid
                    io.capId == id -> if (dFirst) mid else io.capLocal
                    else -> mid
                }.coerceIn(0, n)
                val b = when {
                    both -> maxOf(io.dotLocal, io.capLocal) + 1
                    io.dotId == id -> if (dFirst) n else io.dotLocal + 1
                    io.capId == id -> if (dFirst) io.capLocal + 1 else n
                    else -> n
                }.coerceIn(a, n)
                if (b <= a) emptyList() else l.inkRects(a, b).map { it to io.selColor }
            }
        } else if (io.marking) {
            /*
             * 只有真和这一块相交才画。两头先夹到本块的原文范围里；
             * 落在块外的不能夹到块首，夹了就变成每块开头一小段不相干的高亮。
             */
            val lo = maxOf(io.markLo, bookFrom)
            val hi = minOf(io.markHi, bookTo)
            if (hi <= lo) emptyList()
            else {
                val a = (laid.rendered(lo) - from).coerceIn(0, n)
                val b = (laid.rendered(hi - 1) - from + 1).coerceIn(0, n)
                if (b <= a) emptyList() else l.inkRects(a, b).map { it to io.hlColor }
            }
        } else emptyList()
    }

    /*
     * 正在拖的那个球：手指此刻在窗口里的哪儿，哪一头。
     * 存窗口坐标而不是块内坐标，块会随内容滚动，块内坐标换算出来的位置会跟着漂。
     */
    var heldWin by remember { mutableStateOf<Offset?>(null) }
    var hWhich by remember { mutableIntStateOf(0) }
    /** 压着块内第 [i] 个字的球落在哪儿，块内坐标。[tail] = 贴字框右沿。 */
    fun handleLocal(i: Int, tail: Boolean): Offset? {
        val l = lay.v ?: return null
        val n = l.layoutInput.text.length
        if (n <= 0 || i < 0) return null
        val k = i.coerceIn(0, n - 1)
        val r = runCatching { l.getBoundingBox(k) }.getOrNull()
        if (r != null && r.right > r.left) {
            return Offset(if (tail) r.right else r.left, r.bottom)
        }
        val line = runCatching { l.getLineForOffset(k) }.getOrNull() ?: return null
        val bot = runCatching { l.getLineBottom(line) }.getOrNull() ?: return null
        val left = runCatching { l.getLineLeft(line) }.getOrNull() ?: 0f
        val right = runCatching { l.getLineRight(line) }.getOrNull() ?: left
        return Offset(if (tail) right else left, bot)
    }

    /* 两个球各压在哪，块内坐标。选区没开到这一块上就是 null。 */
    val io0 = inks
    val dotLocalPos: Offset? =
        if (io0 != null && io0.on && io0.dotId == id) handleLocal(io0.dotLocal, !io0.dotFirst)
        else null
    val capLocalPos: Offset? =
        if (io0 != null && io0.on && io0.capId == id) handleLocal(io0.capLocal, io0.dotFirst)
        else null

    /*
     * 球的坐标和回调都走 rememberUpdatedState。
     * 拖动时坐标每帧在变，若拿它当 pointerInput 的 key，协程会被不停地重启，
     * 手势刚开头就断，表现就是「选过一次之后再拖就没反应」。
     */
    val dotPosNow by rememberUpdatedState(dotLocalPos)
    val capPosNow by rememberUpdatedState(capLocalPos)
    val moveNow by rememberUpdatedState(onHandleMove)
    val dropNow by rememberUpdatedState(onHandleDrop)
    val pushNow by rememberUpdatedState(onHandlePush)
    val winNow by rememberUpdatedState(inWindow)

    BasicText(
        text = body,
        style = style,
        maxLines = if (lines > 0) lines else Int.MAX_VALUE,
        overflow = TextOverflow.Clip,
        onTextLayout = { r ->
            lay.v = r
            layVer++
        },
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { inWindow = it.boundsInWindow() }
            .drawWithContent {
                drawContent()
                for ((r, c) in inkLocal()) drawRect(c, Offset(r.left, r.top), r.size)
                val rad = 5.5.dp.toPx()
                dotLocalPos?.let { drawCircle(handleColor, rad, it) }
                capLocalPos?.let { drawCircle(handleColor, rad, it) }
            }
            /* 按住球就拖。球和手指都在块内坐标里，只有一套。 */
            .pointerInput(Unit) {
                val grab = with(density0) { 30.dp.toPx() }
                coroutineScope {
                    /* 手指停着不动也要继续滚：按住就一帧推一次，滚不滚由调用方定。 */
                    launch {
                        while (isActive) {
                            withFrameNanos { }
                            val h = heldWin
                            if (h != null) {
                                pushNow?.invoke(hWhich, h)
                                moveNow?.invoke(hWhich, h)
                            }
                        }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val d0 = dotPosNow
                        val c0 = capPosNow
                        val w = when {
                            d0 != null && (down.position - d0).getDistance() <= grab -> 0
                            c0 != null && (down.position - c0).getDistance() <= grab -> 1
                            else -> -1
                        }
                        if (w < 0) return@awaitEachGesture
                        down.consume()
                        hWhich = w
                        val wp0 = winNow.topLeft + down.position
                        heldWin = wp0
                        moveNow?.invoke(w, wp0)
                        try {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                ch.consume()
                                val wp1 = winNow.topLeft + ch.position
                                heldWin = wp1
                                moveNow?.invoke(w, wp1)
                            }
                        } finally {
                            /* 协程被取消也要收尾，否则「正在拖」一直挂着，后面全被挡住。 */
                            heldWin = null
                            dropNow?.invoke()
                        }
                    }
                }
            }
            /*
             * 长按选字：按住不动到时间就选，按住再拖就扩段。
             * 起点用这一块自己的排版算，不经过窗口坐标查表。
             */
            .pointerInput(laid, from) {
                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        /* 按在手柄上：这一下归手柄，不能顺手把选区重选成一个词。 */
                        val grab = with(density0) { 30.dp.toPx() }
                        val held = (dotPosNow?.let { (down.position - it).getDistance() <= grab } == true) ||
                            (capPosNow?.let { (down.position - it).getDistance() <= grab } == true)
                        if (held) return@awaitEachGesture
                        val slop = viewConfiguration.touchSlop
                        var picked = false
                        var far = 0f
                        /* 按住不动不会有新的移动事件，长按得靠计时。 */
                        val timer = launch {
                            delay(400)
                            if (far <= slop) {
                                picked = true
                                /* 按在哪个词上就选哪个词：跟系统选字同一套词界，只在本段内。 */
                                val l = lay.v
                                val off = l?.getOffsetForPosition(down.position) ?: -1
                                if (l != null && off >= 0) {
                                    val r = l.getWordBoundary(off)
                                    val s0 = r.start.coerceAtLeast(0)
                                    val s1 = (r.end - 1).coerceAtLeast(s0)
                                    onLongPick?.invoke(id, s0, s1)
                                }
                            }
                        }
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            val d = (ch.position - down.position).getDistance()
                            if (d > far) far = d
                            if (!picked) {
                                /* 还没到时间就挪开了：这一下是翻页，不是选字。 */
                                if (far > slop) break
                            } else {
                                ch.consume()
                                val l = lay.v
                                val inside = inWindow.contains(inWindow.topLeft + ch.position)
                                val off = if (inside && l != null) l.getOffsetForPosition(ch.position) else -1
                                if (l != null && off >= 0) {
                                    /* 扩到手指那个词的末尾，不给半个词。 */
                                    val r = l.getWordBoundary(off)
                                    val s1 = (r.end - 1).coerceAtLeast(r.start)
                                    onLongStretchTo?.invoke(id, s1)
                                } else {
                                    onLongStretch?.invoke(inWindow.topLeft + ch.position)
                                }
                            }
                        }
                        timer.cancel()
                        if (picked) onLongEnd?.invoke()
                    }
                }
            }
            /* 抬手算不算点了一下：LazyColumn 滑的时候不收。 */
            .pointerInput(laid, from) {
                awaitPointerEventScope {
                    var downPos: Offset? = null
                    var downAt = 0L
                    var far = 0f
                    var eaten = false
                    /* 按下那一下是不是落在名字签上。 */
                    var onTagDown = false
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Final)
                        val c0 = e.changes.firstOrNull() ?: continue
                        if (c0.pressed && !c0.previousPressed) {
                            downPos = c0.position
                            downAt = c0.uptimeMillis
                            far = 0f
                            eaten = c0.isConsumed
                            val off0 = lay.v?.getOffsetForPosition(c0.position)
                            onTagDown = off0 != null && off0 >= 0 &&
                                laid.tagAt(from + off0) != null
                        } else if (c0.pressed) {
                            val f0 = downPos
                            if (f0 != null) {
                                val d = (c0.position - f0).getDistance()
                                if (d > far) far = d
                                if (c0.isConsumed) eaten = true
                            }
                        } else if (c0.previousPressed) {
                            val f0 = downPos
                            if (f0 != null) {
                                val d = (c0.position - f0).getDistance()
                                if (d > far) far = d
                                if (c0.isConsumed) eaten = true
                                if (!eaten && far < 12f && c0.uptimeMillis - downAt < 420L &&
                                    canTap()
                                ) {
                                    val off1 = lay.v?.getOffsetForPosition(f0)
                                    val tg = if (off1 != null && off1 >= 0) laid.tagAt(from + off1) else null
                                    /* 点在名字签上是「这一句归谁」，不是「从这里开始读」。 */
                                    if (tg != null && onTag != null) onTag(tg)
                                    else if (!onTagDown) onTap()
                                }
                                onTagDown = false
                            }
                            downPos = null
                        }
                    }
                }
            },
    )
}

// ───────────────────────── 选中工具条 ─────────────────────────

/**
 * 挡住系统自带的选中菜单。选区那一段由 [ReadScreen] 自己画，这里什么都不做。
 *
 * 交给 BasicText 之后，长按就不会弹出系统那一套浮层。调用方是 [LocalTextToolbar]。
 */
class BookBar2 : TextToolbar {
    override val status: TextToolbarStatus get() = TextToolbarStatus.Hidden

    override fun hide() = Unit

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) = Unit
}

/**
 * 选区工具条：复制、从这里读。
 *
 * 贴的是书里靠前那一头那个字，位置每一帧按那个字此刻在屏幕上的位置算，
 * 正文滚它跟着滚；那一块滚出屏幕就被列表回收，取不到框，整条不画。
 *
 * @param pieces 块表。取不到就是那一块不在屏幕上
 * @param onRect 自己占的那块交上去，点空白时让路
 */
@Composable
private fun SelBar(
    sel: Sel,
    pieces: Map<Long, SelPiece>,
    /** 列表。滚动档的框要按它此刻的可见项现算。 */
    list: androidx.compose.foundation.lazy.LazyListState,
    /** 列表顶边在窗口里的位置。 */
    listTop: Float,
    rootAt: Offset,
    rootW: Float,
    screenH: Float,
    gap: Dp = 10.dp,
    onRect: (Rect) -> Unit,
    onCopy: () -> Unit,
    onRead: () -> Unit,
) {
    val s = LocalSkin.current
    /* 量过一次就留着：选区每开一次都从零量，量出来之前那一帧是透明的，看着闪。 */
    var barW by remember { mutableIntStateOf(0) }
    var barH by remember { mutableIntStateOf(0) }
    val gapPx = with(LocalDensity.current) { gap.toPx() }

    /*
     * 这一处读的都是快照状态，订阅落在这一层，正文与别处不跟着重组：
     * 块表的增删、列表滚到哪儿、块自己量出来的框。
     */

    val firstId = if (sel.dotFirst) sel.dotId else sel.capId
    val firstLocal = if (sel.dotFirst) sel.dotLocal else sel.capLocal
    val pc = if (sel.on && firstLocal >= 0) pieces[firstId] else null
    /* 翻页档不滚，框是块自己量的那份；滚动档按列表此刻的可见项现算。 */
    val box = if (pc == null) null else if (firstId >= 0) pc.box else run {
        val bi = (-firstId - 1).toInt()
        val vi = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == bi }
        if (vi == null) null else {
            val top = listTop + vi.offset
            Rect(pc.box.left, top, pc.box.right, top + vi.size.toFloat())
        }
    }
    /*
     * 框还没量出来时宽高是零，那时算出来的位置是左上角，拿它摆一次就是「闪一下」。
     * 这一帧不画，等块报了真框再说。
     */
    val ready = pc != null && box != null && box.width > 0f && box.height > 0f
    val at = if (ready && pc != null && box != null) {
        pc.handleAt(firstLocal, tail = false, at = box)
    } else null

    /* 那个字不在正文可见范围里就不画：翻到别的页、滚出屏幕，工具条跟着没。 */
    val onPaper = at != null && rootW > 0f &&
        at.x > rootAt.x && at.x < rootAt.x + rootW &&
        at.y > rootAt.y && at.y < rootAt.y + screenH
    if (!onPaper || at == null) {
        LaunchedEffect(onPaper) { if (!onPaper) onRect(Rect.Zero) }
        return
    }

    val bx = at.x - rootAt.x
    val ay = at.y - rootAt.y
    val x = (bx - barW / 2f).coerceIn(8f, (rootW - barW - 8f).coerceAtLeast(8f))
    val up = ay - barH - gapPx
    /* 顶上放不下就压在那一行上。 */
    val y = (if (up >= 8f) up else ay - barH)
        .coerceIn(8f, (screenH - barH - 8f).coerceAtLeast(8f))

    Row(
        Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .alpha(if (barW > 0) 1f else 0f)
            .onGloballyPositioned {
                barW = it.size.width
                barH = it.size.height
                onRect(it.boundsInWindow())
            }
            .clip(RoundedCornerShape(12.dp))
            .background(s.surface)
            .border(1.dp, s.hairSoft, RoundedCornerShape(12.dp))
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarText("复制", onCopy)
        Box(Modifier.width(1.dp).height(14.dp).background(s.hairSoft))
        BarText("从这里读", onRead)
    }
}

@Composable
private fun BarText(text: String, onClick: () -> Unit) {
    val s = LocalSkin.current
    Text(
        text, fontSize = 12.sp, color = s.inkDim,
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .tap { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

// ───────────────────────── 篇目 ─────────────────────────

/** 篇目。半张纸，不是整屏。 */
@Composable
private fun TocSheet(
    titles: List<String>,
    current: Int,
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (current - 3).coerceAtLeast(0))
    Paper(
        title = "篇目",
        sub = "共 ${titles.size} 章",
        onClose = onClose,
        maxFraction = 0.64f,
        scroll = false,
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.06f)))
        LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp),
            ) {
                items(count = titles.size) { i ->
                    val on = i == current
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (on) s.flameGhost else Color.Transparent)
                            .tap { onPick(i) }
                            .padding(vertical = 11.dp, horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            titles.getOrNull(i).orEmpty().ifBlank { "第 ${i + 1} 章" },
                            fontSize = 13.sp,
                            color = if (on) s.flame else s.ink,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        if (on) T("在读", size = 10, color = s.flame)
                    }
                }
        }
    }
}

// ───────────────────────── 书内设置 ─────────────────────────

private val TONE_PRESETS = listOf(
    "平静", "温和", "激昂", "低沉", "讲述",
    "慵懒", "严肃", "轻快", "磁性", "清冷", "急促", "耳语",
)

/** 预缓存实况一行：第几回、第几段、共几段。 */
@Composable
private fun PrepLine(prep: com.pagefold.reader.play.Prep.Now?, nameOf: (Int) -> String) {
    val s = LocalSkin.current
    val row = prep
    if (row == null) return
    if (!row.running && row.note.isBlank()) return
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(s.panelSink)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Column {
            if (!row.running) {
                T(row.note, size = 11, color = s.inkDim)
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("正在备", size = 11, color = s.flame)
                Spacer(Modifier.width(7.dp))
                T(nameOf(row.ch), size = 13, color = s.ink, weight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                T(
                    if (row.all > 0) "${row.at} / ${row.all} 段" else "正在切句",
                    size = 11, color = s.inkDim,
                )
            }
            Spacer(Modifier.height(5.dp))
            T(
                "要备到「" + nameOf(row.to) + "」" +
                    if (row.all > 0) "，这一章还剩 ${(row.all - row.at).coerceAtLeast(0)} 段" else "",
                size = 10, color = s.inkFaint,
            )
            if (row.all > 0) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(1.dp)).background(s.hair)) {
                    Box(
                        Modifier.fillMaxWidth((row.at.toFloat() / row.all).coerceIn(0f, 1f))
                            .height(2.dp).background(s.flame)
                    )
                }
            }
        }
    }
}

@Composable
private fun BookSetSheet(
    settings: Settings,
    book: BookMeta,
    app: App,
    title: String,
    onCast: () -> Unit,
    narName: String,
    diaName: String,
    onVoice: (Boolean, String) -> Unit,
    onStyle: (Boolean, String) -> Unit,
    onTune: (String) -> Unit,
    prep: com.pagefold.reader.play.Prep.Now?,
    /** 第几章在书里叫什么。备货那几行照它写。 */
    chLabel: (Int) -> String,
    /** 目录里那一行的完整章名。挑章那张纸照它写。 */
    chFull: (Int) -> String,
    /** 全书几章。预缓存那一格的上限。 */
    chCount: Int,
    /** 眼下停在第几章。没设过起止时，它当默认值。 */
    nowCh: Int,
    onPrefetch: (Int, Int) -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    val scroll = rememberScrollState()
    val focus = LocalFocusManager.current
    var pickVoice by remember { mutableStateOf<String?>(null) }
    var pickStyle by remember { mutableStateOf<String?>(null) }
    var pickCh by remember { mutableStateOf(false) }
    var pickChEnd by remember { mutableStateOf(false) }

    /** 这本书的改动先存在这张纸上，再整张交出去。 */
    var tuneJson by remember(book.id) { mutableStateOf(book.tuneJson) }

    val eff = remember(settings, tuneJson) {
        com.pagefold.reader.field.Tune.apply(settings, tuneJson)
    }

    fun shut() {
        focus.clearFocus()
        onClose()
    }

    fun tune(key: String, v: Int) {
        tuneJson = com.pagefold.reader.field.Tune.put(tuneJson, key, v)
        onTune(tuneJson)
    }

    /* 子纸（挑音色、挑调门、挑章节）摆在这张纸外面，同级。 */
    val mark = remember(tuneJson) { com.pagefold.reader.field.Tune.decode(tuneJson) }
    val last = (chCount - 1).coerceAtLeast(0)
    /* 没手动定过就跟着正在读的这一章走。 */
    val follow = (mark["prepFollow"] ?: 1) != 0
    val start = (if (follow) nowCh else (mark["prepStart"] ?: nowCh)).coerceIn(0, last)
    /* 结束章默认与起始章同一章，要往后多备就在这里拉。 */
    val end = (mark["prepEnd"] ?: start).coerceIn(start, last)

    Box(Modifier.fillMaxSize()) {
    Paper(
        title = "这一本怎么读",
        sub = title,
        onClose = { shut() },
        /* 这张纸比别的矮一截：0.65 屏。 */
        maxFraction = 0.65f,
        heightFraction = 0.65f,
        scroll = false,
    ) {
        Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                if (e.changes.any { it.changedToDownIgnoreConsumed() }) focus.clearFocus()
                            }
                        }
                    }
            ) {
                // ── 版式 ────────────────────────────────
                // 这五格写的是这一本：只进 book.tuneJson，不写 field。新书收进来时从定音抄一份。
                Group("版式")
                TuneRow("fontSize", eff, ::tune)
                TuneRow("lineGap", eff, ::tune)
                TuneRow("padH", eff, ::tune)
                TuneRow("paraGap2", eff, ::tune)
                Row2("翻法", "左右翻页或上下滚动") {
                    TwoPick(
                        listOf("左右翻", "上下滚"),
                        if (eff.turn == TurnMode.FLIP) 0 else 1,
                    ) { i -> tune("turn", i) }
                }

                // ── 声音 ────────────────────────────────
                Group("声音")
                // 显示真正会用的那一副。存的名字可能已经不在音色库里，挑不出来就写「未设置」。
                Row2("旁白", "朗读旁白的音色") {
                    PickChip(narName.ifBlank { "未设置" }, narName.isNotBlank(), { pickVoice = "n" })
                }
                Row2("旁白调门", "留空时沿用全局设置") {
                    PickChip(eff.narratorStyle.ifBlank { "跟随全局" }, eff.narratorStyle.isNotBlank(), { pickStyle = "n" })
                }
                Row2("对白", "朗读对白的音色") {
                    PickChip(diaName.ifBlank { "未设置" }, diaName.isNotBlank(), { pickVoice = "d" })
                }
                Row2("对白调门", "留空时沿用全局设置") {
                    PickChip(eff.dialogStyle.ifBlank { "跟随全局" }, eff.dialogStyle.isNotBlank(), { pickStyle = "d" })
                }
                Row2("派角", "识别说话人后切换对应音色") {
                    PickChip("去设", false, { onCast() })
                }

                // ── 驿传 ──────────────────────────────
                // 分组名与顺序同定音那一块一样。
                Group("驿传")
                Row2("按句断语气", null) {
                    Pill(settings.cue) { app.field.edit { c -> c.copy(cue = it) } }
                }
                TuneRow("playSentences", eff, ::tune)
                TuneRow("gapMs", eff, ::tune)

                Group("预缓存")
                Row2("起始章", if (follow) "跟着正在读的这一章" else "已定在这一章") {
                    ChInput(
                        start,
                        { v ->
                            val s0 = v.coerceIn(0, last)
                            tune("prepFollow", 0)
                            tune("prepStart", s0)
                            /* 起始章走到结束章后面去了：结束章抬到同一章，区间不能倒着。 */
                            if (end < s0) tune("prepEnd", s0)
                        },
                        0, last, chLabel,
                    ) { pickCh = true }
                }
                Row2("结束章", "备到这一章为止") {
                    ChInput(
                        end,
                        { v -> tune("prepEnd", v.coerceIn(start, last)) },
                        start, last, chLabel,
                    ) { pickChEnd = true }
                }
                if (!follow) {
                    Btn(
                        "起始章跟着正在读的这一章",
                        { tune("prepFollow", 1) },
                        BtnKind.GHOST,
                        Modifier.fillMaxWidth()
                    )
                }
                Btn(
                    "结束章用全书最后一章",
                    { tune("prepEnd", last) },
                    BtnKind.GHOST,
                    Modifier.fillMaxWidth()
                )

                // 备到哪儿了，得写出来：在备、备到第几回、备没备完。
                Spacer(Modifier.height(10.dp))
                PrepLine(
                    prep,
                    /* 备货那几行照书里称呼写。 */
                    nameOf = chLabel,
                )

                Spacer(Modifier.height(8.dp))
                Btn(
                    if (prep?.running == true) "这就停手"
                    else if (start == end) "只备「${chLabel(start)}」"
                    else "把「${chLabel(start)}」到「${chLabel(end)}」备下",
                    { onPrefetch(start, end) },
                    if (prep?.running == true) BtnKind.DANGER else BtnKind.GHOST,
                    Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                T(
                    "只支持从一章的开头播起。如果从中间听，则需要重新合成。",
                    size = 10, color = s.inkFaint,
                )

                Group("取音频的方式")
                TuneRow("reqIntervalMs", eff, ::tune)
                TuneRow("retry", eff, ::tune)
                TuneRow("retryDelayMs", eff, ::tune)
                TuneRow("concurrency", eff, ::tune)

                // 一个按钮，全部回默认：这一本单独改过的那十格，加上版式、调门，一次清干净。
                Spacer(Modifier.height(18.dp))
                Btn(
                    "这一本全照默认",
                    {
                        // 「全照默认」抄一份此刻定音里那套，不是清空，清空就落回全局。
                        val snap = com.pagefold.reader.field.Tune.snapshot(settings)
                        tuneJson = snap
                        onTune(snap)
                        app.field.edit { it.copy(narratorStyle = "", dialogStyle = "") }
                    },
                    BtnKind.GHOST,
                    Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                T("版式、调门、读法，一起按定音里那套来", size = 10, color = s.inkFaint)
                Spacer(Modifier.height(28.dp))
        }
    }

        val vKey = pickVoice
        if (vKey != null) {
            val pool = remember(settings.engines, app.box.custom().size, com.pagefold.reader.voice.SysCache.rev) {
                Catalog.groups(settings.engines, app.box.custom())
            }
            VoiceSheet(
                title = if (vKey == "n") "旁白用谁" else "对白用谁",
                groups = pool,
                current = if (vKey == "n") narName else diaName,
                onPick = { v ->
                    // 写进这一本的 tuneJson，不写全局。
                    onVoice(vKey == "n", v.name)
                    pickVoice = null
                },
                onClose = { pickVoice = null },
            )
        }

        val sKey = pickStyle
        if (sKey != null) {
            StyleSheet(
                title = if (sKey == "n") "旁白什么调门" else "对白什么调门",
                current = if (sKey == "n") eff.narratorStyle else eff.dialogStyle,
                fallback = settings.style,
                presets = eff.style,
                onPick = { v ->
                    onStyle(sKey == "n", v)
                    pickStyle = null
                },
                onClose = { pickStyle = null },
            )
        }

        if (pickCh) {
            ChSheet(
                title = "起始章",
                count = chCount,
                current = start,
                from = 0,
                full = chFull,
                onPick = { v ->
                    val s0 = v.coerceIn(0, last)
                    tune("prepFollow", 0)
                    tune("prepStart", s0)
                    if (end < s0) tune("prepEnd", s0)
                },
                onClose = { pickCh = false },
            )
        }

        if (pickChEnd) {
            ChSheet(
                title = "结束章",
                count = chCount,
                current = end,
                from = start,
                full = chFull,
                onPick = { v -> tune("prepEnd", v.coerceIn(start, last)) },
                onClose = { pickChEnd = false },
            )
        }
    }
}

/** 一格「读法」。右边两个数：一个是你现在设的，一个是定音里那份。 */
@Composable
private fun TuneRow(
    key: String,
    eff: Settings,
    onTune: (String, Int) -> Unit,
) {
    val r = com.pagefold.reader.field.Tune.range(key)
    val v = com.pagefold.reader.field.Tune.valueOf(eff, key)
    val meta = com.pagefold.reader.field.Tune.KEYS.firstOrNull { it.first == key }
    Row2(meta?.second ?: key, meta?.third) {
        Num(v, { onTune(key, it) }, r[0], r[1], r[2], com.pagefold.reader.field.Tune.unitOf(key))
    }
}

/** 两个并排，选中的那个填色。左边第一个就是左边那个。 */
@Composable
private fun TwoPick(options: List<String>, index: Int, onPick: (Int) -> Unit) {
    val s = LocalSkin.current
    Row(Modifier.clip(RoundedCornerShape(9.dp)).background(s.panelSink).padding(2.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == index
            Text(
                label, fontSize = 12.sp,
                color = if (on) s.ground else s.inkDim,
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (on) s.flame else Color.Transparent)
                    .tap { onPick(i) }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun Group(text: String) {
    val s = LocalSkin.current
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        T(text, size = 11, color = s.inkFaint)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(1.dp).background(s.hairSoft))
    }
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun Row2(label: String, note: String?, right: @Composable () -> Unit) {
    val s = LocalSkin.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            T(label, size = 13)
            if (note != null) T(note, size = 10, color = s.inkFaint)
        }
        right()
    }
}

/**
 * 章名步进器：中间那格写这一章在书里叫什么，点一下打开章节列表。
 */
@Composable
private fun ChInput(
    value: Int,
    onChange: (Int) -> Unit,
    min: Int,
    max: Int,
    name: (Int) -> String,
    open: () -> Unit,
) {
    val s = LocalSkin.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Key("−") { if (value - 1 >= min) onChange(value - 1) }
        Box(
            Modifier.width(116.dp).height(32.dp).clip(RoundedCornerShape(8.dp))
                .background(s.panelSink)
                .tap { open() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                name(value),
                fontSize = 12.sp,
                color = s.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
        Key("+") { if (value + 1 <= max) onChange(value + 1) }
    }
}

/** 从 [from] 起到最后一章，点一行定下来。 */
@Composable
private fun ChSheet(
    title: String,
    count: Int,
    current: Int,
    from: Int,
    /** 这一章的完整章名，跟目录里那一行一样。 */
    full: (Int) -> String,
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    val start = from.coerceIn(0, (count - 1).coerceAtLeast(0))
    val rows = (start until count).toList()
    val list = rememberLazyListState()
    /* 打开时停在当前这一章上。 */
    LaunchedEffect(Unit) {
        val i = rows.indexOf(current)
        if (i > 0) list.scrollToItem(i)
    }
    Paper(
        title = title, onClose = onClose,
        maxFraction = 0.78f, heightFraction = 0.78f, scroll = false,
    ) {
        if (rows.isEmpty()) {
            T("这本书没有分章。", size = 13, color = s.ink)
            return@Paper
        }
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
            items(count = rows.size) { i ->
                val c = rows[i]
                val on = c == current
                Row(
                    Modifier.fillMaxWidth()
                        .tap { onPick(c); onClose() }
                        .padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    T(
                        full(c), size = 13, color = if (on) s.flame else s.ink,
                        maxLines = 2, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    if (on) Icon(Icons.Default.Check, null, tint = s.flame, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun Num(value: Int, onChange: (Int) -> Unit, min: Int, max: Int, step: Int, unit: String) {
    val s = LocalSkin.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Key("−") { if (value - step >= min) onChange(value - step) }
        Box(
            Modifier.width(76.dp).height(32.dp).clip(RoundedCornerShape(8.dp)).background(s.panelSink),
            contentAlignment = Alignment.Center
        ) { T("$value$unit", size = 12, color = s.ink) }
        Key("+") { if (value + step <= max) onChange(value + step) }
    }
}

@Composable
private fun Key(text: String, onClick: () -> Unit) {
    val s = LocalSkin.current
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(s.panel)
            .tap { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(text, fontSize = 15.sp, color = s.inkDim) }
}

/** 挑音色。列表按声源分组；一路没开就是空的。 */
@Composable
private fun VoiceSheet(
    title: String,
    groups: List<Pair<String, List<com.pagefold.reader.voice.Voice>>>,
    current: String,
    onPick: (com.pagefold.reader.voice.Voice) -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    Paper(
        title = title, onClose = onClose,
        maxFraction = 0.78f, heightFraction = 0.78f, scroll = false,
    ) {
        if (groups.isEmpty() || groups.all { it.second.isEmpty() }) {
            T("一副音色都没有。", size = 13, color = s.ink)
            Spacer(Modifier.height(4.dp))
            T("去定音里开一路声源，添一副，回来就有得挑了。", size = 11, color = s.inkFaint)
            return@Paper
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            groups.forEach { (engineName, list) ->
                if (list.isEmpty()) return@forEach
                item(key = "h_$engineName") {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        T(engineName, size = 10, color = s.inkFaint)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f).height(1.dp).background(s.hairSoft))
                        Spacer(Modifier.width(8.dp))
                        T("${list.size} 副", size = 9, color = s.inkFaint)
                    }
                }
                items(count = list.size, key = { i -> engineName + "/" + list[i].id }) { i ->
                    val v = list[i]
                    val on = v.name == current
                    Row(
                        Modifier.fillMaxWidth()
                            .tap { onPick(v) }
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            T(v.name, size = 13, color = if (on) s.flame else s.ink)
                            if (v.desc.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                T(v.desc, size = 10, color = s.inkFaint, maxLines = 1)
                            }
                        }
                        if (on) Icon(Icons.Default.Check, null, tint = s.flame, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleSheet(
    title: String,
    current: String,
    fallback: String,
    presets: String = "",
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    val focus = LocalFocusManager.current
    var text by remember { mutableStateOf(current) }
    Paper(
        title = title,
        sub = "留空就跟「$fallback」一样",
        onClose = { focus.clearFocus(); onClose() },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TONE_PRESETS.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { st ->
                        PickChip(st, current == st, { onPick(st) })
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(40) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp, color = s.ink),
                cursorBrush = SolidColor(s.flame),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.weight(1f).height(44.dp)
                    .clip(RoundedCornerShape(10.dp)).background(s.panelSink)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                decorationBox = { inner ->
                    if (text.isEmpty()) T("自己写一个，比如：评书腔", size = 12, color = s.inkFaint)
                    inner()
                },
            )
            Spacer(Modifier.width(10.dp))
            Btn("就用这个", { onPick(text.trim()) }, BtnKind.PRIMARY)
        }
        if (current.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Btn("清空（跟随全局）", { onPick("") }, BtnKind.GHOST, Modifier.fillMaxWidth())
        }
    }
}

// ───────────────────────── 听书台 ─────────────────────────

@Composable
private fun Desk(
    title: String,
    ch: Int,
    /** 这一章在书里叫第几章。0 = 没号（序、楔子、卷首）。 */
    no: Int,
    totalCh: Int,
    /** 这一章在书里叫什么（序、第七十章 一封信）。空 = 只知道第几章。 */
    chName: String,
    page: Int,
    pageCount: Int,
    leftCh: Int,
    progress: Float,
    playing: Boolean,
    rate: Int,
    /** 连听几章后停。0 = 一直听。 */
    stopChapters: Int,
    sleepLeft: Int,
    onBack: () -> Unit,
    onToc: () -> Unit,
    onSet: () -> Unit,
    onSeek: (Float) -> Unit,
    onPrevCh: () -> Unit,
    onNextCh: () -> Unit,
    onPrevLine: () -> Unit,
    onNextLine: () -> Unit,
    onPlay: () -> Unit,
    onRate: () -> Unit,
    onTimer: () -> Unit,
    onStopPick: () -> Unit,
    onQuit: () -> Unit,
    hasSession: Boolean,
) {
    val s = LocalSkin.current
    val total = pageCount.coerceAtLeast(1)
    // 手指按在进度条上的时候，页码跟着手指走，松手之前就知道会跳到哪儿。
    var seekAt by remember { mutableStateOf<Float?>(null) }
    val shownPage = seekAt?.let { ((it * (total - 1)).roundToInt() + 1).coerceIn(1, total) }
        ?: (page + 1).coerceIn(1, total)
    val left = leftCh

    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .background(s.ground, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                // 导航条收起来以后，底下没有任何东西挡着了，再留一指宽，
                // 免得最下面那颗按钮贴着屏幕边缘。
                .padding(bottom = 8.dp)
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.08f)))
            Spacer(Modifier.height(6.dp))

            // 这本书与出口
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBtn(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack, size = 32.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    T(title.ifBlank { "未命名" }, size = 14, weight = FontWeight.Medium, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    /* 顶上写书里那一章的称呼：序、楔子、第七十章 一封信。 */
                    val head0 = com.pagefold.reader.book.ChapterNo.label(no, ch, chName) +
                        "　共 $totalCh 章" + if (left > 0) "　还剩 $left 章" else ""
                    T(head0, size = 10, color = s.inkFaint, maxLines = 1)
                }
                Tap("篇目", onToc)
                Spacer(Modifier.width(6.dp))
                Tap("怎么读", onSet)
            }

            // 第几页。章之间怎么走在下排那几个键上，这一行只报位置。
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                T(
                    "第 $shownPage 页，共 $total 页",
                    size = 12,
                    color = if (seekAt != null) s.flame else s.ink,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    align = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }

            Box(Modifier.padding(horizontal = 8.dp)) {
                // 这一章只有一页的时候，条子照样画（它说明「到头了」），
                // 但不接手势，拖也拖不动，不如让它安安静静摊在那儿。
                PageSeek(
                    progress = progress,
                    onSeek = onSeek,
                    pages = total,
                    at = seekAt,
                    onAt = { seekAt = it },
                    movable = total > 1,
                )
            }

            // 定时。一整条横带：定了摆倒计时，没定摆「定时关闭」。
            Spacer(Modifier.height(2.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (sleepLeft > 0) s.flameGhost else s.panelSink)
                    .tap { onTimer() }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (sleepLeft > 0) {
                    T("定时关闭", size = 12, color = s.flame)
                    Spacer(Modifier.weight(1f))
                    Text(
                        Sleep.mmss(sleepLeft),
                        fontSize = 21.sp,
                        lineHeight = 24.sp,
                        color = s.flame,
                        fontWeight = FontWeight.Medium,
                    )
                } else {
                    T("定时关闭", size = 13, color = s.inkDim)
                    Spacer(Modifier.weight(1f))
                    T("定", size = 12, color = s.inkFaint)
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                /* 章在外、句在里，播放键坐中间。 */
                Tap("上一章", onPrevCh, small = true)
                Spacer(Modifier.width(4.dp))
                Tap("上一句", onPrevLine)
                Spacer(Modifier.width(8.dp))
                BigPause(playing, onPlay)
                Spacer(Modifier.width(8.dp))
                Tap("下一句", onNextLine)
                Spacer(Modifier.width(4.dp))
                Tap("下一章", onNextCh, small = true)
            }

            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Tap(rateText(rate), onRate, on = rate != 100)
                Spacer(Modifier.width(8.dp))
                Tap(if (stopChapters > 0) "听 $stopChapters 章" else "一直听", onStopPick, on = stopChapters > 0)
                // 没在念的时候不摆「不听了」，一颗永远按不动的按钮只是噪音。
                if (hasSession) {
                    Spacer(Modifier.width(8.dp))
                    Tap("不听了", onQuit)
                }
            }
        }

    }
}

/** 一个能被按的「字」。不画边框。 */
@Composable
private fun Tap(
    label: String,
    onClick: () -> Unit,
    on: Boolean = false,
    enabled: Boolean = true,
    wide: Boolean = false,
    small: Boolean = false,
) {
    val s = LocalSkin.current
    val fg = when {
        !enabled -> s.inkFaint.copy(alpha = 0.45f)
        on -> s.flame
        else -> s.inkDim
    }
    val bg = when {
        !enabled -> Color.Transparent
        on -> s.flameGhost
        else -> s.ink.copy(alpha = if (s.dark) 0.055f else 0.04f)
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .then(
                if (enabled) Modifier.tap { onClick() } else Modifier
            )
            .padding(
                horizontal = if (wide) 20.dp else if (small) 8.dp else 12.dp,
                vertical = if (small) 8.dp else 9.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = if (small) 11.sp else 12.sp, color = fg, maxLines = 1)
    }
}

private fun rateText(r: Int): String = com.pagefold.reader.field.Caps.speedText(r)

@Composable
private fun SheetPop(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    /* 遮罩压一层纸色，不压黑。黑色遮罩在任何一套主题里都是「另一个系统弹窗」，跟纸一点都不搭。 */
    Paper(title = title, onClose = onClose) { content() }
}

/** 念多快。上面七档点一下就走，下面滑块在 0.5–3.0 之间每格 0.1。 */
@Composable
private fun RatePanel(rate: Int, onPick: (Int) -> Unit) {
    val s = LocalSkin.current
    val speeds = com.pagefold.reader.field.Caps.SPEEDS
    /* 拖动中只改这一处数字，抬手才交出去：每帧 setRate 会连带着落盘、刷通知。 */
    var live by remember { mutableFloatStateOf(rate / 100f) }
    val now = (live * 100).roundToInt()

    /* 点七档：滑块跟着滑过去，面板留着，还能接着细调。 */
    FlowChips(speeds.map { it to com.pagefold.reader.field.Caps.speedText(it) }, now) { v ->
        live = v / 100f
        onPick(v)
    }

    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        T("拖动细调，每格 0.05", size = 11, color = s.inkFaint, modifier = Modifier.weight(1f))
        T(
            com.pagefold.reader.field.Caps.speedText(now),
            size = 20,
            color = s.flame,
            weight = FontWeight.Medium,
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        T("0.5", size = 10, color = s.inkFaint)
        Slider(
            value = live.coerceIn(0.5f, 3f),
            /*
             * 格距 0.05：0.75 与 1.25 在 0.1 的网格上差半格，够不到。
             * 细到 0.05 之后两边都在格上，0.1 的整格照落。
             */
            onValueChange = { live = ((it * 20).roundToInt() / 20f).coerceIn(0.5f, 3f) },
            /* 抬手才落到播放器。面板不关，想再调接着拖。 */
            onValueChangeFinished = { onPick((live * 100).roundToInt()) },
            valueRange = 0.5f..3f,
            steps = 49,
            colors = SliderDefaults.colors(
                thumbColor = s.flame,
                activeTrackColor = s.flame,
                inactiveTrackColor = s.panelSink,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.weight(1f).height(34.dp),
        )
        T("3.0", size = 10, color = s.inkFaint)
    }
}

/** 念到几时停。三列滚轮拨时分秒，下面一排常用档点一下就走。 */
@Composable
private fun TimerPop(
    leftSec: Int,
    onStart: (Int) -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    /* 一律按秒记。拨到 47 秒就停 47 秒，没有五分钟地板。 */
    val start0 = remember { if (leftSec > 0) leftSec.coerceIn(1, 86_400) else 30 * 60 }
    /* 三列各自记自己那一格。整组从总秒数反推的话，拨秒会顺手把分钟推回旧值。 */
    var hh by remember { mutableIntStateOf(start0 / 3600) }
    var mm by remember { mutableIntStateOf((start0 % 3600) / 60) }
    var ss by remember { mutableIntStateOf(start0 % 60) }
    val sum = hh * 3600 + mm * 60 + ss
    val presets = listOf(5, 10, 15, 30, 45, 60, 90, 120)

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(s.scrim))
        Column(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                /* 跟 [Paper] 一样：纸和遮罩不能一个颜色。 */
                .background(s.surface, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .border(1.dp, s.hair, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                // 面板自己吃掉点击，不然点在字缝里会穿到遮罩上，把面板关掉。
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("念到几时停", size = 16, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
                // 一张能滑出来的纸，得有一处明说的出口。
                IconBtn(Icons.Default.Close, "关上", onClose, size = 30.dp)
            }
            // 正在走的时候，这里就是一块表。不给它位置，人只能去猜还剩多少。
            if (leftSec > 0) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    T(Sleep.mmss(leftSec), size = 42, color = s.flame, weight = FontWeight.Medium)
                    Spacer(Modifier.width(9.dp))
                    T("到点自己打住", size = 11, color = s.inkFaint,
                        modifier = Modifier.padding(bottom = 9.dp))
                }
            }

            Spacer(Modifier.height(8.dp))
            /* 三列各拨各的，互不推挤：拨秒不会顺手把分钟挪走。 */
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Wheel(hh, 0..23, { hh = it }, "时", Modifier.weight(1f), height = 130.dp)
                Wheel(mm, 0..59, { mm = it }, "分", Modifier.weight(1f), height = 130.dp)
                Wheel(ss, 0..59, { ss = it }, "秒", Modifier.weight(1f), height = 130.dp)
            }

            Spacer(Modifier.height(8.dp))
            /* 常用档。点一下三列自己滚过去。 */
            FlowChips(presets.map { it * 60 to "$it 分" }, sum) { v ->
                hh = v / 3600
                mm = (v % 3600) / 60
                ss = v % 60
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (leftSec > 0) Btn("不设了", onClear, BtnKind.GHOST, Modifier.weight(1f))
                else Btn("算了", onClose, BtnKind.GHOST, Modifier.weight(1f))
                Btn("就这么定", {
                    // 定时这条链上任何一步出错（都是老接口），都不该把整个阅读页带走。
                    if (sum > 0) runCatching { onStart(sum) }
                }, BtnKind.PRIMARY, Modifier.weight(1f), enabled = sum > 0)
            }
        }
    }
}

@Composable
private fun BigPause(playing: Boolean, onClick: () -> Unit) {
    val s = LocalSkin.current
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(s.flame)
            .tap { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (playing) Glyph.Pause else Icons.Default.PlayArrow,
            contentDescription = if (playing) "暂停" else "开始",
            tint = Color.White,
            modifier = Modifier.size(26.dp)
        )
    }
}

/** 一条拖到底的进度条。做法跟定音里的滑杆（Ruler）一致：整条都能按，横着推接手。 */
@Composable
private fun PageSeek(
    progress: Float,
    onSeek: (Float) -> Unit,
    pages: Int = 1,
    at: Float? = null,
    onAt: (Float?) -> Unit = {},
    /** 只有一页的时候没有可去的地方，别让手指以为能推。 */
    movable: Boolean = true,
) {
    val s = LocalSkin.current
    val v = (at ?: progress).coerceIn(0f, 1f)
    val gripDp = 26.dp

    Box(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(38.dp)) {
            val travel = (maxWidth - gripDp).coerceAtLeast(1.dp)
            val frac = v

            Canvas(Modifier.fillMaxSize()) {
                val cy = size.height / 2
                val half = gripDp.toPx() / 2
                val l = half
                val r = size.width - half
                drawLine(s.hair, Offset(l, cy), Offset(r, cy), 3.dp.toPx(), cap = StrokeCap.Round)
                if (frac > 0f) {
                    drawLine(
                        s.flame, Offset(l, cy), Offset(l + (r - l) * frac, cy),
                        3.dp.toPx(), cap = StrokeCap.Round,
                    )
                }
            }

            Box(
                Modifier.fillMaxSize().pointerInput(travel, movable) {
                    if (!movable) return@pointerInput
                    val gripPx = gripDp.toPx()
                    val slop = viewConfiguration.touchSlop

                    fun valueAt(x: Float): Float {
                        val half = gripPx / 2
                        val travelPx = (size.width - gripPx).coerceAtLeast(1f)
                        return ((x - half) / travelPx).coerceIn(0f, 1f)
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var mode = 0   // 0 还没定，1 横着拖，2 让路
                        var endX = down.position.x
                        var f = frac

                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            endX = ch.position.x
                            val dx = ch.position.x - down.position.x
                            val dy = ch.position.y - down.position.y

                            if (mode == 0) {
                                if (abs(dx) > slop && abs(dx) > abs(dy)) {
                                    mode = 1
                                    f = valueAt(ch.position.x)
                                    onAt(f)
                                    ch.consume()
                                } else if (abs(dy) > slop) {
                                    mode = 2
                                    break
                                }
                            } else {
                                f = valueAt(ch.position.x)
                                onAt(f)
                                ch.consume()
                            }
                            if (!ch.pressed) break
                        }

                        if (mode == 2) {
                            onAt(null)
                        } else {
                            if (mode == 0) {
                                // 点数：按哪儿跳哪儿
                                f = valueAt(endX)
                                onAt(f)
                            }
                            onSeek(f)
                            onAt(null)
                        }
                    }
                }
            )

            // 手柄只画，不接手势。
            Box(
                Modifier
                    .offset(x = travel * frac - (gripDp - 24.dp) / 2)
                    .size(gripDp)
                    .align(Alignment.CenterStart),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(gripDp)) {
                    val rad = size.minDimension / 2
                    val c = Offset(size.width / 2, size.height / 2)
                    drawCircle(s.flame.copy(alpha = if (at != null) 0.26f else 0.14f), rad, c)
                    drawCircle(s.surface, rad - 2.dp.toPx(), c)
                    drawLine(
                        s.flame,
                        Offset(c.x, size.height * 0.27f),
                        Offset(c.x, size.height * 0.73f),
                        (if (at != null) 4.5f else 3.5f).dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

@Composable
private fun FlowChips(items: List<Pair<Int, String>>, picked: Int, onPick: (Int) -> Unit) {
    Column {
        items.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (v, label) ->
                    PickChip(label, picked == v, { onPick(v) }, Modifier.weight(1f))
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** 「听几章」的档位。数含此刻这一章，1 就是念完本章停。 */
private val STOP_CHOICES = listOf(0, 1, 2, 3, 5, 10)

private fun stopLabel(n: Int) = if (n <= 0) "一直听" else "$n 章"

/** 切一章的签：哪几个位置是对白、各归谁。键是全书偏移。 */
private fun cutMarks(
    t: String,
    c: Chapter,
    cb: com.pagefold.reader.book.CastBook,
    prof: CastProfile,
    ch: Int,
    /** 这本书的账：章内偏移 → 归谁。空 = 还没建过账，按现算那一份。 */
    who: Map<Int, String>,
): java.util.TreeMap<Int, String> {
    val out = java.util.TreeMap<Int, String>()
    val s0 = c.start.coerceIn(0, t.length)
    val s1 = minOf(c.end.coerceIn(0, t.length), s0 + MARK_CAP)
    if (s1 <= s0) return out
    val cut = t.substring(s0, s1)
    Cast.plan(cut, prof, 0)
        .filter { it.isDialog }
        .forEach { ln ->
            if (ln.srcStart !in cut.indices) return@forEach
            val got = cb.pinAt(ch, ln.srcStart)?.who
                ?: who[ln.srcStart]
                ?: ln.speaker
            /* 认不出来也挂一个，点它就能指给谁。 */
            out[s0 + ln.srcStart] = if (got.isBlank() || got == com.pagefold.reader.book.Lines.UNSURE) UNKNOWN else got
        }
    return out
}

