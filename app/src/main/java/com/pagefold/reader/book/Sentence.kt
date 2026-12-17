package com.pagefold.reader.book

/** 一句话：正文里从哪到哪，写的是什么，谁念，什么调门。区间用章内偏移，跟 [Line.srcStart] 同一把尺子。 */
data class Sentence(
    val srcStart: Int,
    val srcEnd: Int,
    val text: String,
    /** 这一句的音色名。空 = 按 [dialog] 取旁白或对白那副。 */
    val voice: String = "",
    /** 这一句的调门。空 = 跟着全局走。 */
    val style: String = "",
    /** 这一句是对白。 */
    val dialog: Boolean = false,
    /** 这一句是章节标题，单独合成。 */
    val head: Boolean = false,
)

/**
 * 把 [Line] 再切成句子。句子表就是显示、播放、跳转、库房共用的那一张。
 * 不跨行取字；`srcStart` 递增，[at] 的二分靠它；不产空句。
 */
object Sentences {

    /** 句末。分号与省略号也算：一整段常靠它们分句。 */
    private const val STOPS = "。！？…；!?;"

    /** 收尾符号：句末标点后面的引号、括号并进这一句，别让下一句从引号开头。 */
    private const val TAILS = "」』”’）)》〉】"

    /** 短于这个字数的并进前一句。`「是。」` 单独成句，念出来没有意义。 */
    private const val MIN = 4

    /** 引子行：「谁谁道：」「谁谁问，」。它跟后面那句话算一句。 */
    private val LEAD = Regex("^[^。！？…；!?;]{0,30}(道|说|问|答|喊|嚷|笑|骂|喝|应|念|讲|嘀咕)(着)?[：:，,]?$")

    /** 话尾：「谁谁道。」「谁谁说？」。它跟前面那一句算作同一句。 */
    private val TAIL = Regex("^([^，。！？…；：,.;:!?;“”\"\\s]{1,8}?)(地)?(道|说|问|答)(着)?[。！？…!?]$")

    /** 不算字数的符号：标点、引号、括号、空白。 */
    private const val SKIP = "，。！？…；：、,.!?;:—～“”\"'‘’「」『』（）()《》〈〉【】 \t\n\u3000"

    /** 太短的句子单独合成又短又硬；并进相邻那一句一起念。 */
    private const val SHORT = 4

    /** 整句就是这些词时不算话尾：它们是副词或问句里的话，不是「谁谁说」。 */
    private val BAD_HEAD = setOf(
        "正", "又", "再", "也", "都", "就", "便", "才", "还", "可", "敢", "能", "会", "要",
        "大声", "小声", "低声", "高声", "轻声", "沉声", "冷声", "冷笑", "笑着", "哭着",
        "认真", "平静", "冷", "忙", "急", "连忙", "赶紧", "急忙", "随口", "顺口", "顺嘴",
        "不禁", "不由", "忽然", "突然", "立刻", "马上", "于是", "接着", "然后", "继续",
        "不停", "一直", "反复", "知", "味", "难", "学", "回", "谈", "论",
    )

