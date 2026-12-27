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
    private val heading = Regex("^(#{1,6})\\s+(.*)$")
    private val item = Regex("^(\\s*)([-*+]|\\d{1,4}[.)])\\s+(.*)$")
    private val task = Regex("^\\[([ xX])]\\s+(.*)$")
    private fun rule(l: String): Boolean { val s = l.filterNot(Char::isWhitespace); return s.length >= 3 && s[0] in "-*_" && s.all { it == s[0] } }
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
                rule(l) -> { flush(); out += Block.Line }
                heading.matches(l) -> { flush(); val (h, t) = heading.find(l)!!.destructured; out += Block.Text(spans(t.trimEnd('#', ' ')), h.length) }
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

    /** Marks inside a line. Read by hand, one look per mark and never far ahead, so that no text can make it slow or run out of stack. */
    fun spans(text: String, under: Span = Span(""), deep: Int = 0): List<Span> {
        if (deep > 4) return listOf(under.copy(text = text))
        val out = ArrayList<Span>(); var from = 0; var i = 0; val hopeless = HashSet<String>()
        fun say(end: Int) { if (end > from) out += under.copy(text = text.substring(from, end)) }
        /** Where [mark] ends what began, or -1. */
        fun end(mark: String, at: Int): Int {
            if (mark in hopeless) return -1
            var e = text.indexOf(mark, at); if (e < 0) { hopeless += mark; return -1 }
            while (e in 0..at + FAR) {
                val next = text.getOrNull(e + mark.length)
                if (e > at && !text[e - 1].isWhitespace() && (mark.length > 1 || next != mark[0] && text[e - 1] != mark[0] && next?.isLetterOrDigit() != true)) return e
                e = text.indexOf(mark, e + 1)
            }
            return -1
        }
        while (i < text.length) {
            val c = text[i]; var next = i + 1; val before = text.getOrNull(i - 1)
            when {
                c == '`' -> { val n = run(text, i); val mark = "`".repeat(minOf(n, 4)); val e = if (n > 4 || mark in hopeless) -1 else text.indexOf(mark, i + n)
                    if (e < 0) { hopeless += mark; next = i + n } else { say(i); out += under.copy(text = text.substring(i + n, e).trim(), code = true); next = e + n; from = next } }
                c == '*' || c == '_' || c == '~' -> { val n = run(text, i); val mark = c.toString().repeat(if (n >= 2) 2 else 1); val at = i + mark.length
                    val e = if (n > 3 || c == '~' && n != 2 || text.getOrNull(at)?.isWhitespace() != false || c != '~' && before?.isLetterOrDigit() == true) -1 else end(mark, at)
                    if (e < 0) next = i + n else { say(i); out += spans(text.substring(at, e), if (c == '~') under.copy(struck = true) else if (mark.length == 2) under.copy(bold = true) else under.copy(italic = true), deep + 1); next = e + mark.length; from = next } }
                c == '[' || c == '!' && text.getOrNull(i + 1) == '[' -> { val open = if (c == '!') i + 2 else i + 1; val e = text.indexOf(']', open).takeIf { it in open..open + 500 && text.getOrNull(it + 1) == '(' } ?: -1; val z = if (e < 0) -1 else text.indexOf(')', e + 2).takeIf { it in 0..e + 2200 } ?: -1
                    if (z < 0) { if ("]" !in hopeless && text.indexOf(']', open) < 0) hopeless += "]"; if ("]" in hopeless) next = text.indexOfFirstFrom(i + 1) } else { say(i); val url = text.substring(e + 2, z).trim().substringBefore(' ').trim('<', '>'); val name = text.substring(open, e).ifEmpty { url }
                        out += if (under.link != null) listOf(under.copy(text = name)) else spans(name, under.copy(link = safe(url)), deep + 1); next = z + 1; from = next } }
                c == 'h' && before?.isLetterOrDigit() != true && under.link == null && (text.startsWith("https://", i) || text.startsWith("http://", i)) -> { var e = i; while (e < text.length && e - i < 2000 && !text[e].isWhitespace() && text[e] !in "<>\"')]") e++
                    while (text[e - 1] in ".,;:!?") e--; val url = text.substring(i, e); say(i); out += under.copy(text = url, link = safe(url)); next = e; from = e }
            }
            i = next
        }
        say(text.length); return out
    }
    private const val FAR = 4000
    private fun run(s: String, at: Int): Int { var e = at; while (e < s.length && s[e] == s[at]) e++; return e - at }
    /** The next character that isn't a bracket. */
    private fun String.indexOfFirstFrom(at: Int): Int { var e = at; while (e < length && this[e] == '[') e++; return e }
    fun plain(text: String) = spans(text).joinToString("") { it.text }

    /** A link that may be opened, or null. */
    fun safe(url: String): String? = url.trim().takeIf { u -> u.length <= 2000 && (u.startsWith("https://", true) || u.startsWith("http://", true) || u.startsWith("mailto:", true)) && u.none { it.isWhitespace() || it.isISOControl() } }
}
