package com.pagefold.reader.book

/**
 * 一口气：一次请求合成、一次播放的一段。
 *
 * 把同一副音色的连续几行粘起来，一次发出去。
 *
 * @param from   首行在行表里的下标
 * @param to     末行的下标加一
 * @param voice  整块共用一副音色
 * @param style  整块共用一套调门。空 = 按 [dialog] 取默认
 * @param dialog 块内对白的字多于旁白
 */
data class Block(
    val from: Int,
    val to: Int,
    val text: String,
    val voice: String,
    val style: String,
    val dialog: Boolean,
    /** 这一段在章内的起止偏移。−1 = 按行边界算，也就是整块。 */
    val a0: Int = -1,
    val b0: Int = -1,
    /** 块内每一段在 [text] 里的起点，末项等于 [text] 的长度。空 = 整块一段。 */
    val seams: List<Int> = emptyList(),
    /** 段首在章内的偏移，跟 [seams] 一格对一格。末项是这一块的结尾。 */
    val offs: List<Int> = emptyList(),
    /** 从一章中间截出来的临时块，不属于整章块表。 */
    val partial: Boolean = false,
    /** 每一段是不是对白，跟 [seams] 一格对一格。空 = 全按旁白。 */
    val dlg: List<Boolean> = emptyList(),
)

/** 每章第一块的上限。起播时只等这一块。 */
const val LEAD_CHARS = 160

/** 其余每块的上限。一块一次请求，装同一副音色的连续几行。 */
const val BLOCK_CHARS = 600

/** 句末标点。粘块时前一行已收尾就不补逗号。 */
private const val STOPS = "。！？…；：，、,.;:!?—"

/** 「说道：」「笑道，」这类引子。 */
private val LEAD_IN = Regex("(道|说|问|答|喊|嚷|笑|骂|喝|应|念|讲|嘀咕)(着)?[：:，,]?$")

/**
 * 把行序列粘成块。块边界只由整章的文字、[lead]、[headFirst] 定，跟从哪一行起播无关；
 * 预缓存与播放要算出同一份，差一块整章就对不上。引号前的短引导语并进后面那一块。
 * 调用方 [com.pagefold.reader.play.BookPlayer] 与 [com.pagefold.reader.play.Prep]。
 *
 * @param lead 第一块的上限，起播时只等这一块
 * @param headFirst 第一块再按行切一刀，首行单独成块
 */