    fun of(lines: List<Line>): List<Sentence> {
        if (lines.isEmpty()) return emptyList()
        val out = ArrayList<Sentence>(lines.size * 2)
        var lead: Sentence? = null
        var prevDialog = false

        for (l in lines) {
            val t = l.text
            if (t.isBlank()) continue
            /* 起点是从章首数过来的偏移。没填的（-1）接在上一条后面，不退回 0，退回 0
             * 会让整章的句子起点全部相等，二分定位就废了。 */
            val base = if (l.srcStart >= 0) l.srcStart
            else out.lastOrNull()?.srcEnd ?: lead?.srcEnd ?: 0
            val trim = t.trim()
            val at = t.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)

            /* 章节标题单独成句，不跟前后任何一句合并。 */
            if (l.head) {
                lead?.let { add(out, it) }
                lead = null
                add(
                    out,
                    Sentence(
                        base + at, base + at + trim.length, trim,
                        voice = l.voice, style = l.style, dialog = false, head = true,
                    )
                )
                prevDialog = false
                continue
            }

            if (!l.isDialog && isLead(trim)) {
                lead?.let { add(out, it) }
                lead = Sentence(
                    base + at, base + at + trim.length, trim,
                    voice = l.voice, style = l.style, dialog = false,
                )
                prevDialog = false
                continue
            }

            /* 引号后面跟的「谁谁道。」跟前面那一句算一句。 */
            if (lead == null && prevDialog && isTail(trim) && out.isNotEmpty()) {
                val from = base + at
                val last = out[out.size - 1]
                if (from >= last.srcEnd) {
                    out[out.size - 1] = last.copy(
                        srcEnd = from + trim.length,
                        text = soften(last.text, trim),
                    )
                    prevDialog = false
                    continue
                }
            }

            val tmp = ArrayList<Sentence>(4)
            split(t, base, l.voice, l.style, l.isDialog, tmp)
            val p = lead
            if (p == null) {
                tmp.forEach { add(out, it) }
                prevDialog = l.isDialog
                continue
            }
            lead = null
            if (tmp.isEmpty()) {
                add(out, p)
                prevDialog = l.isDialog
                continue
            }
            val f = tmp[0]
            val glue = if (p.text.isEmpty() || p.text.last() in "，。！？…；：,.;:!?") "" else "，"
            add(
                out,
                Sentence(
                    p.srcStart, f.srcEnd, p.text + glue + f.text,
                    voice = l.voice, style = l.style, dialog = l.isDialog,
                )
            )
            for (k in 1 until tmp.size) add(out, tmp[k])
            prevDialog = l.isDialog
        }
        lead?.let { add(out, it) }
        return glue(out)
    }

    /** 接成一句时，前一段末尾的句末标点改成逗号，句内不在那儿停很久。 */
    private fun soften(a: String, b: String): String {
        if (a.isEmpty() || b.isEmpty()) return a + b
        val last = a.last()
        if (last in "。！？!?；;.") return a.dropLast(1) + "，" + b
        return a + b
    }

    /** 一行里有多少个字（不算标点与空白）。 */
    private fun core(text: String): Int = text.count { it !in SKIP }

    /**
     * 「对了！」「嘶！」这类只有几个字的句子并进相邻那一句。
     * 同一行的并前后那一句；隔行时只有两边都是旁白且同一副音色才并。
     * 并进去的句子用被并那一句的音色与调门。
     */
    private fun glue(list: ArrayList<Sentence>): List<Sentence> {
        if (list.size < 2) return list
        val out = ArrayList<Sentence>(list.size)
        var i = 0
        while (i < list.size) {
            val s = list[i]
            val n = core(s.text)
            if (s.head || n == 0 || n > SHORT) {
                out.add(s)
                i++
                continue
            }
            val next = list.getOrNull(i + 1)
            if (next != null && !next.head && (next.srcStart - s.srcEnd <= 2 ||
                    (!s.dialog && !next.dialog && next.voice == s.voice))) {
                out.add(
                    Sentence(
                        s.srcStart, next.srcEnd, soften(s.text, next.text),
                        voice = next.voice, style = next.style,
                        dialog = next.dialog, head = false,
                    )
                )
                i += 2
                continue
            }
            val prev = out.lastOrNull()
            if (prev != null && !prev.head && (s.srcStart - prev.srcEnd <= 2 ||
                    (!s.dialog && !prev.dialog && s.voice == prev.voice))) {
                out[out.size - 1] = prev.copy(srcEnd = s.srcEnd, text = soften(prev.text, s.text))
                i++
                continue
            }
            out.add(s)
            i++
        }
        return out
    }

    /** 这一行是不是「谁谁道：」那种引子，要跟后面那一句算一句。短到能跟后一句共用一副音色才算。 */
    fun isLead(text: String): Boolean {
        val t = text.trim()
        return t.isNotEmpty() && t.length <= 12 && LEAD.matches(t)
    }

    /** 这一行是不是「谁谁道。」那种话尾，要跟前面那一句算一句。 */
    fun isTail(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t.length > 16) return false
        val m = TAIL.matchEntire(t) ?: return false
        val head = m.groupValues[1]
        val verb = m.groupValues[3]
        if (head in BAD_HEAD) return false
        if (head.endsWith("这么") || head.endsWith("那么")) return false
        if (head.endsWith("这样") || head.endsWith("那样")) return false
        if (verb == "答" && head.endsWith("不")) return false
        if (verb == "问" && (head.endsWith("故") || head.endsWith("学"))) return false
        if (head.isNotEmpty() && head.last() in "敢能会要想该得肯愿") return false
        if (head.endsWith("知") && verb == "道") return false
        if (head.endsWith("味") && verb == "道") return false
        if (head.endsWith("难") && verb == "道") return false
        return true
    }

    /** 一行切成几句。 */
    private fun split(
        t: String,
        base: Int,
        voice: String,
        style: String,
        dialog: Boolean,
        out: ArrayList<Sentence>,
    ) {
        var a = 0
        var i = 0
        while (i < t.length) {
            if (STOPS.indexOf(t[i]) < 0) {
                i++
                continue
            }
            var b = i + 1
            while (b < t.length && (STOPS.indexOf(t[b]) >= 0 || TAILS.indexOf(t[b]) >= 0)) b++
            emit(out, t, base, a, b, voice, style, dialog)
            a = b
            i = b
        }
        if (a < t.length) emit(out, t, base, a, t.length, voice, style, dialog)
    }

    private fun add(out: ArrayList<Sentence>, s: Sentence) {
        if (s.srcEnd <= s.srcStart) return
        val last = out.lastOrNull() ?: run { out.add(s); return }
        if (s.srcStart < last.srcStart) return
        if (s.srcStart == last.srcStart) {
            if (s.srcEnd > last.srcEnd) out[out.size - 1] = last.copy(srcEnd = s.srcEnd, text = last.text + s.text)
            return
        }
        out.add(s)
    }

    private fun emit(
        out: ArrayList<Sentence>,
        t: String,
        base: Int,
        a0: Int,
        b0: Int,
        voice: String,
        style: String,
        dialog: Boolean,
    ) {
        var a = a0
        var b = b0
        while (a < b && t[a].isWhitespace()) a++
        while (b > a && t[b - 1].isWhitespace()) b--
        if (b <= a) return

        val body = t.substring(a, b)
        val from = base + a
        val to = base + b

        /* 太短：并进前一句。只在本行内并。 */
        val last = out.lastOrNull()
        if (body.length < MIN && last != null && last.srcEnd > base) {
            out[out.size - 1] = last.copy(srcEnd = to, text = last.text + body)
            return
        }
        add(out, Sentence(from, to, body, voice = voice, style = style, dialog = dialog))
    }

    /** 落点在哪一句。句子表为空回 −1。 */
    fun at(list: List<Sentence>, pos: Int): Int {
        if (list.isEmpty()) return -1
        var lo = 0
        var hi = list.size - 1
        while (lo < hi) {
            val m = (lo + hi + 1) / 2
            if (list[m].srcStart <= pos) lo = m else hi = m - 1
        }
        return lo
    }
}
