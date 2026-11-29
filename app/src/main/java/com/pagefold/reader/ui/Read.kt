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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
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
import com.pagefold.reader.play.BookPlayer
import com.pagefold.reader.play.Feed
import com.pagefold.reader.play.Sleep
import com.pagefold.reader.voice.Catalog
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

// ───────────────────────── 书的骨架：章 → 段 → 块 ─────────────────────────

/** 眼睛停在哪。翻页那一格把当前位置记这儿，退出这一页时再按它落盘一次 ——只靠「停留 500 毫秒」那一格的话，翻到一半就退出去，这次看到的地方就白看了。 */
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
        /* 一块多大：一屏约七百字，取 700 字 / 5 段；必须比一屏矮，选字才能一路拖到底。 */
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
    /** 块首要不要补一行章名。空 = 不补（整章那个已经在段里带上标题了）。 */
    private val title0: String = "",
    /** 「段间距」那一格：两段之间**多**空出来的高度，0 = 贴住。见 [gapSp]。 */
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

    /** 那条空行里每一行的高度 —— 是 [gapSp] 的一半。 */
    private val gapLineSp: Float get() = gapSp / 2f
    /** 每个签是不是「未识别出」。跟 tf/tt/ta 一一对应。 */
    private val tu = ArrayList<Boolean>(512)

    val headLen: Int
    private var k: Int
    private val stop: Int

    /** 全章都排完了。 */
    var built = false
        private set

    /** 这一章从第几个段到第几个段（滚动那一档用一小块）。 */
    init {
        var s0 = segFrom.coerceIn(0, a.pFrom.size)
        val e0 = segTo.coerceIn(s0, a.pFrom.size)
        var t = title0.trim()
        /* 这一块前面要不要写章名。整章排版时 t 是空的，但章首那一行本来就常常是章名（正文第一段就是「第一章　河湾的雾」）。 */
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
                if (ct == t || (ct.length in 8..60 && ct.endsWith(t))) s0++
            }
        }
        k = s0
        stop = e0
        headLen = sb.length
    }

    /** 排好的那串字现在有多长。 */
    val len: Int get() = sb.length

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
        if (r <= ss[0]) return sa[0]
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
                /* 样式必须连后面那个换行一起盖住。 */
                val e = (g + 2).coerceAtMost(s1 - s0)
                if (e > g) {
                    /* 这个零宽字符自己必须极小。一行的高度先由这一行里最高的那个字定：给它 19sp 的字号，这一行最少也有一个字高（约 22sp）。 */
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

/** 一上来先切几页。够铺满第一屏还多两页，点开不用等。 */
private const val FIRST = 6

/** 一次接着切几页。翻到倒数第二页就补，手感上看不出来。 */
private const val MORE = 8

/** 排一小块（滚动那一档专用）。 */
private fun buildLaid(
    a: Atlas,
    from: Int,
    to: Int,
    title0: String,
    style: TextStyle,
): Laid {
    val c = if (from < a.pFrom.size) a.pCh[from] else 0
    val one = Laid(a, c, style, null, Color.Unspecified, from, to, title0)
    one.growAll()
    return one
}

/** 一页：排好的那串字里，从哪到哪，一共几行。 */
private class Pg(val start: Int, val end: Int, val lines: Int = 0)

/** 一屏要画的东西：哪一章、排好的那一章、哪一页、第几页共几页。 */
private data class View(
    val ch: Int,
    val laid: Laid,
    val pg: Pg,
    val pageNo: Int,
    val pageAll: Int,
)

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

            // 这一页能完整放下几行。行底超过 h 的都不要 —— 宁可少一行，不留半行。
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

    /** 名字签：按章取。为什么要按章：上下滚那一档，一屏上下跨着好几章。 */
    var marksOf: ((Int) -> java.util.SortedMap<Int, String>?)? = null
        private set

    /** 设一次签子来源。[sig] 是这个闭包的「第几版」（算完一章、开关换了都会变）。 */
    fun tags(sig: Int, f: ((Int) -> java.util.SortedMap<Int, String>?)?) {
        if (tagSig == sig && markSet) return
        tagSig = sig
        markSet = true
        marksOf = f
        dropAll()
    }

    private var tagSig = Int.MIN_VALUE
    private var markSet = false

    /** 签子那份变了（重算完一章、或者开关换了）：排好的全丢，重排。 */
    fun dropAll() {
        lays.clear()
        pgs.clear()
        at.clear()
        done.clear()
        ver++
    }

    var tagColor: Color = Color.Unspecified

    fun laid(ch: Int): Laid {
        lays[ch]?.let { return it }
        val m = marksOf?.invoke(ch)
        /* 整章那块：**只建壳，不排**。翻到哪页长到哪页，见 [Laid.grow]。 */
        val v = Laid(a, ch, style, m, tagColor, paraGap = paraGap)
        if (lays.size > 12) {
            val first = lays.keys.firstOrNull()
            if (first != null && first != ch) lays.remove(first)
        }
        lays[ch] = v
        return v
    }

    /** 现在能画的那几页。第一次读它的时候先切 [FIRST] 页。 */
    fun pages(ch: Int): List<Pg> {
        ver
        val got = pgs[ch]
        if (got != null && got.isNotEmpty()) return got
        grow(ch, FIRST)
        return pgs[ch] ?: ArrayList<Pg>(1).apply { add(Pg(0, 0)) }
    }

    /** 至少要有 [want] 页。翻到头了就叫它。 */
    fun ensure(ch: Int, want: Int) {
        ver
        val got = pgs[ch]
        if (got != null && got.size >= want) return
        grow(ch, want)
    }

    /** 这一章切到章尾了没有。 */
    fun allPages(ch: Int): Boolean = ch in done

    /** 把这一章切到章尾。只在「退到上一章最后一页」这种一次性动作里用。 */
    fun ensureAll(ch: Int) {
        val loom = laid(ch)
        loom.growAll()
        var guard = 0
        while (ch !in done && guard++ < 4000) grow(ch, (pgs[ch]?.size ?: 0) + MORE)
    }

    /** 这一章「排好的那串字」里某个位置落在第几页。 */
    fun pageOf(ch: Int, absInLaid: Int): Int {
        var guard = 0
        while (ch !in done && guard++ < 80) {
            val last = pgs[ch]?.lastOrNull()
            /* 已经盖住这个位置了，不用再往后切。 */
            if (last != null && last.end > absInLaid) break
            grow(ch, (pgs[ch]?.size ?: 0) + MORE)
        }
        val list = pgs[ch] ?: return 0
        var i = 0
        for (k in list.indices) if (list[k].start <= absInLaid) i = k else break
        return i.coerceIn(0, (list.size - 1).coerceAtLeast(0))
    }

    private fun grow(ch: Int, want: Int) {
        if (ch in done) return
        val loom = laid(ch)
        val list = pgs.getOrPut(ch) { ArrayList<Pg>(64) }
        var from = at[ch] ?: 0
        var rounds = 0
        /* 一帧里最多八轮、每轮 [MORE] 页；要得更多下一帧接着来，别把这一帧占满。 */
        while (ch !in done && list.size < want && rounds++ < 8) {
            from = splitInto(measurer, loom, style, w, h, list, from, MORE)
            at[ch] = from
            /* 全章排完、页也切到头了，才算这一章切完。 */
            if (loom.built && from >= loom.len) {
                done += ch
                if (list.isEmpty()) list.add(Pg(0, loom.len))
            }
            /* 没切到章尾就继续下一轮 —— 每轮最多 [MORE] 页，有轮数上限兜着。 */
        }
        if (pgs.size > 12) {
            val first = pgs.keys.firstOrNull { it != ch }
            if (first != null) {
                pgs.remove(first); at.remove(first); done.remove(first); lays.remove(first)
            }
        }
        ver++
    }

    fun warmOne(k: Int) {
        if (k in 0 until a.chStart.size) {
            laid(k)
            /* 只替邻章铺第一屏，不替它切整章 —— 邻章要是五十万字，翻过去就卡死。 */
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
    /* 每章在书里叫第几章。「序」占着目录第一个位置，但它不是第 1 章 —— 页脚、书架、听书台都读这一份。 */
    val chNos = remember(chapters) { com.pagefold.reader.book.ChapterNo.of(chapters) }

    val atlas by produceState<Atlas?>(null, full, chapters) {
        val t = full
        value = if (t == null || chapters.isEmpty()) null
        else withContext(Dispatchers.Default) { Atlas.build(t, chapters) }
    }

    var ch by remember(book.id) { mutableIntStateOf(0) }
    // 上次读到哪儿，存的是这一章里的第几个字。字偏移不能当页号用。
    var restoreAt by remember(book.id) { mutableIntStateOf(book.charOffset) }
    /* 打开时的位置。存一份不动，restoreAt 会被翻页消费掉。 */
    val startOffset = remember(book.id) { book.charOffset }
    /* 眼睛停在哪儿。见 [EyePos]。 */
    val eye = remember(book.id) { EyePos() }
    var wantPage by remember(book.id) { mutableIntStateOf(0) }
    /* 从「没认出」跳过来时，那一句闪一下。负 = 不闪。绝对偏移。 */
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

    // 等目录到位再按存档落位。
    LaunchedEffect(chapters.size) {
        if (chapters.isNotEmpty()) {
            ch = book.chapterIndex.coerceIn(0, chapters.size - 1)
            restoreAt = book.charOffset
            wantPage = 0
        }
    }

    /* 退出这一页时按眼睛停的地方落一次盘。翻到一半就退出去，这一回看到的地方不该白看。 */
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
    var anchor by remember { mutableIntStateOf(-1) }
    /* 这个 anchor 是什么时候落的。久了的那个不算数，免得按播放跳回几屏之前。 */
    var anchorAt by remember { mutableLongStateOf(0L) }
    var selKey by remember { mutableIntStateOf(0) }
    var cacheRef by remember { mutableStateOf<ChapterCache?>(null) }
    // 刚拖过进度条：这几秒不要跟着念的位置滚，不然手一松就被拽回去。
    var quietUntil by remember { mutableLongStateOf(0L) }
    // 最近一次滑动结束的时刻。「滑一下顺手把控制条带出来」就是没有这一格的后果。
    var scrollAt by remember { mutableLongStateOf(0L) }
    // 收选区那一刻的时间戳。同一次抬手里别的点击不处理。
    var shutAt by remember { mutableLongStateOf(0L) }
    /* 最近一次翻页的时刻。翻页的抬手不算「点了空白」，否则听书台会跟着弹出来。 */
    var flipAt by remember { mutableLongStateOf(0L) }

    /* 块号 → 这一块排好的字 + 它的排版结果。 */
    val laidMap = remember { HashMap<Int, Pair<Laid, TextLayoutResult>>() }
    // 我们自己发起的滚动，别当成用户手动划走。
    var autoScroll by remember { mutableStateOf(false) }
    /* 刚按下的那一会儿。SelectionContainer 在选词落定的瞬间会发一次 bring-into-view，让「选中的那几个字」可见。 */
    var pressedAt by remember { mutableLongStateOf(0L) }
    /* 选词落定那一下，LazyColumn 会收到一次 bring-into-view。 */
    var guardAt by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    /* 手指/选择手柄压在屏幕上下边缘时，持续往那个方向滚。 */
    val barPush = remember { mutableFloatStateOf(0f) }
    var listTop by remember { mutableFloatStateOf(0f) }
    var userMoved by remember { mutableStateOf(false) }

    var castVer by remember { mutableIntStateOf(0) }
    // 刚改过嗓子或调门。这一趟要按新嗓子重念，并且从正在念的那一句接上。
    var recue by remember { mutableStateOf(false) }
    var bookNow by remember { mutableStateOf(book) }

    /** 这一本真正会用的嗓子、调门。界面上写的和念出来的必须是同一份。 */
    val castNow = remember(bookNow.castJson, settings.castJson, settings.narratorVoice, settings.defaultVoice, settings.engines, castVer) {
        profileOf(app, bookNow, com.pagefold.reader.field.Tune.apply(settings, bookNow.tuneJson))
    }

    /** 定音那一套为底，这本书自己的改动盖上去。整页所有「读法」都看这一个。 */
    val effNow = remember(settings, bookNow.tuneJson) {
        com.pagefold.reader.field.Tune.apply(settings, bookNow.tuneJson)
    }

    var sleepLeft by remember { mutableIntStateOf(Sleep.leftSec()) }
    /* 这一本的念速从它自己的档案里读回来。 */
    var bookRate by remember(book.id) {
        mutableIntStateOf(bookNow.rate.takeIf { it in 50..300 } ?: 0)
    }
    LaunchedEffect(bookNow.rate) {
        val r = bookNow.rate
        if (r in 50..300 && r != bookRate) bookRate = r
    }

    /** 备货的实况。心里记着「要备到哪一回」，段数从播放器现取。 */
    var prep by remember(book.id) { mutableStateOf<PrepNow?>(null) }

    val bar = remember { BookBar2() }
    val list = rememberLazyListState()

    /* 选区拖到屏幕上下边缘，就持续往那边滚。 */
    LaunchedEffect(list, bar.state) {
        while (isActive) {
            if (bar.state != TextToolbarStatus.Shown) { barPush.floatValue = 0f; delay(60); continue }
            val r = bar.rect
            val h = list.layoutInfo.viewportSize.height.toFloat()
            if (h <= 0f || r == Rect.Zero) { barPush.floatValue = 0f; delay(30); continue }
            val band = h * 0.16f
            val endY = r.bottom - listTop          // 选区末端在可视区里的位置
            val startY = r.top - listTop
            barPush.floatValue = when {
                endY > h - band -> ((endY - (h - band)) / band).coerceIn(0f, 1f) * 20f
                startY < band -> -((band - startY) / band).coerceIn(0f, 1f) * 20f
                else -> 0f
            }
            delay(16)
        }
    }

    // 真正滚的那一步。
    LaunchedEffect(list) {
        while (isActive) {
            val d = barPush.floatValue
            if (d != 0f) {
                val before = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
                runCatching { list.scrollBy(d) }
                if ((list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset) == before) delay(60)
                else delay(16)
            } else delay(40)
        }
    }

    /* 什么才算「点了一下空白」。三条一起看，缺一条不算：手没在滑；刚滑完 260ms 内不算；没在收着选区。 */
    val canTap: () -> Boolean = {
        val now = System.currentTimeMillis()
        now - shutAt > 350 &&
            !list.isScrollInProgress &&
            now - scrollAt > 260 &&
            now - flipAt > 320 &&
            bar.state != TextToolbarStatus.Shown
    }

    val ps by BookPlayer.flow.collectAsState()
    val playing = ps.playing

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


    // 备货是「只合成不播」那一趟。播着别的书的时候，这一趟不算数。
    val prepNow = remember(prep, ps.cachedOnly, ps.chapter, ps.index, ps.total, ps.book, ps.loading) {
        val base = prep
        if (base == null) null
        else if (ps.cachedOnly && ps.book == bookNow.title) {
            base.copy(
                running = ps.loading,
                ch = ps.chapter,
                at = ps.index.coerceAtLeast(0),
                all = ps.total.coerceAtLeast(0),
            )
        } else {
            base.copy(running = false, at = 0, all = 0, note = "上次备完了")
        }
    }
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
    /* 这本书的账。名字签、朗读的说话人都照它来 —— 句库怎么写的，正文就怎么显示。 */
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
* chapters 必须在 key 里：进书那一刻 full 先到、chapters 还空着，那一遍一章都算不了。 */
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
        Feed(
            book = bookNow.title,
            id = book.id,
            count = chapters.size,
            titleOf = { i -> chapters.getOrNull(i)?.title ?: "" },
            linesOf = { i ->
                cache[i] ?: run {
                    val c = chapters.getOrNull(i)
                    val text = if (c == null) "" else
                        t.substring(c.start.coerceIn(0, t.length), c.end.coerceIn(0, t.length))
                    val ls = if (text.isBlank()) emptyList() else
                        withContext(Dispatchers.Default) {
                            /* 单句改派和账都要跟着念的那条路走。 */
                            val pins = cbMark.pins.filter { it.ch == i }.associate { it.at to it.who }
                            val row = whoMap[i]
                            Cast.plan(text, p, chunk).map { ln ->
                                val got = pins[ln.srcStart] ?: row?.get(ln.srcStart) ?: return@map ln
                                ln.copy(speaker = if (got == com.pagefold.reader.book.Lines.UNSURE) "" else got)
                            }
                        }
                    if (cache.size > 6) cache.clear()
                    cache[i] = ls
                    ls
                }
            },
            /* 听到哪儿只写耳朵那一格。眼睛那一格由翻页、滚动两条路写。 */
            onPos = { c, off ->
                earCh = c
                earOff = off
                app.shelf.hear(book.id, c, off)
            },
        )
    }

    // 换了嗓子：还从这一句这儿念，只是换个人。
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
    LaunchedEffect(bookNow.title) {
        BookPlayer.onChapter = { c ->
            // 念的是别人的书，别把我的回目也一起改。
            if (BookPlayer.owns(book.id) && c != ch) { ch = c; wantPage = 0; page = 0 }
        }
    }

    // 睡眠定时：每秒走一格，到点就停。暂停也照走 —— 它只认墙上那个时刻。
    LaunchedEffect(Unit) {
        while (true) {
            sleepLeft = Sleep.leftSec()
            delay(1000)
        }
    }

    BackHandler {
        when {
            bar.state == TextToolbarStatus.Shown -> { bar.hide(); selKey++ }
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
                if (!autoScroll) userMoved = true
            } else if (userMoved) {
                userMoved = false
                quietUntil = System.currentTimeMillis() + 1800
            }
        }
    }

    // 按下后 500ms 内，位置被自动对齐推走了就拉回来。
    // 只认这段短窗：之后再滚，是用户自己在拖手柄，不能拦。
    LaunchedEffect(pressedAt) {
        val g = guardAt ?: return@LaunchedEffect
        if (pressedAt <= 0L) return@LaunchedEffect
        val t0 = System.currentTimeMillis()
        while (System.currentTimeMillis() - t0 < 500L) {
            delay(16)
            if (autoScroll) continue
            val idx = list.firstVisibleItemIndex
            val off = list.firstVisibleItemScrollOffset
            if (idx != g.first || kotlin.math.abs(off - g.second) > 4) {
                runCatching { list.scrollToItem(g.first, g.second) }
                break
            }
        }
    }

    // 换了书或重排了，索引与位置一概作废。
    LaunchedEffect(atlas, bodyStyle) { laidMap.clear() }

    // 换了一章，上一次点下的那个位置就不作数了。
    // 不清的话，隔了几十章再按播放，会拿几十章前那个 anchor 去 chOfAbs —— 一下跳到那儿去。
    LaunchedEffect(ch) { anchor = -1 }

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
            val abs = a.chStart.getOrElse(book.chapterIndex) { 0 } + book.charOffset
            list.scrollToItem(a.blockOf(abs))
        }
        delay(50)
        settled = true
        delay(160)
        armed = true
        /* 一进书就把当前位置写回存档一次：从目录跳章、只看一眼就退出，也要对上。 */
        val c0 = book.chapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
        runCatching { saveAt(a, c0, startOffset.coerceAtLeast(0)) }
    }

    /* 「接着听」那颗圆钮进来的：落在存档那一句，然后直接开口。 */
    var kicked by remember(book.id) { mutableStateOf(false) }

    /**
     * 开讲的落点：第几章、章内第几个字、眼睛是不是还停在耳朵那一页。
     * 落在同一页就接着听；翻到别处就从那一页的头一个字起。
     */
    fun listenPoint(): Triple<Int, Int, Boolean> {
        val a2 = atlas
        val cc = cacheRef
        val head = if (a2 != null && cc != null) {
            val pgs = cc.pages(ch)
            val pg = pgs.getOrNull(page.coerceIn(0, (pgs.size - 1).coerceAtLeast(0)))
            if (pg == null) startOffset.coerceAtLeast(0) else cc.laid(ch).relIn(pg.start)
        } else startOffset.coerceAtLeast(0)
        val live = BookPlayer.flow.value
        val hCh: Int
        val hOff: Int
        if (live.book == bookNow.title && live.srcStart >= 0) {
            hCh = live.chapter
            hOff = live.srcStart
        } else {
            hCh = earCh
            hOff = earOff
        }
        if (hCh != ch || hOff < 0) return Triple(ch, head, false)
        if (a2 == null || cc == null) return Triple(hCh, hOff, true)
        val ld = cc.laid(ch)
        val base = a2.chStart.getOrElse(ch) { 0 }
        val same = cc.pageOf(ch, ld.rendered(base + hOff)) ==
            cc.pageOf(ch, ld.rendered(base + head))
        return if (same) Triple(hCh, hOff, true) else Triple(ch, head, false)
    }

    /** 把画面挪到 abs 那一句上。翻页那一档换页，滚动那一档滚到那一块。 */
    fun followLine(a2: Atlas, cc: ChapterCache, c: Int, abs: Int) {
        if (c !in chapters.indices) return
        if (effNow.turn == TurnMode.FLIP) {
            val ld = cc.laid(c)
            page = cc.pageOf(c, ld.rendered(abs)).coerceAtLeast(0)
            wantPage = -1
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
                wantPage = 0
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

    /** 开口。眼睛还在耳朵那一页就续这一场，否则从这一页的头一个字起一场新的。 */
    fun startListen() {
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
        startListen()
    }

    /* 不听了之后翻页：耳朵跟到这一页开头。没翻页不动。 */
    var landAt by remember(book.id) { mutableStateOf(0 to 0) }
    LaunchedEffect(ps.total, ch, page, atlas, placed) {
        if (!armed || !placed) return@LaunchedEffect
        /* 还有这一场：暂停也好、在念也好，听的位置都不跟着眼睛走。 */
        if (ps.total > 0) { landAt = ch to page; return@LaunchedEffect }
        val a2 = atlas ?: return@LaunchedEffect
        val cc = cacheRef ?: return@LaunchedEffect
        if (landAt == (ch to page)) return@LaunchedEffect
        landAt = ch to page
        val pgs = cc.pages(ch)
        val pg = pgs.getOrNull(page.coerceIn(0, (pgs.size - 1).coerceAtLeast(0))) ?: return@LaunchedEffect
        val head = cc.laid(ch).relIn(pg.start)
        earCh = ch
        earOff = head
        app.shelf.hear(book.id, ch, head)
        BookPlayer.forgetSeat()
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
            wantPage = 0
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

    // 这一段是不是「我这本书在念」。念的是别人的书，就别在自己身上画高亮 ——
    // 不然会出现「高亮在这一段，声音还是上一本」。
    val mine = ps.book.isNotEmpty() && ps.book == bookNow.title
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

    /* 铺不铺这一层纸色。阅读这一页挑了图的时候，图是 Root 那层 BgLayer 画的，在这一层下面。 */
    val hasOwnBg = remember(settings.bgJson, settings.shelfBg) {
        com.pagefold.reader.field.BgSpec.decode(settings.bg("reader")) != null
    }
    Box(
        Modifier.fillMaxSize().then(
            if (hasOwnBg) Modifier else Modifier.background(s.ground)
        )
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
                cache?.let { c ->
                    /* 签子插在正文里，算出一章字就变，断行和页码跟着变，整块重排。 */
                    c.tags(
                        sig = if (markOn) markTick + 1 else 0,
                        f = if (markOn) ({ k: Int -> tagOf(k) }) else null,
                    )
                    if (c.tagColor != s.flame) c.tagColor = s.flame.copy(alpha = 0.85f)
                }
                // 底下的控制条也要按页走，所以把这份排好的页露出去。
                LaunchedEffect(cache) { cacheRef = cache }
                /* 铺纸：先眼前这一屏，再往后一页一页备。 */
                LaunchedEffect(cache, ch, chapters.size) {
                    cache?.warmOne(ch)
                    withFrameNanos { }
                    cache?.warmOne(ch + 1)
                    withFrameNanos { }
                    cache?.warmOne(ch - 1)
                }
                /* 当前章往后多备几页（不占这一帧）。这一条才是「进书就有缓存」。 */
                LaunchedEffect(cache, ch) {
                    withFrameNanos { }
                    cache?.ensure(ch, 12)
                    withFrameNanos { }
                    cache?.ensure(ch, 24)
                }

                if (effNow.turn == TurnMode.FLIP) {
                    if (cache == null || a == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            T("正在铺纸…", size = 12, color = s.inkFaint)
                        }
                    } else {
                        val pagesNow = cache.pages(ch)
                        val laidNow = cache.laid(ch)
                        val last = (pagesNow.size - 1).coerceAtLeast(0)
                        val pi = page.coerceIn(0, last)

                        /* 眼睛停在第几页，就记哪儿。 */
                        LaunchedEffect(ch, pi, pagesNow.size, armed) {
                            if (!armed) return@LaunchedEffect
                            if (restoreAt >= 0) return@LaunchedEffect
                            val pg = cache.pages(ch).getOrNull(pi) ?: return@LaunchedEffect
                            /* 章内偏移：存档、播放器、切句用的是同一个单位。 */
                            val rel0 = cache.laid(ch).relIn(pg.start)
                            val base = a.chStart.getOrElse(ch) { 0 }
                            /* 记一份给「退出这一页」用：那一格读不到 Compose 的当前值。 */
                            eye.on = true
                            eye.ch = ch
                            eye.rel = rel0
                            eye.len = a.text.length.coerceAtLeast(1)
                            eye.progress = ((base + rel0).coerceIn(0, a.text.length)).toFloat() / eye.len
                            eye.no = chNos.getOrElse(ch) { 0 }
                            eye.name = chapters.getOrNull(ch)?.title?.trim().orEmpty()
                            delay(500)
                            withContext(Dispatchers.IO) { saveAt(a, ch, rel0) }
                        }

                        LaunchedEffect(pagesNow.size) { pageCount = pagesNow.size.coerceAtLeast(1) }

                        /* 快翻到底了就把后面几页切出来。 */
                        LaunchedEffect(ch, page, pagesNow.size) {
                            cache.ensure(ch, page + 3)
                        }
                        // 第一次落位：把「第几个字」翻成「第几页」。只做一次。
                        LaunchedEffect(ch, pagesNow.size, modeTick) {
                            val at = restoreAt
                            if (at < 0) return@LaunchedEffect
                            val abs = a.chStart.getOrElse(ch) { 0 } + at
                            /* 落到哪一页由排版位置说了算，且接着往下切。 */
                            val i = cache.pageOf(ch, laidNow.rendered(abs))
                            restoreAt = -1
                            /* 从「没认出」跳进来：那一页翻过去之后，这一句亮一下。 */
                            if (jumpFlash) {
                                jumpFlash = false
                                flashFrom = abs
                                flashTo = abs + 80
                            }
                            page = i
                            // 已经按存档落好位，就别让下面那一格再用 0 把它顶回去。
                            wantPage = -1
                            placed = true
                        }
                        LaunchedEffect(armed, ch, pagesNow.size, wantPage) {
                            if (!armed) return@LaunchedEffect
                            if (restoreAt >= 0) return@LaunchedEffect
                            placed = true
                            // -1 = 没有人在请求翻页。这一格只在「明确要求翻到第几页」时动手。
                            if (wantPage < 0) return@LaunchedEffect
                            val t0 = wantPage.coerceIn(0, last)
                            wantPage = -1
                            if (t0 != page) page = t0
                        }
                        LaunchedEffect(armed, ch) {
                            if (!armed) return@LaunchedEffect
                            snapshotFlow { page }.collectLatest { p0 ->
                                // 还没落稳就记，会把「章尾」当成读到的位置。
                                if (restoreAt >= 0) return@collectLatest
                                val pg = pagesNow.getOrNull(p0) ?: return@collectLatest
                                val rel0 = laidNow.relIn(pg.start)
                                eye.on = true
                                eye.ch = ch
                                eye.rel = rel0
                                eye.len = a.text.length.coerceAtLeast(1)
                                eye.progress =
                                    ((a.chStart.getOrElse(ch) { 0 } + rel0).coerceIn(0, a.text.length))
                                        .toFloat() / eye.len
                                eye.no = chNos.getOrElse(ch) { 0 }
                            eye.name = chapters.getOrNull(ch)?.title?.trim().orEmpty()
                            }
                        }
                        // 念到哪一句，就翻到那一页。
                        // 比的是原文偏移：srcStart 记的是章内第几个字，不是排版后的位置。
                        LaunchedEffect(pagesNow.size, ch, a, laidNow) {
                            BookPlayer.flow.collect { st ->
                                if (!st.playing || st.srcStart < 0) return@collect
                                if (st.chapter != ch) return@collect
                                // 选着字的时候不翻页。
                                if (bar.state == TextToolbarStatus.Shown) return@collect
                                val abs = a.chStart.getOrElse(ch) { 0 } + st.srcStart
                                var i = 0
                                for (k in pagesNow.indices) {
                                    if (laidNow.abs(pagesNow[k].start) <= abs) i = k else break
                                }
                                if (i != page) page = i
                            }
                        }

                        // 翻一页。章内和跨章走同一条路：没有过道页，没有第二套坐标，
                        // 换章只换内容，不重建这一块，免得整页闪一下。
                        val turn: (Int) -> Unit = { d ->
                            flipAt = System.currentTimeMillis()
                            if (d > 0) {
                                if (page + 1 < pagesNow.size) page += 1
                                else if (ch + 1 < chapters.size) { ch += 1; page = 0; wantPage = 0 }
                            } else {
                                if (page > 0) page -= 1
                                else if (ch > 0) {
                                    /* 退到上一章的最后一页。页是接着切的，上一章现在手上可能只有头几页 ——不能拿 pages().size 当总数，那会退到第 6 页。 */
                                    cache.ensureAll(ch - 1)
                                    val n = cache.pages(ch - 1).size
                                    ch -= 1
                                    page = (n - 1).coerceAtLeast(0)
                                    wantPage = page
                                }
                            }
                        }
                        // 只有一页的时候不收左右划。
                        Box(
                            Modifier.fillMaxSize()
                                /* 左右翻：最外层自己接一道手势，抬手时判定。 */
                                .pointerInput(ch, pi, pagesNow.size) {
                                    val need = 56.dp.toPx()
                                    awaitPointerEventScope {
                                        while (true) {
                                            val down = awaitPointerEvent(PointerEventPass.Initial)
                                                .changes.firstOrNull { it.pressed && !it.previousPressed }
                                                ?: continue
                                            val id = down.id
                                            val from = down.position
                                            var to = from
                                            while (true) {
                                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                                val c = e.changes.firstOrNull { it.id == id } ?: break
                                                to = c.position
                                                if (!c.pressed) break
                                            }
                                            val dx = to.x - from.x
                                            val dy = to.y - from.y
                                            if (kotlin.math.abs(dx) > need &&
                                                kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.6f
                                            ) {
                                                if (bar.state == TextToolbarStatus.Shown) {
                                                    bar.hide(); selKey++
                                                }
                                                turn(if (dx > 0) -1 else 1)
                                            }
                                        }
                                    }
                                }
                        ) {
                            // 底下这一层接「点空白」。字上的点击由正文自己接，不会重复。
                            Box(
                                Modifier.fillMaxSize().tap { if (canTap()) desk = !desk }
                            )

                            // 落好位之前只画一层纸。落好了再画正文，
                            // 这样第一帧就是「存档那一页」，不会先画第 1 页再滑过去。
                            if (!placed) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    T("正在铺纸…", size = 12, color = s.inkFaint)
                                }
                            } else AnimatedContent(
                                targetState = ch to pi,
                                transitionSpec = {
                                    /* 方向按「从哪一页到哪一页」定，不认手上那一下。
                                     * 往回翻和念到前面一句往回拽，都从左边进。 */
                                    val back = if (targetState.first != initialState.first) {
                                        targetState.first < initialState.first
                                    } else targetState.second < initialState.second
                                    val f = if (back) -1 else 1
                                    slideInHorizontally(tween(210)) { w -> w * f } togetherWith
                                        slideOutHorizontally(tween(210)) { w -> -w * f }
                                },
                                label = "page",
                                modifier = Modifier.fillMaxSize(),
                            ) { target ->
                                val c = target.first
                                val pgNo = target.second
                                val lp = cache.pages(c)
                                val ld = cache.laid(c)
                                val idx = pgNo.coerceIn(0, (lp.size - 1).coerceAtLeast(0))
                                val pg = lp[idx]
                                /* 一页 = 正文层 + 页脚层，两层叠在一起。 */
                                Box(Modifier.fillMaxSize()) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .padding(start = padH, end = padH, top = 14.dp, bottom = 26.dp)
                                            .clipToBounds()
                                    ) {
                                        TextBlock(
                                            laid = ld, from = pg.start, to = pg.end, style = bodyStyle,
                                            lines = pg.lines,
                                            hlFrom = markFrom, hlTo = markTo, selKey = selKey,
                                            onDown = { abs -> anchor = abs; anchorAt = System.currentTimeMillis(); pressedAt = anchorAt },
                                            onTag = { abs -> whoAbs = abs },
                                            selRect = if (bar.state == TextToolbarStatus.Shown) bar.rect else Rect.Zero,
                                            onSelStart = { abs -> anchor = abs; anchorAt = System.currentTimeMillis() },
                                            onTap = { if (canTap()) desk = !desk },
                                            canTap = { canTap() },
                                            // 左右翻不用这条账：它按页切，不按块滚。
                                            onLaid = { _, _ -> },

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
                                        T("${idx + 1} / ${lp.size}", size = 10, color = s.inkFaint)
                                        Spacer(Modifier.weight(1f))
                                        T(
                                            chapters.getOrNull(c)?.title ?: book.title,
                                            size = 10, color = s.inkFaint, maxLines = 1,
                                        )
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
                        /* 把正在念的那个字摆到屏幕上。 */
                        suspend fun follow(abs: Int) {
                            val bi = a.blockOf(abs).coerceIn(0, (a.bCount - 1).coerceAtLeast(0))
                            val vh = list.layoutInfo.viewportSize.height
                            if (vh <= 0) return
                            val want = (vh * 0.22f).toInt()
                            val slackLo = (vh * 0.10f).toInt()
                            val slackHi = (vh * 0.55f).toInt()

                            var rec = laidMap[bi]
                            if (rec == null) {
                                // 这一块还没画出来。先把它滚进视口，等它画完再来一次。
                                autoScroll = true
                                runCatching { list.scrollToItem(bi) }
                                withFrameNanos { }
                                withFrameNanos { }
                                autoScroll = false
                                rec = laidMap[bi]
                            }
                            if (rec == null) return

                            val (laid, lay) = rec
                            val r = laid.rendered(abs)
                            val box = runCatching {
                                if (r in 0 until lay.layoutInput.text.length) lay.getBoundingBox(r) else null
                            }.getOrNull()
                            val y = box?.top ?: 0f          // 这一行离块顶的像素
                            val yo = box?.bottom ?: 0f

                            /* 目标位置不能是负数。 */
                            val target = ((y - want).toInt()).coerceIn(0, y.toInt().coerceAtLeast(0))
                            val top = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == bi }
                            if (top != null) {
                                // 这一行现在离视口顶有多远
                                val base = top.offset.toFloat()
                                val cur = base + y
                                val curBot = base + yo
                                // 已经舒舒服服在中间那一带，就不动 —— 每句都滚反而晃。
                                if (cur >= slackLo && curBot <= vh - 60) return
                            }
                            // top == null：这一块根本不在视口里（在很下面或很上面）。
                            // 这里不能提前 return：一屏翻完就再也不跟了。
                            autoScroll = true
                            runCatching { list.animateScrollToItem(bi, target) }
                            delay(120)
                            autoScroll = false

                            // 记的账别无限长：超了就清，反正画出来的块会重新记。
                            if (laidMap.size > 28) laidMap.clear()
                        }

                        LaunchedEffect(playing, ps.total, list, bookNow.title) {
                            if (ps.total <= 0) return@LaunchedEffect
                            /* 这一条必须「怎么着都还活着」。 */
                            while (isActive) {
                                try {
                                    snapshotFlow { Triple(ps.book, ps.chapter, ps.srcStart) }.collect { tri ->
                                        if (tri.first != bookNow.title) return@collect
                                        val pc = tri.second
                                        val ss = tri.third
                                        if (ss < 0) return@collect
                                        if (list.isScrollInProgress) return@collect
                                        // 正选着字呢，别把画面拽走 —— 一拽就跑到别处去，
                                        // 手上那段选区也跟着没了。
                                        if (bar.state == TextToolbarStatus.Shown) return@collect
                                        if (System.currentTimeMillis() < quietUntil) return@collect
                                        val abs = a.chStart.getOrElse(pc) { 0 } + ss
                                        follow(abs)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (t: Throwable) {
                                    delay(400)
                                }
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
                                    hlFrom = markFrom, hlTo = markTo, selKey = selKey,
                                    tag = if (markOn) tagOf(bc) else null,
                                    tagSig = if (markOn) markTick + 1 else 0,
                                    paraGap = effNow.paraGap,
                                    onDown = { abs -> anchor = abs; anchorAt = System.currentTimeMillis(); pressedAt = anchorAt; guardAt = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset },
                                    onTag = { abs -> whoAbs = abs },
                                    selRect = if (bar.state == TextToolbarStatus.Shown) bar.rect else Rect.Zero,
                                    onSelStart = { abs -> anchor = abs; anchorAt = System.currentTimeMillis() },
                                    onTap = { if (canTap()) desk = !desk },
                                    canTap = { canTap() },
                                    onLaid = { ld, r -> laidMap[bi] = ld to r },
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

        // 选着字的时候，点屏幕任何地方都收起工具条、把选区也一起放掉。
        if (bar.state == TextToolbarStatus.Shown) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            if (e.changes.any { it.changedToDownIgnoreConsumed() }) {
                                shutAt = System.currentTimeMillis()
                                bar.hide()
                                selKey++
                            }
                        }
                    }
                }
            )
        }

        val a = atlas
        AnimatedVisibility(
            visible = desk && bar.state != TextToolbarStatus.Shown,
            enter = slideInVertically(tween(200)) { it } + fadeIn(),
            exit = slideOutVertically(tween(170)) { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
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
                    // 拖到哪就停在哪，念也跟着过去。只挪画面的话，跟读那条隔一会儿就把画面拽回来。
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
                    wantPage = -1
                    if (effNow.turn != TurnMode.FLIP && a2 != null && charAt >= 0) {
                        val abs = a2.chStart.getOrElse(ch) { 0 } + charAt
                        scope.launch { list.scrollToItem(a2.blockOf(abs)) }
                    }
                    if (playing && charAt >= 0) {
                        scope.launch { beginAt(app, feed, ch, charAt, effNow, bookNow.tuneJson) }
                    }
                },
                onPrevCh = {
                    if (ch > 0) {
                        ch -= 1; wantPage = 0; page = 0
                        val a2 = atlas
                        if (effNow.turn != TurnMode.FLIP && a2 != null) {
                            scope.launch { list.scrollToItem(a2.blockOf(a2.chStart.getOrElse(ch) { 0 })) }
                        }
                        /* 正在念的时候换章，声音也得跟过去，否则「跟着念的位置滚」那条会把画面拽回来。 */
                        if (playing) scope.launch { beginAt(app, feed, ch, 0, effNow, bookNow.tuneJson) }
                    }
                },
                onNextCh = {
                    if (ch + 1 < chapters.size) {
                        ch += 1; wantPage = 0; page = 0
                        val a2 = atlas
                        if (effNow.turn != TurnMode.FLIP && a2 != null) {
                            scope.launch { list.scrollToItem(a2.blockOf(a2.chStart.getOrElse(ch) { 0 })) }
                        }
                        if (playing) scope.launch { beginAt(app, feed, ch, 0, effNow, bookNow.tuneJson) }
                    }
                },
                onPrevLine = { stepLine(-1) },
                onNextLine = { stepLine(1) },
                onPlay = {
                    if (playing) BookPlayer.holder?.pauseNow()
                    else {
                        /* 手指刚在正文上按过就从那儿开口；否则续这一场、再退到座位。
                         * 隔久了的老 anchor 不算 —— 滑一下屏幕会留一个，拿它当起点就跳走了。 */
                        val at = anchor.takeIf {
                            it > 0 && a != null && a.chOfAbs(it) == ch &&
                                System.currentTimeMillis() - anchorAt < 3000
                        } ?: -1
                        if (at > 0) {
                            anchor = -1
                            scope.launch {
                                feed.rate = rate
                                beginAt(app, feed, ch, anchorRel(a, ch, at), effNow, bookNow.tuneJson)
                            }
                        } else {
                            startListen()
                        }
                    }
                },
                onRate = { rateOpen = true },
                onTimer = { timerOpen = true },
                onStopPick = { stopOpen = true },
                // 「不听了」：连通知一起收掉。
                onQuit = { BookPlayer.quit() },
                hasSession = ps.total > 0,
            )
        }

        // 念多快 / 听到哪 / 定时关闭都挂在这一层。放进控制条那个 Box 会被它的高度裁掉。
        if (rateOpen) {
            SheetPop(title = "念多快", onClose = { rateOpen = false }) {
                FlowChips(
                    com.pagefold.reader.field.Caps.SPEEDS.map {
                        it to com.pagefold.reader.field.Caps.speedText(it)
                    },
                    rate,
                ) { r ->
                    bookRate = r
                    app.shelf.setRate(book.id, r)
                    bookNow = bookNow.copy(rate = r)
                    BookPlayer.holder?.setRate(r)
                    rateOpen = false
                }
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
            /* 候选人是这本书里数出来的所有人，不是「配过嗓子的角色表」。 */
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
                onStart = { m ->
                    Sleep.start(m)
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

        if (bar.state == TextToolbarStatus.Shown) {
            SelPop(
                bar = bar,
                onCopy = {
                    runCatching { bar.copyAction?.invoke() }
                    bar.hide(); selKey++
                },
                onRead = {
                    val at = anchor
                    anchor = -1
                    val a2 = atlas
                    bar.hide(); selKey++
                    scope.launch {
                        runCatching {
                            // 同上：选中的那一段只在本章里认。不然「读这段」会跳到别章。
                            val keep = at.takeIf { it > 0 && a2 != null && a2.chOfAbs(it) == ch } ?: -1
                            feed.rate = rate
                            beginAt(app, feed, ch, anchorRel(a2, ch, keep), effNow, bookNow.tuneJson)
                        }
                    }
                },
            )
        }

        if (toc) {
            TocSheet(
                titles = chapters.map { it.title },
                current = ch,
                onPick = { i ->
                    ch = i.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
                    wantPage = 0
                    val a2 = atlas
                    if (effNow.turn != TurnMode.FLIP && a2 != null) {
                        scope.launch { list.scrollToItem(a2.blockOf(a2.chStart.getOrElse(ch) { 0 })) }
                    }
                    if (playing) scope.launch { beginAt(app, feed, ch, 0, effNow, bookNow.tuneJson) }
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
                    // 嗓子变了，旧那段音频就不作数了：缓存键里带嗓音，天然分开。
                    // 但正在放的那一段还是老嗓子 —— 得从这一句重新开口。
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
                prep = prepNow,
                chLabel = { c ->
                    com.pagefold.reader.book.ChapterNo.label(
                        chNos.getOrElse(c) { 0 }, c, chapters.getOrNull(c)?.title.orEmpty(),
                    )
                },
                chCount = chapters.size,
                nowCh = ch,
                onPrefetch = { wantFrom, wantEnd ->
                    // 正在备的时候，这颗按钮是「停手」。
                    if (prep?.running == true) {
                        BookPlayer.quit()
                        prep = null
                        BookPlayer.say("不备了")
                    } else {
                    val last = (chapters.size - 1).coerceAtLeast(0)
                    val from = wantFrom.coerceIn(0, last)
                    val to = wantEnd.coerceIn(from, last)
                    if (from > last) {
                        BookPlayer.say("这本书没有这么多章")
                    } else {
                        val pool = Catalog.ours(effNow.engines, app.box.custom())
                        if (pool.isEmpty()) {
                            BookPlayer.say("一副嗓音都没开。先去定音里开一路")
                        } else {
                            // 备货要用同一套合成通道，所以得先把手上的播放让开。
                            BookPlayer.holder?.stopNow()
                            BookPlayer.say("从第 ${from + 1} 章备到第 ${to + 1} 章，备完自己收手")
                            prep = PrepNow(true, from, 0, 0, to, "")
                            BookPlayer.run(app) {
                                it.play(
                                    feed, from, 0, effNow, pool,
                                    cacheOnlyMode = true, tune = bookNow.tuneJson,
                                    stopCh = to,
                                )
                            }
                        }
                    }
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
                    wantPage = 0
                    restoreAt = at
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

private fun anchorRel(a: Atlas?, ch: Int, anchor: Int): Int {
    if (a == null) return 0
    val base = a.chStart.getOrElse(ch) { 0 }
    if (anchor <= 0) return 0
    return (anchor - base).coerceIn(0, (a.chEnd.getOrElse(ch) { base } - base).coerceAtLeast(0))
}

private fun profileOf(app: App, book: BookMeta, s: Settings): CastProfile {
    val own = book.castJson.ifBlank { s.castJson }
    val cb = if (own.isNotBlank()) RuleCodec.fromJson(own) else null
    // 存下来的那个名字未必还在音色库里。
    // 先看它在不在音色库里，不在就按开着的嗓源给一副，再不行留空 —— 空就是「未设置」。
    val pool = Catalog.ours(s.engines, app.box.custom())
    val narWant = cb?.narrator?.ifBlank { s.narratorVoice } ?: s.narratorVoice
    val diaWant = cb?.dialog?.ifBlank { s.defaultVoice } ?: s.defaultVoice
    /* 引擎认谁：勾上的名单 + 角色自己的名字。词表里点掉的词不算 —— 那一格点的就是「别拿它认人」。 */
    val off = cb?.off.orEmpty().toSet()
    val known = LinkedHashSet<String>()
    val canon = LinkedHashMap<String, String>()
    cb?.pool?.filter { it.on }?.forEach { n ->
        if (n.name in off) return@forEach
        known += n.name
        n.alt.forEach { if (it.isNotBlank() && it !in off) { known += it; canon[it] = n.name } }
    }
    cb?.roles?.forEach { r ->
        if (r.name.isNotBlank() && r.name !in off) {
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
        voices = cb?.roles?.filter { it.voice.isNotBlank() }?.associate { it.name to it.voice }.orEmpty(),
        styles = cb?.roles?.filter { it.style.isNotBlank() }?.associate { it.name to it.style }.orEmpty(),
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

    // 只用真正开着的嗓子。一副都没开就直说，别拿写死的名字去念。
    val pool = Catalog.ours(s.engines, app.box.custom())
    if (pool.isEmpty()) {
        BookPlayer.say("一副嗓音都没开。去定音里开一路，再来开讲")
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
            // 空章节：整章空白，或者切句没切出东西。空表上 coerceIn 会抛，协程里没人接就是闪退。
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
    hlFrom: Int,
    hlTo: Int,
    selKey: Int,
    onDown: (Int) -> Unit,
    onTap: () -> Unit,
    canTap: () -> Boolean,
    onLaid: (Laid, TextLayoutResult) -> Unit,
    onTag: ((Int) -> Unit)? = null,
    /** 选区在窗口坐标里的外框。没选区就是 [Rect.Zero]。 */
    selRect: Rect = Rect.Zero,
    /** 选区落在这一块上时，把选中的第一个字报回去。 */
    onSelStart: (Int) -> Unit = {},
    /** 这一块的名字签，和它的「第几版」[tagSig]。 */
    tag: java.util.SortedMap<Int, String>? = null,
    tagSig: Int = 0,
    /** 「段间距」那一格。整章分块画，块内和块间都得按同一格走。 */
    paraGap: Int = 0,
) {
    val laid = remember(a, bi, style, tag, tagSig, paraGap) {
        val f = a.bParaFrom.getOrElse(bi) { 0 }
        val t = a.bParaTo.getOrElse(bi) { f }
        val c = if (f < a.pCh.size) a.pCh[f] else 0
        val title = if (f == a.pStartOf(c)) a.chTitle.getOrElse(c) { "" } else ""
        /* 块是段区间，不是整章 —— 直接把这一块的段范围交给 Laid，别让它从章首排到章尾（一章五十万字，那一量就是几秒）。 */
        Laid(a, c, style, tag, Color.Unspecified, f, t, title, paraGap).also { it.growAll() }
    }
    /* 块与块之间也是一条段界（一块正好收在段尾），底下补上同样的间距。 */
    val gap = with(LocalDensity.current) { laid.gapSp.sp.toDp() }
    Box(Modifier.padding(bottom = gap)) {
        TextBlock(
            laid = laid, from = 0, to = laid.len, style = style,
            hlFrom = hlFrom, hlTo = hlTo, selKey = selKey,
            onDown = onDown, onTap = onTap, canTap = canTap, onLaid = onLaid, onTag = onTag,
            selRect = selRect, onSelStart = onSelStart,
        )
    }
}

@Composable
private fun TextBlock(
    laid: Laid,
    from: Int,
    to: Int,
    style: TextStyle,
    hlFrom: Int,
    hlTo: Int,
    selKey: Int,
    onDown: (Int) -> Unit,
    onTap: () -> Unit,
    canTap: () -> Boolean,
    /** 这一页最多画几行。 */
    lines: Int = 0,
    onLaid: ((Laid, TextLayoutResult) -> Unit)? = null,
    /** 点到名字签上。参数是那一段的全书偏移。 */
    onTag: ((Int) -> Unit)? = null,
    /** 选区在窗口坐标里的外框。没选区就是 [Rect.Zero]。 */
    selRect: Rect = Rect.Zero,
    /** 选区落在这一块上时，把选中的第一个字报回去。 */
    onSelStart: (Int) -> Unit = {},

) {
    val s = LocalSkin.current
    // 和切页那边用的是同一个取字法：掐掉页尾换行，两边量出来、画出来才是同一份。
    val body = remember(laid, from, to) { laid.slice(from, to) }
    val lay = remember(laid, from) { Slot<TextLayoutResult>() }
    val a = if (hlFrom >= 0) laid.rendered(hlFrom) - from else -1
    val b = if (hlTo >= 0) laid.rendered(hlTo) - from else -1

    var inWindow by remember { mutableStateOf(Rect.Zero) }

    /* 选区给的是窗口坐标，版面是块内坐标。取落在选区里的第一个字：
       「从这里读」该从选中的第一个字开口，不是手指最后按下的那个字。
       只扫选区顶端那一行 —— 拖手柄时每帧都会走到这儿，整块逐字量会卡。 */
    LaunchedEffect(selRect, inWindow) {
        val l = lay.v ?: return@LaunchedEffect
        if (selRect == Rect.Zero || inWindow == Rect.Zero) return@LaunchedEffect
        if (!inWindow.contains(selRect.center)) return@LaunchedEffect
        val r = selRect.translate(-inWindow.left, -inWindow.top)
        val line = l.getLineForVerticalPosition((r.top + 1f).coerceAtLeast(0f))
        if (line !in 0 until l.lineCount) return@LaunchedEffect
        val s0 = l.getLineStart(line)
        val e0 = l.getLineEnd(line, visibleEnd = true)
        for (i in s0 until minOf(e0, body.length)) {
            val box = runCatching { l.getBoundingBox(i) }.getOrNull() ?: continue
            if (box.height < 0.5f) continue
            if (box.left >= r.left - 2f && box.right <= r.right + 2f) {
                onSelStart(laid.abs(from + i))
                break
            }
        }
    }

    key(selKey) {
        /* 选择域放在块自己身上，不往上包。这是 Compose 里选择与滚动抢同一份指针事件的必然冲突，不是参数没调好。 */
        SelectionContainer {
            BasicText(
                text = body,
                style = style,
                maxLines = if (lines > 0) lines else Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
                onTextLayout = { r ->
                    lay.v = r
                    onLaid?.invoke(laid, r)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { inWindow = it.boundsInWindow() }
                    .drawBehind {
                        if (a < 0 || b <= a) return@drawBehind
                        val l = lay.v ?: return@drawBehind
                        val s0 = a.coerceIn(0, body.length)
                        val e0 = b.coerceIn(s0, body.length)
                        if (e0 > s0) drawPath(l.getPathForRange(s0, e0), s.flame.copy(alpha = 0.18f))
                    }
                    .pointerInput(laid, from) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                val c = e.changes.firstOrNull { it.changedToDownIgnoreConsumed() }
                                if (c != null) {
                                    val off = lay.v?.getOffsetForPosition(c.position)
                                    if (off != null && off >= 0) {
                                        /* 先看是不是点在名字签上。签子是旁注，点它要的是「这一句归谁」，不是「从这里开始读」。 */
                                        val tg = laid.tagAt(from + off)
                                        if (tg != null && onTag != null) onTag(tg)
                                        else onDown(laid.abs(from + off))
                                    }
                                }
                            }
                        }
                    }
                    /* 抬手算不算「点了一下」。少了第一条，LazyColumn 一边滑一边吃事件，抬手照样被当成点空白。 */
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
                                        if (!eaten && !onTagDown && far < 12f &&
                                            c0.uptimeMillis - downAt < 320L && canTap()
                                        ) onTap()
                                        onTagDown = false
                                    }
                                    downPos = null
                                }
                            }
                        }
                    }
            )
        }
    }
}

// ───────────────────────── 选中工具条 ─────────────────────────

class BookBar2 : TextToolbar {
    var state by mutableStateOf(TextToolbarStatus.Hidden)
    override val status: TextToolbarStatus get() = state
    var copyAction: (() -> Unit)? = null
    var rect by mutableStateOf(Rect.Zero)

    override fun hide() {
        state = TextToolbarStatus.Hidden
        copyAction = null
    }

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        this.rect = rect
        state = TextToolbarStatus.Shown
        copyAction = onCopyRequested
    }
}

@Composable
private fun SelPop(bar: BookBar2, onCopy: () -> Unit, onRead: () -> Unit) {
    val s = LocalSkin.current
    val r = bar.rect
    val gap = with(LocalDensity.current) { 52.dp.toPx() }
    Popup(
        offset = IntOffset(
            (r.left.toInt() - 40).coerceIn(8, 2000),
            (r.top - gap).toInt().coerceAtLeast(8),
        ),
        properties = PopupProperties(focusable = false, dismissOnClickOutside = false),
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(12.dp))
                .background(s.surface)
                .border(1.dp, s.hairSoft, RoundedCornerShape(12.dp))
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BarText("复制", onCopy)
            Box(Modifier.width(1.dp).height(14.dp).background(s.hairSoft))
            BarText("从这里读", onRead)
        }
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

/** 篇目。半张纸，不是整屏。整屏的列表会把人从正文里拽出来 —— 看书看到一半想跳回，眼睛还想留在原地。 */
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

/** 正在备货的那一段：备到第几回、第几段、一共几段、要备到哪一回。 */
private data class PrepNow(
    val running: Boolean,
    val ch: Int,
    val at: Int,
    val all: Int,
    val to: Int,
    val note: String,
)

/** 预缓存实况一行。「第 12 回 · 3 / 47 段」比任何说明都好用 —— 它回答的是「还要多久」。 */
@Composable
private fun PrepLine(prep: PrepNow?, gap: Int, nameOf: (Int) -> String) {
    val s = LocalSkin.current
    val row = prep
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(s.panelSink)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        if (row == null) {
            T("尚未预缓存。上面那两格是起止章，按钮照它备。", size = 11, color = s.inkFaint)
        } else if (row.running) {
            Column {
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
        } else {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(row.note.ifBlank { "备到" }, size = 11, color = s.inkDim)
                    Spacer(Modifier.weight(1f))
                    T(if (gap > 0) "共 $gap 章" else "没开", size = 10, color = s.inkFaint)
                }
                Spacer(Modifier.height(3.dp))
                T(
                    "上一次停在「" + nameOf(row.ch) + "」" +
                        if (row.all > 0) " · ${row.at} / ${row.all} 段" else "",
                    size = 11, color = s.ink,
                )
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
    prep: PrepNow?,
    /** 第几章在书里叫什么。备货那几行照它写。 */
    chLabel: (Int) -> String,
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

    /* 子纸（挑嗓子、挑调门）必须摆在这张纸外面，同级。 */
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
                // 分组名与顺序同定音那一块，两边指的是同一件事，叫法必须一样。
                Group("驿传")
                Row2("按段落断语气", null) {
                    Pill(settings.cue) { app.field.edit { c -> c.copy(cue = it) } }
                }
                TuneRow("prefetchChars", eff, ::tune)
                TuneRow("chunkChars", eff, ::tune)
                TuneRow("gapMs", eff, ::tune)

                Group("预缓存")
                val mark = remember(tuneJson) { com.pagefold.reader.field.Tune.decode(tuneJson) }
                val last = (chCount - 1).coerceAtLeast(0)
                val start = (mark["prepStart"] ?: nowCh).coerceIn(0, last)
                val end = (mark["prepEnd"] ?: (start + eff.cacheChapters - 1)).coerceIn(start, last)
                Row2("起始章", "从这一章开始备") {
                    Num(start + 1, { tune("prepStart", it - 1) }, 1, chCount.coerceAtLeast(1), 1, "章")
                }
                Row2("结束章", "备到这一章为止") {
                    Num(end + 1, { tune("prepEnd", it - 1) }, 1, chCount.coerceAtLeast(1), 1, "章")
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
                    gap = eff.cacheChapters.coerceIn(0, 20),
                    /* 备货那几行也照书里称呼写：有个「序」在那儿，位置 + 1 就多算一章。 */
                    nameOf = chLabel,
                )

                Spacer(Modifier.height(8.dp))
                val readyEnd = (com.pagefold.reader.field.Tune.decode(tuneJson)["prepEnd"]
                    ?: (start + eff.cacheChapters - 1)).coerceIn(start, last)
                Btn(
                    if (prep?.running == true) "这就停手"
                    else "把第 ${start + 1} 到第 ${readyEnd + 1} 章备下",
                    { onPrefetch(start, readyEnd) },
                    if (prep?.running == true) BtnKind.DANGER else BtnKind.GHOST,
                    Modifier.fillMaxWidth(),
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
                        // 「全照默认」抄一份此刻定音里那套，不是清空 —— 清空就落回全局。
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

/** 挑嗓子。列表按嗓源分组；一路没开就是空的。 */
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
            T("一副嗓音都没有。", size = 13, color = s.ink)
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
    // 手指按在进度条上的时候，页码跟着手指走 —— 松手之前就知道会跳到哪儿。
    var seekAt by remember { mutableStateOf<Float?>(null) }
    val shownPage = seekAt?.let { ((it * (total - 1)).roundToInt() + 1).coerceIn(1, total) }
        ?: (page + 1).coerceIn(1, total)
    val left = leftCh

    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .background(s.ground, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                // 导航条收起来以后，底下没有任何东西挡着了 —— 再留一指宽，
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
                // 但不接手势 —— 拖也拖不动，不如让它安安静静摊在那儿。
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
                Tap("上一句", onPrevLine)
                Spacer(Modifier.width(5.dp))
                Tap("上一章", onPrevCh, small = true)
                Spacer(Modifier.width(9.dp))
                BigPause(playing, onPlay)
                Spacer(Modifier.width(9.dp))
                Tap("下一章", onNextCh, small = true)
                Spacer(Modifier.width(5.dp))
                Tap("下一句", onNextLine)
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
                // 没在念的时候不摆「不听了」—— 一颗永远按不动的按钮只是噪音。
                if (hasSession) {
                    Spacer(Modifier.width(8.dp))
                    Tap("不听了", onQuit)
                }
            }
        }

    }
}

/** 一个能被按的「字」。不画边框：一屏六个带框的格子，看着像仪表盘。 */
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

private fun sleepShort(sec: Int): String {
    val m = (sec + 59) / 60
    return if (m >= 60) "${m / 60} 时 ${m % 60} 分" else "$m 分"
}

@Composable
private fun SheetPop(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    /* 遮罩压一层纸色，不压黑。黑色遮罩在任何一套主题里都是「另一个系统弹窗」，跟纸一点都不搭。 */
    Paper(title = title, onClose = onClose) { content() }
}

/** 念到几时停。六个常用的点横着排，点一下就是它；要别的数自己加减。 */
@Composable
private fun TimerPop(
    leftSec: Int,
    onStart: (Int) -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    val s = LocalSkin.current
    val marks = listOf(15, 30, 45, 60, 90, 120)
    var mins by remember { mutableIntStateOf(if (leftSec > 0) (leftSec / 60).coerceIn(1, 180) else 30) }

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
                // 只有底下那颗「算了」，人往上找半天找不到关的地方。
                IconBtn(Icons.Default.Close, "关上", onClose, size = 30.dp)
            }
            // 正在走的时候，这里就是一块表。不给它位置，人只能去猜还剩多少。
            if (leftSec > 0) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    T(Sleep.mmss(leftSec), size = 42, color = s.flame, weight = FontWeight.Medium)
                    Spacer(Modifier.width(9.dp))
                    T("到点自己打住", size = 11, color = s.inkFaint,
                        modifier = Modifier.padding(bottom = 9.dp))
                }
            }

            Spacer(Modifier.height(16.dp))
            marks.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { m ->
                        val on = mins == m
                        Box(
                            Modifier.weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) s.flame else s.panelSink)
                                .tap {
                                    mins = m
                                }
                                .padding(vertical = 13.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    "$m",
                                    fontSize = 17.sp,
                                    color = if (on) s.onFlame else s.ink,
                                    fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    "分",
                                    fontSize = 9.sp,
                                    color = if (on) s.onFlame else s.inkFaint,
                                    modifier = Modifier.padding(bottom = 2.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T("自己定", size = 12, color = s.inkDim)
                Spacer(Modifier.weight(1f))
                Key("−") { if (mins - 5 >= 1) mins -= 5 }
                Box(
                    Modifier.width(78.dp).height(38.dp)
                        .clip(RoundedCornerShape(9.dp)).background(s.panelSink),
                    contentAlignment = Alignment.Center
                ) { T("$mins 分", size = 15, color = s.ink) }
                Key("+") { if (mins + 5 <= 180) mins += 5 }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (leftSec > 0) Btn("不设了", onClear, BtnKind.GHOST, Modifier.weight(1f))
                else Btn("算了", onClose, BtnKind.GHOST, Modifier.weight(1f))
                Btn("就这么定", {
                    // 定时这条链上任何一步出错（都是老接口），都不该把整个阅读页带走。
                    runCatching { onStart(mins) }
                }, BtnKind.PRIMARY, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Wheel(count: Int, initial: Int, unit: String, fmt: (Int) -> String, onChange: (Int) -> Unit) {
    val s = LocalSkin.current
    val state = rememberLazyListState(initialFirstVisibleItemIndex = initial.coerceIn(0, (count - 1).coerceAtLeast(0)))
    val fling = rememberSnapFlingBehavior(lazyListState = state)
    Box(Modifier.height(132.dp).width(64.dp), contentAlignment = Alignment.Center) {
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = 44.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(count) { i ->
                Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
                    Text(
                        fmt(i),
                        fontSize = 18.sp,
                        color = if (state.firstVisibleItemIndex == i) s.ink else s.inkFaint,
                        fontWeight = if (state.firstVisibleItemIndex == i) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(44.dp)
                .border(1.dp, s.hair, RoundedCornerShape(10.dp))
        )
    }
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex }.collect { onChange(it) }
    }
}

@Composable
private fun TopWord(text: String, onClick: () -> Unit) {
    val s = LocalSkin.current
    Text(
        text, fontSize = 12.sp, color = s.inkDim,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .tap { onClick() }
            .padding(horizontal = 9.dp, vertical = 7.dp)
    )
}

@Composable
private fun SoftWord(text: String, onClick: () -> Unit, on: Boolean = false, enabled: Boolean = true) {
    val s = LocalSkin.current
    val fg = when {
        !enabled -> s.inkFaint.copy(alpha = 0.45f)
        on -> s.flame
        else -> s.inkDim
    }
    Text(
        text, fontSize = 12.sp, color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (on && enabled) s.flameGhost else Color.Transparent)
            .tap(enabled) { onClick() }
            .padding(horizontal = 11.dp, vertical = 8.dp)
    )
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

/** 一条拖到底的进度条。做法跟定音里的滑杆（Ruler）一致：整条都能按 —— 横着推接手。 */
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

/** 切一章的签：哪几个位置是对白、各归谁。键是全书偏移，跟 [Laid] 取签、跟名字签点开时查的是同一把尺子。 */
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