fun blocksOf(
    lines: List<Line>,
    lead: Int = LEAD_CHARS,
    headFirst: Boolean = false,
): List<Block> {
    if (lines.isEmpty()) return emptyList()
    val cap0 = lead.coerceIn(60, BLOCK_CHARS)

    val voice = Array(lines.size) { lines[it].voice }
    val style = Array(lines.size) { lines[it].style }
    /* 倒着走：连着几条引导语时，最后一条先认到后面那句话，前一条跟着认它。 */
    for (i in lines.size - 2 downTo 0) {
        val l = lines[i]
        if (l.head || l.isDialog || l.text.length > 12) continue
        if (!LEAD_IN.containsMatchIn(l.text.trim())) continue
        voice[i] = voice[i + 1]
        style[i] = style[i + 1]
    }

    /* 话尾跟前面那句对白算一句，用对白那副音色，免得正好在块界上分开。 */
    for (i in 1 until lines.size) {
        val l = lines[i]
        if (l.head || l.isDialog || lines[i - 1].head || !lines[i - 1].isDialog) continue
        if (!Sentences.isTail(l.text)) continue
        voice[i] = voice[i - 1]
        style[i] = style[i - 1]
    }

    val out = ArrayList<Block>(lines.size / 6 + 4)
    var from = 0
    var chars = 0
    val sb = StringBuilder(BLOCK_CHARS + LEAD_CHARS)

    fun flush(to: Int) {
        if (to <= from) return
        var d = 0
        var n = 0
        /* 每段的起点按拼好的那份文字重放一遍，逗号也照补。 */
        val cuts = ArrayList<Int>(to - from + 1)
        val offs = ArrayList<Int>(to - from + 1)
        val dl = ArrayList<Boolean>(to - from)
        var len = 0
        for (k in from until to) {
            val t = lines[k].text.length
            if (len > 0 && sb[len - 1] !in STOPS) len++
            cuts.add(len)
            offs.add(lineStart(lines, k))
            dl.add(lines[k].isDialog)
            len += t
            if (lines[k].isDialog) d += t else n += t
        }
        cuts.add(len)
        offs.add(lineEnd(lines, to - 1))
        out.add(
            Block(
                from, to, sb.toString(), voice[from], style[from], d > n,
                lineStart(lines, from), lineEnd(lines, to - 1), cuts, offs, dlg = dl,
            )
        )
        sb.setLength(0)
        chars = 0
        from = to
    }

    for (i in lines.indices) {
        val l = lines[i]
        /* 章节标题单独一块，不跟前后正文粘在一起。 */
        if (l.head) {
            flush(i)
            sb.append(l.text)
            chars = l.text.length
            flush(i + 1)
            continue
        }
        val cap = if (out.isEmpty() && from == 0) cap0 else BLOCK_CHARS
        /* 补的那个逗号也占一格，不算进来这一块会超出一两个字。 */
        var glue = if (chars > 0 && sb.isNotEmpty() && sb[sb.length - 1] !in STOPS) 1 else 0
        if (chars > 0 && (voice[i] != voice[from] || chars + glue + l.text.length > cap)) {
            flush(i)
            /* 刚切了块，块首不补逗号。 */
            glue = 0
        }
        if (glue == 1) { sb.append('，'); chars++ }
        sb.append(l.text)
        chars += l.text.length
        if (chars >= cap) flush(i + 1)
    }
    flush(lines.size)

    /* 引子跟后面那一句算一句，不能落在块尾：拆开就会被当成两句。 */
    val fixed = ArrayList<Block>(out.size)
    for (b in out) {
        if (fixed.isNotEmpty()) {
            val prev = fixed[fixed.size - 1]
            val last = if (prev.to > prev.from) lines[prev.to - 1] else null
            if (last != null && prev.to - prev.from > 1 && !last.isDialog &&
                !last.head && !lines[b.from].head && Sentences.isLead(last.text)
            ) {
                fixed[fixed.size - 1] = blockOf(lines, prev.from, prev.to - 1, prev.voice, prev.style)
                fixed.add(blockOf(lines, prev.to - 1, b.to, b.voice, b.style))
                continue
            }
        }
        fixed.add(b)
    }

    /* 话尾跟前面那句算一句，不能落在块首。 */
    val glued = ArrayList<Block>(fixed.size)
    for (b in fixed) {
        val prev = glued.lastOrNull()
        if (prev != null && b.from < b.to && prev.to == b.from && prev.to > prev.from) {
            val first = lines[b.from]
            val last = lines[prev.to - 1]
            if (!first.head && !first.isDialog && !last.head &&
                first.voice == last.voice && Sentences.isTail(first.text)
            ) {
                glued[glued.size - 1] =
                    blockOf(lines, prev.from, b.from + 1, prev.voice, prev.style)
                if (b.from + 1 < b.to) {
                    glued.add(blockOf(lines, b.from + 1, b.to, b.voice, b.style))
                }
                continue
            }
        }
        glued.add(b)
    }

    if (headFirst && glued.isNotEmpty()) {
        val b0 = glued[0]
        if (b0.to - b0.from >= 2) {
            glued[0] = blockOf(lines, b0.from, b0.from + 1, b0.voice, b0.style)
            glued.add(1, blockOf(lines, b0.from + 1, b0.to, b0.voice, b0.style))
        }
    }
    return glued
}

