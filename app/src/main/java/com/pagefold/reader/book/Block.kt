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
        if (l.isDialog || l.text.length > 12) continue
        if (!LEAD_IN.containsMatchIn(l.text.trim())) continue
        voice[i] = voice[i + 1]
        style[i] = style[i + 1]
    }

    val out = ArrayList<Block>(lines.size / 6 + 4)
    var from = 0
    var chars = 0
    val sb = StringBuilder(BLOCK_CHARS + LEAD_CHARS)

    fun flush(to: Int) {
        if (to <= from) return
        var d = 0
        var n = 0
        for (k in from until to) {
            if (lines[k].isDialog) d += lines[k].text.length else n += lines[k].text.length
        }
        out.add(Block(from, to, sb.toString(), voice[from], style[from], d > n))
        sb.setLength(0)
        chars = 0
        from = to
    }

    for (i in lines.indices) {
        val l = lines[i]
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

    if (headFirst && out.isNotEmpty()) {
        val b0 = out[0]
        if (b0.to - b0.from >= 2) {
            out[0] = blockOf(lines, b0.from, b0.from + 1, b0.voice, b0.style)
            out.add(1, blockOf(lines, b0.from + 1, b0.to, b0.voice, b0.style))
        }
    }
    return out
}

/** 按行区间重拼一块。 */
private fun blockOf(lines: List<Line>, from: Int, to: Int, voice: String, style: String): Block {
    val sb = StringBuilder()
    var d = 0
    var n = 0
    for (i in from until to) {
        val l = lines[i]
        if (sb.isNotEmpty() && sb[sb.length - 1] !in STOPS) sb.append('，')
        sb.append(l.text)
        if (l.isDialog) d += l.text.length else n += l.text.length
    }
    return Block(from, to, sb.toString(), voice, style, d > n)
}

/**
 * 一块从 [head] 行起重拼文字。块的范围不变，只有文字从这一行起。
 *
 * 起播落在章中间时用它。块边界与预缓存那份一致，只有这一块要现合成。
 *
 * @param head 这一块里还算数的第一行，必须落在 [Block.from]..[Block.to] 之内
 * @param lines 行表。起播那一行的文字可能已被截短
 */
fun trimTo(block: Block, lines: List<Line>, head: Int): Block {
    val k0 = head.coerceIn(block.from, (block.to - 1).coerceAtLeast(block.from))
    val sb = StringBuilder(block.text.length)
    var d = 0
    var n = 0
    for (i in k0 until block.to) {
        val l = lines[i]
        if (sb.isNotEmpty() && sb[sb.length - 1] !in STOPS) sb.append('，')
        sb.append(l.text)
        if (l.isDialog) d += l.text.length else n += l.text.length
    }
    return block.copy(from = k0, text = sb.toString(), dialog = d > n)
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
