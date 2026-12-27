package com.arafeh.crew

/** A small and safe part of Markdown. Nothing is loaded, HTML stays the text it is, and only web and mail links can be opened. */
sealed interface Block {
    data class Text(val spans: List<Span>, val heading: Int = 0) : Block
    data class Item(val mark: String, val level: Int, val spans: List<Span>, val done: Boolean? = null) : Block
    data class Quote(val spans: List<Span>) : Block
    data class Code(val text: String) : Block
    data object Line : Block
}
data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false, val struck: Boolean = false, val link: String? = null)

object Markdown {
    private val heading = Regex("^(#{1,6})\\s+(.*?)\\s*#*$")
    private val item = Regex("^(\\s*)([-*+]|\\d{1,4}[.)])\\s+(.*)$")
    private val task = Regex("^\\[([ xX])]\\s+(.*)$")
    private val rule = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
    private val fence = Regex("^\\s*(```+|~~~+).*$")

    fun parse(text: String, most: Int = 60_000): List<Block> {
        val out = ArrayList<Block>(); val para = StringBuilder(); val lines = text.take(most).replace("\r\n", "\n").split('\n'); var i = 0
        fun flush() { if (para.isNotBlank()) out += Block.Text(spans(para.toString().trim())); para.clear() }
        while (i < lines.size && out.size < 2000) {
            val l = lines[i]
            when {
                fence.matches(l) -> { flush(); val end = l.trim().takeWhile { it == '`' || it == '~' }; val code = StringBuilder(); i++
                    while (i < lines.size && !lines[i].trim().let { it.startsWith(end) && it.trim('`', '~').isEmpty() }) code.append(lines[i++]).append('\n')
                    out += Block.Code(code.toString().trimEnd('\n')) }
                l.isBlank() -> flush()
                rule.matches(l) -> { flush(); out += Block.Line }
                heading.matches(l) -> { flush(); val (h, t) = heading.find(l)!!.destructured; out += Block.Text(spans(t), h.length) }
                l.trimStart().startsWith("|") && l.trimEnd().endsWith("|") && i + 1 < lines.size && lines[i + 1].trim().startsWith("|") -> { flush(); val rows = ArrayList<List<String>>()
                    while (i < lines.size && lines[i].trimStart().startsWith("|")) { val cells = lines[i].trim().trim('|').split('|').map { it.trim() }; if (!cells.all { c -> c.isNotEmpty() && c.all { it == '-' || it == ':' } }) rows += cells; i++ }
                    i--; out += Block.Code(table(rows)) }
                item.matches(l) -> { flush(); val (space, mark, t) = item.find(l)!!.destructured; var said = t; while (i + 1 < lines.size && lines[i + 1].startsWith("  ") && lines[i + 1].isNotBlank() && !item.matches(lines[i + 1]) && !fence.matches(lines[i + 1])) said += " " + lines[++i].trim()
                    val box = task.find(said); out += Block.Item(if (mark[0].isDigit()) mark.dropLast(1) + "." else "\u2022", (space.replace("\t", "  ").length / 2).coerceAtMost(4), spans(box?.groupValues?.get(2) ?: said), box?.let { it.groupValues[1] != " " }) }
                l.trimStart().startsWith(">") -> { flush(); val q = StringBuilder(l.trimStart().drop(1).trim()); while (i + 1 < lines.size && lines[i + 1].trimStart().startsWith(">")) q.append('\n').append(lines[++i].trimStart().drop(1).trim()); out += Block.Quote(spans(q.toString())) }
                else -> { if (para.isNotEmpty()) para.append('\n'); para.append(l.trimEnd()) }
            }
            i++
        }
        flush(); return out
    }
    private fun table(rows: List<List<String>>): String {
        val wide = IntArray(rows.maxOfOrNull { it.size } ?: 0) { c -> rows.maxOf { it.getOrNull(c)?.length ?: 0 }.coerceAtMost(40) }
        return rows.joinToString("\n") { r -> r.mapIndexed { c, v -> plain(v).padEnd(wide[c]) }.joinToString("  ").trimEnd() }
    }

    private val token = Regex("(`+)(.+?)\\1|\\*\\*(?=\\S)(.+?)\\*\\*|__(?=\\S)(.+?)__|~~(.+?)~~|(?<![*\\w])\\*(?=[^\\s*])([^*\\n]+?)\\*(?![*\\w])|(?<!\\w)_(?=[^\\s_])([^_\\n]+?)_(?!\\w)|!?\\[([^\\]\\n]{0,500})]\\(<?([^)\\s>]{1,2000})>?[^)\\n]{0,200}\\)|(https?://[^\\s<>\"')\\]]{3,2000})", RegexOption.DOT_MATCHES_ALL)

    fun spans(text: String, under: Span = Span(""), deep: Int = 0): List<Span> {
        if (deep > 4) return listOf(under.copy(text = text))
        val out = ArrayList<Span>(); var at = 0
        for (m in token.findAll(text)) {
            if (m.range.first < at) continue
            if (m.range.first > at) out += under.copy(text = text.substring(at, m.range.first))
            val g = m.groupValues; at = m.range.last + 1
            when {
                g[1].isNotEmpty() -> out += under.copy(text = g[2].trim().ifEmpty { g[2] }, code = true)
                g[3].isNotEmpty() || g[4].isNotEmpty() -> out += spans(g[3] + g[4], under.copy(bold = true), deep + 1)
                g[5].isNotEmpty() -> out += spans(g[5], under.copy(struck = true), deep + 1)
                g[6].isNotEmpty() || g[7].isNotEmpty() -> out += spans(g[6] + g[7], under.copy(italic = true), deep + 1)
                g[9].isNotEmpty() -> out += safe(g[9]).let { url -> if (under.link != null) listOf(under.copy(text = g[8])) else spans(g[8].ifEmpty { g[9] }, under.copy(link = url), deep + 1) }
                else -> { val url = g[10].trimEnd('.', ',', ';', ':', '!', '?'); at -= g[10].length - url.length; out += under.copy(text = url, link = under.link ?: safe(url)) }
            }
        }
        if (at < text.length) out += under.copy(text = text.substring(at))
        return out
    }
    fun plain(text: String) = spans(text).joinToString("") { it.text }

    /** A link that may be opened, or null. */
    fun safe(url: String): String? = url.trim().takeIf { u -> u.length <= 2000 && (u.startsWith("https://", true) || u.startsWith("http://", true) || u.startsWith("mailto:", true)) && u.none { it.isWhitespace() || it.isISOControl() } }
}