/** 按行区间重拼一块。 */
private fun blockOf(lines: List<Line>, from: Int, to: Int, voice: String, style: String): Block {
    val sb = StringBuilder()
    val cuts = ArrayList<Int>(to - from + 1)
    val offs = ArrayList<Int>(to - from + 1)
    val dl = ArrayList<Boolean>(to - from)
    var d = 0
    var n = 0
    for (i in from until to) {
        val l = lines[i]
        if (sb.isNotEmpty() && sb[sb.length - 1] !in STOPS) sb.append('，')
        cuts.add(sb.length)
        offs.add(lineStart(lines, i))
        dl.add(l.isDialog)
        sb.append(l.text)
        if (l.isDialog) d += l.text.length else n += l.text.length
    }
    cuts.add(sb.length)
    offs.add(lineEnd(lines, to - 1))
    return Block(
        from, to, sb.toString(), voice, style, d > n,
        lineStart(lines, from), lineEnd(lines, to - 1), cuts, offs, dlg = dl,
    )
}

/** 章内偏移落在第几行。超出范围就夹到首末行。 */
fun lineAt(lines: List<Line>, pos: Int): Int {
    if (lines.isEmpty()) return 0
    var lo = 0
    var hi = lines.size - 1
    while (lo < hi) {
        val m = (lo + hi + 1) / 2
        if (lines[m].srcStart <= pos) lo = m else hi = m - 1
    }
    return lo
}

/** 这一行在章内的结尾偏移。 */
fun lineEnd(lines: List<Line>, at: Int): Int {
    val l = lines.getOrNull(at.coerceIn(0, (lines.size - 1).coerceAtLeast(0))) ?: return 0
    return if (l.srcEnd >= 0) l.srcEnd else l.srcStart + l.text.length
}

/**
 * 章内两处偏移之间的一段。起播与「下一句」都按字符区间切，段与段之间不重叠。
 *
 * 块的范围按行界报，文字按偏移切，一句话常落在行的中间。
 *
 * @return 取不到（区间反了、行表空）返回 null
 */
fun spanOf(lines: List<Line>, from: Int, to: Int): Block? {
    if (lines.isEmpty() || to <= from) return null
    val a = lineAt(lines, from)
    val b = lineAt(lines, to - 1)
    if (b < a) return null
    val sb = StringBuilder(BLOCK_CHARS)
    val cuts = ArrayList<Int>(b - a + 2)
    val offs = ArrayList<Int>(b - a + 2)
    val dl = ArrayList<Boolean>(b - a + 1)
    var d = 0
    var n = 0
    for (i in a..b) {
        val l = lines[i]
        val base = lineStart(lines, i)
        val lo = (from - base).coerceIn(0, l.text.length)
        val hi = (to - base).coerceIn(lo, l.text.length)
        if (hi <= lo) continue
        val body = l.text.substring(lo, hi)
        if (sb.isNotEmpty() && sb[sb.length - 1] !in STOPS) sb.append('，')
        cuts.add(sb.length)
        offs.add(base + lo)
        dl.add(l.isDialog)
        sb.append(body)
        if (l.isDialog) d += body.length else n += body.length
    }
    if (sb.isEmpty()) return null
    cuts.add(sb.length)
    offs.add(to)
    return Block(a, b + 1, sb.toString(), lines[a].voice, lines[a].style, d > n, from, to, cuts, offs, partial = true, dlg = dl)
}

/** 这一行在章内的起点。没填的按上一条的结尾接上。 */
fun lineStart(lines: List<Line>, at: Int): Int {
    val i = at.coerceIn(0, (lines.size - 1).coerceAtLeast(0))
    val l = lines.getOrNull(i) ?: return 0
    if (l.srcStart >= 0) return l.srcStart
    var at0 = 0
    for (k in 0 until i) {
        val p = lines[k]
        at0 = if (p.srcStart >= 0) p.srcStart + p.text.length else at0 + p.text.length
    }
    return at0
}

/** 这一行落在第几块。 */
fun blockAt(blocks: List<Block>, line: Int): Int {
    if (blocks.isEmpty()) return 0
    var lo = 0
    var hi = blocks.size - 1
    while (lo < hi) {
        val m = (lo + hi + 1) / 2
        if (blocks[m].from <= line) lo = m else hi = m - 1
    }
    return lo
}
