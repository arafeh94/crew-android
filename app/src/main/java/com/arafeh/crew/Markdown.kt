package com.arafeh.crew

/**
 * The text of a ticket, a comment, a chat or an answer as blocks to draw. It is Crew's own Markup (Crew.Core/Jira/Markup.cs with the cards
 * of Issues/DescriptionBlocks.cs) together with the Markdown that Claude writes. The whole text is read first and its pictures and files
 * are placed inside the blocks. Nothing is loaded, HTML stays the text it is, and only web and mail links can be opened.
 */
sealed interface Block {
    data class Text(val spans: List<Span>, val heading: Int = 0) : Block
    data class Item(val mark: String, val level: Int, val spans: List<Span>, val done: Boolean? = null) : Block
    data class Quote(val blocks: List<Block>) : Block
    data class Code(val text: String) : Block
    data class Table(val rows: List<List<List<Span>>>, val header: Boolean) : Block
    /** [type] is info, note, warning, success or error. */
    data class Panel(val type: String, val blocks: List<Block>) : Block
    data class Expand(val title: String, val blocks: List<Block>) : Block
    /** Pictures and files on lines of their own; [level] is the list they stand in, -1 outside of one. */
    data class Media(val all: List<Attached>, val level: Int = -1) : Block
    data object Line : Block

    // The cards of ":::crew <type>".
    data class Parts(val items: List<Named>) : Block
    data class Steps(val items: List<Named>) : Block
    data class Checklist(val title: String, val items: List<Check>) : Block
    /** [tone] is info, warn, decision or risk. */
    data class Callout(val tone: String, val title: String, val blocks: List<Block>) : Block
    data class Scope(val inside: List<List<Span>>, val outside: List<List<Span>>, val extra: List<List<Span>>) : Block
    data class Files(val items: List<FileLine>) : Block
    data class Api(val items: List<Endpoint>) : Block
    data class Repro(val env: String, val steps: List<List<Span>>, val expected: List<Span>?, val actual: List<Span>?, val extra: List<List<Span>>) : Block
    data class Compare(val leftName: String, val rightName: String, val left: List<List<Span>>, val right: List<List<Span>>, val extra: List<List<Span>>) : Block
    data class Links(val items: List<IssueLine>) : Block
    data class Unknown(val type: String, val blocks: List<Block>) : Block
}
data class Named(val title: List<Span>, val note: List<Span>?)
data class Check(val done: Boolean, val text: List<Span>)
data class FileLine(val repo: String, val path: String, val note: List<Span>?)
data class Endpoint(val method: String, val path: String, val note: List<Span>?)
/** [key] is "" when the line names no issue. */
data class IssueLine(val key: String, val relation: List<Span>)

/** A picture or a file the text has: [pic] is null for a file, and for a picture that isn't there. */
data class Attached(val name: String, val image: Boolean, val pic: Pic? = null)
/** A file of the answer that a name in it opens, at a line or at 0. */
data class FileAt(val ref: String, val line: Int = 0)
data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false, val struck: Boolean = false, val link: String? = null,
    val under: Boolean = false, val person: Boolean = false, val issue: String? = null, val at: Attached? = null, val file: FileAt? = null)

/** What is known around a text: the people it can mention, the projects whose keys are issues, and how an answer writes its files. */
data class Known(val people: Set<String> = emptySet(), val projects: Set<String> = emptySet(), val files: Map<String, FileAt> = emptyMap()) {
    /** Longest names first, so "@Omar Haddad" isn't cut to "@Omar". */
    internal val mention by lazy { people.filter { it.isNotBlank() }.sortedByDescending { it.length }.takeIf { it.isNotEmpty() }?.let { Regex("(?<![\\w@])@(?:" + it.joinToString("|", transform = Regex::escape) + ")(?!\\w)", RegexOption.IGNORE_CASE) } }
    /** Paths standing in the text as they are. */
    internal val paths by lazy { files.keys.filter { it.length > 2 }.sortedByDescending { it.length }.take(400).takeIf { it.isNotEmpty() }?.let { Regex("(?<![\\w/\\\\.-])(?:" + it.joinToString("|", transform = Regex::escape) + ")(?![\\w/\\\\-])") } }
}

/** Where a text is from. In a ticket a single star is only a star; in a description a short line before a list is its heading, as on the PC. */
enum class Source { Answer, Comment, Description }

object Markdown {
    const val MOST = 60_000
    /**
     * [pictures] are the text's own: a mark with a name takes the one of that name, the others are taken in order, and what the text has no
     * place for comes last. [from] says whose rules count beyond the common ones.
     */
    fun parse(text: String, pictures: List<Pic> = emptyList(), known: Known = Known(), from: Source = Source.Answer): List<Block> {
        val clean = clean(text.take(MOST)).replace("\r\n", "\n").replace('\r', '\n').let { if (from == Source.Answer) it else it.replace(wikiPicture, "[image: $1]") }; val r = Reader(clean, pictures, known, from)
        return r.blocks(clean.split('\n'), 0) + (if (r.left.isEmpty()) emptyList() else listOf(Block.Media(r.left.map { Attached(it.name, true, it) })))
    }
    fun spans(text: String, known: Known = Known()) = Reader(text, emptyList(), known, Source.Answer).line(text)
    fun plain(text: String) = spans(text).words()

    /** A text as one line of a list: only its words. */
    fun line(text: String, most: Int = 600): String {
        if (text.isBlank()) return ""
        val whole = closeOpen(text.take(4000).replace(wikiPicture, "[image: $1]").replace(cutToken, "")); val said = StringBuilder()
        fun add(s: String) { if (s.isNotBlank()) { if (said.isNotEmpty()) said.append(' '); said.append(s) } }
        fun add(all: List<Block>) { for (b in all) when (b) {
            is Block.Text -> add(b.spans.words()); is Block.Item -> add(b.spans.words()); is Block.Quote -> add(b.blocks); is Block.Code -> add(b.text); is Block.Table -> b.rows.forEach { r -> add(r.joinToString(", ") { it.words() }) }
            is Block.Panel -> add(b.blocks); is Block.Expand -> { add(b.title); add(b.blocks) }; is Block.Media -> b.all.forEach { add(it.label()) }; Block.Line -> {}
            is Block.Parts -> b.items.forEach { add(it.words()) }; is Block.Steps -> b.items.forEach { add(it.words()) }; is Block.Checklist -> { add(b.title); b.items.forEach { add(it.text.words()) } }
            is Block.Callout -> { add(b.title); add(b.blocks) }; is Block.Scope -> (b.inside + b.outside + b.extra).forEach { add(it.words()) }; is Block.Files -> b.items.forEach { add(it.path) }; is Block.Api -> b.items.forEach { add("${it.method} ${it.path}".trim()) }
            is Block.Repro -> { b.steps.forEach { add(it.words()) }; b.expected?.let { add(it.words()) }; b.actual?.let { add(it.words()) } }; is Block.Compare -> (b.left + b.right + b.extra).forEach { add(it.words()) }
            is Block.Links -> b.items.forEach { add("${it.key} ${it.relation.words()}".trim()) }; is Block.Unknown -> add(b.blocks)
        } }
        add(parse(whole))
        // A preview the PC already made one line of has its block marks in the middle.
        return said.toString().replace(leftover, " ").replace(space, " ").trim().take(most)
    }
    private val space = Regex("\\s+")
    /** A picture in Jira's older marks, as Crew itself saves one: Jira hands it over as it is when it has no such file (yet). */
    private val wikiPicture = Regex("!([^!|\\[\\]\\n]{1,200}\\.(?:png|jpe?g|gif|webp|bmp|svg|heic))\\|[^!\\n]{0,200}!", RegexOption.IGNORE_CASE)
    private val cutToken = Regex("\\[(?:image|file)(?::[^\\]\\n]*)?$")
    private val leftover = Regex("(?<!\\S)(?::::(?:crew(?:\\s+(?:parts|steps|checklist|callout|scope|files|api|repro|compare|links)\\b)?(?:\\s+\\w+=(?:\"[^\"]*\"|\\S+))*|panel\\s+\\w+|expand)?|#{1,6}|[-*+](?:\\s+\\[[ xX]?])?|>)(?=\\s|$)")

    /** Text still being written, its last line's open marks closed: "**Sta" is bold already. */
    fun closeOpen(text: String): String {
        val lines = text.split('\n'); var open = 0; for (l in lines) open = if (open == 0) ticks(l.trim()) else if (closes(l, open)) 0 else open
        if (open > 0) return text
        var l = lines.last().trimEnd()
        if (l.count { it == '`' } % 2 == 1) l = if (l.endsWith('`')) l.dropLast(1).trimEnd() else "$l`"
        val outside = l.replace(Regex("`[^`]*`"), "")
        if (Regex("\\*\\*").findAll(outside).count() % 2 == 1) l = if (l.endsWith("**")) l.dropLast(2).trimEnd() else if (l.endsWith('*')) "$l*" else "$l**"
        else if (outside.endsWith('*') && !outside.endsWith("**") && l.endsWith('*')) l = l.dropLast(1).trimEnd()
        return (lines.dropLast(1) + l).joinToString("\n")
    }

    /** Without what can't be seen or drawn: zero-width characters, byte order marks, object marks, private use. Joiners inside an emoji or a script that needs them stay. */
    fun clean(text: String): String {
        if (text.none(::odd)) return text
        return buildString(text.length) { var i = 0; while (i < text.length) { val c = text[i]
            if (c.isHighSurrogate()) { val low = text.getOrNull(i + 1); if (low != null && low.isLowSurrogate()) { if (c !in '\uDB40'..'\uDBFF' || c == '\uDB40') append(c).append(low); i += 2; continue } }
            else if (!odd(c) || (c == '\u200D' || c == '\u200C') && joins(text.getOrNull(i - 1), text.getOrNull(i + 1), c)) append(c)
            i++ } }
    }
    private fun odd(c: Char) = c < ' ' && c != '\n' && c != '\t' && c != '\r' || c in '\u007F'..'\u009F' || c == '\u00AD' || c in '\u200B'..'\u200D' || c == '\u2028' || c == '\u2029' || c in '\u2060'..'\u2064' || c.isSurrogate() || c in '\uE000'..'\uF8FF' || c == '\uFEFF' || c in '\uFFF9'..'\uFFFD' || c == '\u180E'
    private fun joins(a: Char?, b: Char?, c: Char): Boolean { if (a == null || b == null) return false; val script = { x: Char -> x in '\u0600'..'\u08FF' || x in '\u0900'..'\u0DFF' }
        return script(a) && script(b) || c == '\u200D' && (a.isSurrogate() || a == '\uFE0F' || a in '\u2600'..'\u27BF') && (b.isSurrogate() || b in '\u2600'..'\u27BF') }

    /** A link that may be opened, or null. */
    fun safe(url: String): String? = url.trim().takeIf { u -> u.length <= 2000 && (u.startsWith("https://", true) || u.startsWith("http://", true) || u.startsWith("mailto:", true)) && u.none { it.isWhitespace() || it.isISOControl() } }

    private fun ticks(l: String): Int { val n = l.takeWhile { it == '`' }.length; return if (n >= 3 && '`' !in l.drop(n)) n else 0 }
    private fun closes(l: String, n: Int) = l.trim().let { it.length >= n && it.all { c -> c == '`' } }

    // ---------------- blocks ----------------

    private val heading = Regex("^(#{1,6})\\s+(.+)$")
    private val bullet = Regex("^(\\s*)[-*+\u2022]\\s+(.*)$")
    private val number = Regex("^(\\s*)(\\d{1,9})[.)]\\s+(.*)$")
    private val task = Regex("^\\[([ xX]?)](?!\\()\\s*(.*)$")
    private val crew = Regex("^:::crew(?:\\s+([A-Za-z][\\w-]*)?(.*))?$")
    private val box = Regex("^:::(panel|expand)(?:\\s+(.*))?$")
    private val attribute = Regex("([A-Za-z][\\w-]*)=(?:\"([^\"]*)\"|(\\S+))")
    private val strong = Regex("^\\*\\*[^*\\n]+\\*\\*$")
    private val dash = Regex("\\s+[\u2014\u2013-]\\s+")
    private val method = Regex("^(GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS)\\s+(\\S.*)$", RegexOption.IGNORE_CASE)
    private val key = Regex("^[A-Za-z][A-Za-z0-9]+-\\d+")
    private val keys = Regex("(?<![\\w/-])([A-Z][A-Z0-9_]+)-\\d{1,7}(?![\\w-])")
    private val browse = Regex("^https?://[^/\\s]+/browse/(([A-Z][A-Z0-9_]+)-\\d+)$")
    private val token = Regex("\\[(image|file)(?::\\s*([^\\]\\n]+))?]")
    private val lineBreak = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val boxMark = Regex("(?<!\\S):::(?:panel\\s+\\w+|expand|crew\\s+\\w+)?(?=\\s|$)")
    private val listed = Regex("(?:^|\\s+)-\\s+(?=\\S)")
    private const val HEADING = 48
    private const val DEEP = 6
    private fun rule(l: String): Boolean { val s = l.filterNot(Char::isWhitespace); return s.length >= 3 && s[0] in "-*_" && s.all { it == s[0] } }
    private fun separator(cells: List<String>, least: Int) = cells.all { c -> c.trim(':').let { it.length >= least && it.all { x -> x == '-' } } }

    private class Reader(text: String, pictures: List<Pic>, private val known: Known, private val source: Source) {
        private val all = pictures
        val left = pictures.toMutableList()
        private val named = if (pictures.isEmpty()) emptySet() else token.findAll(text).map { it.groupValues[2].trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        private fun attached(image: Boolean, name: String): Attached {
            if (!image) { val p = all.lastOrNull { name.isNotEmpty() && it.name.equals(name, true) }; if (p != null) left.remove(p); return Attached(name, p != null, p) }
            val p = if (name.isEmpty()) left.find { it.name.lowercase() !in named } else all.lastOrNull { it.name.equals(name, true) }
            if (p != null) left.remove(p); return Attached(name.ifEmpty { p?.name.orEmpty() }, true, p)
        }

        fun blocks(lines: List<String>, deep: Int): List<Block> {
            val out = ArrayList<Block>(); val para = ArrayList<String>(); val short = HashMap<Int, String>(); val indents = ArrayList<Int>(); val counts = HashMap<Int, Int>(); var i = 0
            if (deep > DEEP) return listOf(Block.Text(line(lines.joinToString("\n"))))
            fun flush() { if (para.isNotEmpty()) { if (para.size == 1 && para[0].length < HEADING) short[out.size] = para[0]; paragraph(para, out); para.clear() } }
            fun other() { flush(); indents.clear(); counts.clear() }
            fun level(indent: Int): Int { while (indents.isNotEmpty() && indent < indents.last()) { counts.remove(indents.size - 1); indents.removeAt(indents.lastIndex) }; if (indents.isEmpty() || indent > indents.last() + 1) indents += indent; return indents.size - 1 }
            /** A list item goes on in the lines indented under it. */
            fun more(first: String): String { var said = first; while (i + 1 < lines.size) { val n = lines[i + 1]; val t = n.trim(); if (!n.startsWith("  ") || t.isEmpty() || bullet.matches(n) || number.matches(n) || ticks(t) > 0 || t.startsWith("|") || t.startsWith(":::") || t.startsWith(">")) break; said += "\n$t"; i++ }; return said }
            while (i < lines.size && out.size < 4000) {
                val l = lines[i]; val t = l.trim(); val fence = ticks(t); val opens = if (t.startsWith(":::")) crew.find(t) else null; val boxes = if (t.startsWith(":::")) box.find(t) else null
                when {
                    fence > 0 || t.startsWith("~~~") -> { flush(); val inset = l.length - l.trimStart().length; val code = ArrayList<String>(); i++
                        while (i < lines.size && !(if (fence > 0) closes(lines[i], fence) else lines[i].trim() == "~~~")) { val c = lines[i++]; code += c.drop(minOf(inset, c.length - c.trimStart().length)) }
                        out += Block.Code(code.joinToString("\n").trimEnd()) }
                    opens != null -> { other(); val body = ArrayList<String>(); i++; while (i < lines.size && lines[i].trim() != ":::") body += lines[i++]; out += card(opens.groupValues[1].lowercase(), opens.groupValues[2], body, deep) }
                    boxes != null -> { other(); val body = ArrayList<String>(); var depth = 1; i++
                        while (i < lines.size) { val x = lines[i].trim(); if (x.startsWith(":::")) { if (x == ":::") { if (--depth == 0) break } else if (box.matches(x) || crew.matches(x)) depth++ }; body += lines[i++] }
                        val arg = boxes.groupValues[2].trim(); val inner = blocks(body, deep + 1)
                        out += if (boxes.groupValues[1] == "panel") Block.Panel(arg.lowercase().takeIf { it in listOf("info", "note", "warning", "success", "error") } ?: "info", inner) else Block.Expand(line(arg).words(), inner) }
                    // The end of a block that never began.
                    t == ":::" -> other()
                    t.isEmpty() -> { flush(); counts.clear() }
                    heading.matches(t) -> { other(); val (h, s) = heading.find(t)!!.destructured; out += Block.Text(line(s.trimEnd('#', ' ').ifEmpty { s }), h.length) }
                    rule(t) -> { other(); out += Block.Line }
                    t.startsWith(">") -> { other(); val q = ArrayList<String>(); while (i < lines.size && lines[i].trimStart().startsWith(">")) q += lines[i++].trimStart().drop(1).removePrefix(" "); i--; out += Block.Quote(blocks(q, deep + 1)) }
                    t.startsWith("|") && t.length > 1 -> { other(); val rows = ArrayList<List<String>>(); var header = false
                        while (i < lines.size && lines[i].trim().let { it.startsWith("|") && it.length > 1 }) { val c = cells(lines[i++].trim()); if (rows.size == 1 && !header && separator(c, 1)) header = true else if (!separator(c, 3)) rows += c }
                        i--; if (rows.isNotEmpty()) out += Block.Table(rows.map { r -> r.map { line(cell(it)) } }, header) }
                    bullet.matches(l) -> { flush(); val (space, s) = bullet.find(l)!!.destructured; val at = level(space.replace("\t", "    ").length); counts.remove(at); val done = task.find(s); item(out, "\u2022", at, more(done?.groupValues?.get(2) ?: s), done?.let { it.groupValues[1].isNotBlank() }) }
                    number.matches(l) -> { flush(); val (space, n, s) = number.find(l)!!.destructured; val at = level(space.replace("\t", "    ").length); val k = counts[at]?.plus(1) ?: n.toInt(); counts[at] = k; item(out, "$k.", at, more(s), null) }
                    else -> { if (para.isEmpty()) { indents.clear(); counts.clear() }; para += t }
                }
                i++
            }
            flush()
            // Everything after what is drawn at most, as plain words: never lost without a trace.
            if (i < lines.size) out += Block.Text(line(lines.subList(i, lines.size).joinToString("\n")))
            if (source == Source.Description && deep == 0) { for ((k, raw) in short) { val b = out.getOrNull(k) as? Block.Text ?: continue; if (b.heading == 0 && (out.getOrNull(k + 1) is Block.Item && raw.last() !in ".:;,!?\u2026" || strong.matches(raw))) out[k] = Block.Text(b.spans.map { it.copy(bold = false) }, 3) }; return checks(out) }
            return out
        }
        /** The checklists of a description are cards, as on the PC. */
        private fun checks(all: List<Block>): List<Block> { val out = ArrayList<Block>(); var i = 0
            while (i < all.size) { var e = i; while (e < all.size && all[e].let { it is Block.Item && it.done != null && it.level == 0 }) e++
                if (e > i) { out += Block.Checklist("", all.subList(i, e).map { it as Block.Item; Check(it.done == true, it.spans) }); i = e } else out += all[i++] }
            return out }
        private fun item(out: ArrayList<Block>, mark: String, level: Int, text: String, done: Boolean?) {
            val s = line(text); val (pics, words) = s.partition { it.at?.pic != null }
            if (words.words().isNotBlank() || words.any { it.at != null } || pics.isNotEmpty()) out += Block.Item(mark, level, words.tidy(), done)
            if (pics.isNotEmpty()) out += Block.Media(pics.map { it.at!! }, level)
        }
        /** Its lines, with the pictures where they stand; a line of nothing but files and pictures becomes a row of them. */
        private fun paragraph(lines: List<String>, out: ArrayList<Block>) {
            val said = ArrayList<Span>(); fun flush() { val t = said.tidy(); if (t.words().isNotBlank() || t.any { it.at != null }) out += Block.Text(t); said.clear() }
            fun put(a: Attached) { flush(); val last = out.lastOrNull(); if (last is Block.Media && last.level < 0) out[out.lastIndex] = Block.Media(last.all + a) else out += Block.Media(listOf(a)) }
            for (l in lines) { val s = line(l); val alone = s.any { it.at != null } && s.all { it.at != null || it.text.isBlank() }
                if (said.isNotEmpty()) said += Span("\n")
                for (x in s) if (x.at != null && (alone || x.at.pic != null)) put(x.at) else if (!alone) said += x }
            flush()
        }
        private fun List<Span>.tidy(): List<Span> { var a = 0; var b = size; while (a < b && this[a].at == null && this[a].text.isBlank()) a++; while (b > a && this[b - 1].at == null && this[b - 1].text.isBlank()) b--
            return subList(a, b).mapIndexed { i, s -> if (s.at != null) s else { var t = s.text; if (i == 0) t = t.trimStart(); if (i == b - a - 1) t = t.trimEnd(); if (t == s.text) s else s.copy(text = t) } } }
        private fun cells(row: String): List<String> { val inner = row.removePrefix("|").let { if (it.endsWith("|") && !it.endsWith("\\|")) it.dropLast(1) else it }; val out = ArrayList<String>(); val c = StringBuilder(); var i = 0
            while (i < inner.length) { if (inner[i] == '\\' && inner.getOrNull(i + 1) == '|') { c.append('|'); i++ } else if (inner[i] == '|') { out += c.toString().trim(); c.clear() } else c.append(inner[i]); i++ }
            out += c.toString().trim(); return out }

        /** What stood in blocks of its own comes on one line in a cell. */
        private fun cell(s: String): String { val t = s.replace(boxMark, " ").trim().replace(lineBreak, "\n"); return if (!t.startsWith("- ")) t else listed.split(t).filter { it.isNotBlank() }.joinToString("\n") { x -> val m = task.find(x); if (m != null && m.groupValues[1].isNotBlank()) "\u2713 " + m.groupValues[2] else "\u2022 " + (m?.groupValues?.get(2) ?: x) } }

        // ---------------- cards ----------------

        private fun bare(l: String) = (bullet.find(l)?.groupValues?.get(2) ?: number.find(l)?.groupValues?.get(3) ?: l).trim()
        private fun split(l: String): Pair<String, String?> { val m = dash.find(l) ?: return l.trim() to null; return l.substring(0, m.range.first).trim() to l.substring(m.range.last + 1).trim().ifEmpty { null } }
        private fun after(l: String, word: String) = if (l.length > word.length && l.startsWith(word, true) && l[word.length] == ':') l.substring(word.length + 1).trim() else null
        private fun plain(s: String) = line(s).words()
        private fun card(type: String, attrs: String, body: List<String>, deep: Int): Block {
            val a = attribute.findAll(attrs.replace('\u201C', '"').replace('\u201D', '"')).associate { it.groupValues[1].lowercase() to it.groupValues[2].ifEmpty { it.groupValues[3] }.trim() }
            val lines = body.map { it.trim() }.filter { it.isNotEmpty() }; fun named(l: String) = split(bare(l)).let { (t, n) -> Named(line(t), n?.let(::line)) }
            return when (type) {
                "parts" -> Block.Parts(lines.map(::named)); "steps" -> Block.Steps(lines.map(::named))
                "checklist" -> Block.Checklist(a["title"].orEmpty().ifEmpty { "Checklist" }, lines.map { l -> val s = bare(l); val box = if (s != l) task.find(s) else null; Check(box?.groupValues?.get(1)?.isNotBlank() == true, line(box?.groupValues?.get(2) ?: s)) })
                "callout" -> Block.Callout(when (a["tone"]?.lowercase()) { "warn", "warning" -> "warn"; "decision" -> "decision"; "risk" -> "risk"; else -> "info" }, a["title"].orEmpty(), blocks(body, deep + 1))
                "scope" -> { val inside = ArrayList<List<Span>>(); val outside = ArrayList<List<Span>>(); val extra = ArrayList<List<Span>>(); for (l in lines.map(::bare)) { val x = after(l, "in"); val y = after(l, "out"); if (x != null) inside += line(x) else if (y != null) outside += line(y) else extra += line(l) }; Block.Scope(inside, outside, extra) }
                "files" -> Block.Files(lines.map { l -> val (t, n) = split(bare(l)); val p = plain(t); val c = p.indexOf(':'); if (c > 1 && p.substring(0, c).none { it in "/\\ " }) FileLine(p.substring(0, c), p.substring(c + 1).trim(), n?.let(::line)) else FileLine("", p, n?.let(::line)) })
                "api" -> Block.Api(lines.map { l -> val (t, n) = split(bare(l)); val p = plain(t); val m = method.find(p); if (m != null) Endpoint(m.groupValues[1].uppercase(), m.groupValues[2].trim(), n?.let(::line)) else Endpoint("", p, n?.let(::line)) })
                "repro" -> { val steps = ArrayList<List<Span>>(); val extra = ArrayList<List<Span>>(); var expected: List<Span>? = null; var actual: List<Span>? = null
                    for (l in lines) { val s = bare(l); val e = after(s, "expected"); val x = after(s, "actual"); if (e != null) expected = line(e) else if (x != null) actual = line(x) else if (s != l) steps += line(s) else extra += line(l) }; Block.Repro(a["env"].orEmpty(), steps, expected, actual, extra) }
                "compare" -> { val left = ArrayList<List<Span>>(); val right = ArrayList<List<Span>>(); val extra = ArrayList<List<Span>>(); for (l in lines.map(::bare)) { val x = after(l, "left"); val y = after(l, "right"); if (x != null) left += line(x) else if (y != null) right += line(y) else extra += line(l) }
                    Block.Compare(a["left"].orEmpty().ifEmpty { "Before" }, a["right"].orEmpty().ifEmpty { "After" }, left, right, extra) }
                "links" -> Block.Links(lines.map { l -> val (t, n) = split(bare(l)); val s = line(t); val web = s.firstOrNull { it.issue != null }?.issue; val p = s.words(); val k = key.find(p)?.value
                    if (k != null) IssueLine(k.uppercase(), n?.let(::line) ?: listOf(Span(p.drop(k.length).trim())).filter { it.text.isNotEmpty() }) else if (web != null) IssueLine(web, n?.let(::line).orEmpty()) else IssueLine("", line(bare(l))) })
                else -> Block.Unknown(type, blocks(body, deep + 1))
            }
        }

        // ---------------- marks inside a line ----------------

        /** The marks never reach over the end of a line. */
        fun line(text: String): List<Span> { val out = ArrayList<Span>(); text.split('\n').forEachIndexed { i, l -> if (i > 0) out += Span("\n"); out += marks(l, Span(""), 0).flatMap(::linked) }; return out }

        /** Read by hand, one look per mark and never far ahead, so that no text can make it slow or run out of stack. */
        private fun marks(text: String, under: Span, deep: Int): List<Span> {
            if (deep > 6) return listOf(under.copy(text = text))
            val out = ArrayList<Span>(); var from = 0; var i = 0; var codeEnds = true; val gone = HashSet<Int>()
            fun say(end: Int) { if (end > from) out += under.copy(text = text.substring(from, end)) }
            fun into(start: Int, a: Int, b: Int, next: Int, s: Span) { say(start); out += marks(text.substring(a, b), s, deep + 1); i = next; from = next }
            /** Where [n] of [c] end what began at [at], or -1. */
            fun end(c: Char, n: Int, at: Int): Int {
                if (c.code * 4 + n in gone) return -1; var e = at; var seen = false
                while (true) {
                    e = text.indexOf(c, e); if (e < 0) { if (!seen) gone += c.code * 4 + n; return -1 }; if (e > at + FAR) return -1
                    val l = run(text, e); val before = text.getOrNull(e - 1); val next = text.getOrNull(e + l); seen = true
                    if (e > at) when {
                        n == 3 && l >= 3 -> return e
                        n == 2 && l >= 2 && (if (c == '+') before?.isWhitespace() == false && next != '+' && next?.isLetterOrDigit() != true else before?.isWhitespace() == false || !text[at].isWhitespace()) -> return if (l == 3) e + 1 else e
                        n == 1 && (l == 1 || l == 3 && c == '*') && before?.isWhitespace() == false && next?.isLetterOrDigit() != true -> return e + l - 1
                    }
                    e += l
                }
            }
            while (i < text.length) {
                val c = text[i]; val before = text.getOrNull(i - 1); val word = before != null && (before.isLetterOrDigit() || before == '_')
                when (c) {
                    '`' -> { val n = run(text, i); val e = if (!codeEnds) -1 else text.indexOf("`".repeat(n), i + n).let { var z = it; while (z >= 0 && run(text, z) != n) z = text.indexOf("`".repeat(n), z + run(text, z)); z }
                        if (e < 0) { if (n == 1) codeEnds = false; i += n } else { say(i); out += under.copy(text = text.substring(i + n, e).trim(), code = true); i = e + n; from = i } }
                    '*' -> { val n = run(text, i); val after = text.getOrNull(i + n)
                        if (n > 3 || after == null) i += n
                        else { val three = if (n == 3) end(c, 3, i + 3) else -1; val two = if (three < 0 && n >= 2) end(c, 2, i + 2) else -1; val one = if (n == 1 && source == Source.Answer && !after.isWhitespace() && !word) end(c, 1, i + 1) else -1
                            when { three >= 0 -> into(i, i + 3, three, three + 3, under.copy(bold = true, italic = true)); two >= 0 -> into(i, i + 2, two, two + 2, under.copy(bold = true)); one >= 0 -> into(i, i + 1, one, one + 1, under.copy(italic = true)); else -> i += n } } }
                    '_' -> { val n = run(text, i); val e = if (n != 1 || word || text.getOrNull(i + 1)?.isWhitespace() != false) -1 else end(c, 1, i + 1); if (e < 0) i += n else into(i, i + 1, e, e + 1, under.copy(italic = true)) }
                    '~' -> { val n = run(text, i); val e = if (n != 2 || i + 2 >= text.length) -1 else end(c, 2, i + 2); if (e < 0) i += n else into(i, i + 2, e, e + 2, under.copy(struck = true)) }
                    '+' -> { val n = run(text, i); val e = if (n != 2 || word || text.getOrNull(i + 2)?.isWhitespace() != false) -1 else end(c, 2, i + 2); if (e < 0) i += n else into(i, i + 2, e, e + 2, under.copy(under = true)) }
                    '[', '!' -> { val open = if (c == '!') i + 1 else i; val t = if (c == '[') token.matchAt(text, i) else null
                        if (t != null) { say(i); out += attached(t.groupValues[1] == "image", t.groupValues[2].trim()).let { under.copy(text = it.label(), at = it) }; i = t.range.last + 1; from = i }
                        else { val e = if (text.getOrNull(open) == '[') match(text, open, '[', ']', 600) else -1; val z = if (e > 0 && text.getOrNull(e + 1) == '(') match(text, e + 1, '(', ')', 2200) else -1
                            if (z < 0) i++ else { say(i); val url = text.substring(e + 2, z).trim().let { u -> u.substringBefore(" \"") }.trim('<', '>'); val name = text.substring(open + 1, e).trim().ifEmpty { url }; val file = known.files[url]
                                out += if (under.link != null) listOf(under.copy(text = name)) else marks(name, under.copy(link = if (file == null) safe(url) else null, file = file), deep + 1); i = z + 1; from = i } } }
                    ':' -> { val e = shortName(text, i); val s = if (e < 0) null else Emoji.of(text.substring(i + 1, e)); if (s == null) i++ else { say(i); out += under.copy(text = s); i = e + 1; from = i } }
                    '<', 'h' -> { val at = if (c == '<') i + 1 else i
                        if (under.link != null || c == 'h' && before?.isLetterOrDigit() == true || !text.startsWith("https://", at) && !text.startsWith("http://", at)) i++
                        else { var e = at; var deepest = 0; while (e < text.length && e - at < 2000 && !text[e].isWhitespace() && text[e] !in "<>\"]*`|") { if (text[e] == '(') deepest++ else if (text[e] == ')' && deepest-- == 0) break; e++ }
                            while (text[e - 1] in ".,;:!?'") e--; val url = text.substring(at, e); say(i); out += under.copy(text = url, link = safe(url)); i = if (c == '<' && text.getOrNull(e) == '>') e + 1 else e; from = i } }
                    else -> i++
                }
            }
            say(text.length); return out
        }

        /** The people, issues and files that a piece of text names. */
        private fun linked(s: Span): List<Span> {
            if (s.at != null || s.file != null) return listOf(s)
            if (s.link != null) { val m = browse.find(s.link); return listOf(if (m == null || m.groupValues[2] !in known.projects) s else s.copy(text = if (s.text == s.link) m.groupValues[1] else s.text, issue = m.groupValues[1])) }
            if (s.code) return listOf(known.files[s.text]?.let { s.copy(file = it) } ?: s)
            return cut(listOf(s), if ('@' in s.text) known.mention else null) { p, _ -> p.copy(person = true) }.let { all -> cut(all, known.paths) { p, m -> p.copy(file = known.files[m.value]) } }
                .let { all -> cut(all, if (known.projects.isEmpty() || '-' !in s.text) null else keys) { p, m -> if (m.groupValues[1] in known.projects) p.copy(issue = m.value) else null } }
        }
        private fun cut(all: List<Span>, by: Regex?, make: (Span, MatchResult) -> Span?): List<Span> = if (by == null) all else all.flatMap { s -> if (s.person || s.file != null || s.issue != null) return@flatMap listOf(s)
            val out = ArrayList<Span>(); var from = 0; for (m in by.findAll(s.text)) { val made = make(s.copy(text = m.value), m) ?: continue; if (m.range.first > from) out += s.copy(text = s.text.substring(from, m.range.first)); out += made; from = m.range.last + 1 }
            if (from == 0) listOf(s) else { if (from < s.text.length) out += s.copy(text = s.text.substring(from)); out } }
    }

    private const val FAR = 4000
    private fun run(s: String, at: Int): Int { var e = at; while (e < s.length && s[e] == s[at]) e++; return e - at }
    /** Where the bracket that opens at [at] closes, or -1. */
    private fun match(s: String, at: Int, open: Char, close: Char, far: Int): Int { var d = 0; for (e in at until minOf(s.length, at + far)) { if (s[e] == open) d++ else if (s[e] == close && --d == 0) return e }; return -1 }
    private fun shortName(s: String, at: Int): Int { for (e in at + 1 until minOf(s.length, at + 44)) { val c = s[e]; if (c == ':') return if (e > at + 1) e else -1; if (c !in 'a'..'z' && c !in '0'..'9' && c != '_' && c != '-' && c != '+') return -1 }; return -1 }
}
fun List<Span>.words() = joinToString("") { it.text }
private fun Named.words() = title.words() + (note?.let { ": " + it.words() } ?: "")
fun Attached.label() = name.ifEmpty { if (image) "Picture" else "File" }

/** Emoji that Jira hands over by name. */
internal object Emoji {
    private val names = HashMap<String, String>().apply { ("check_mark white_check_mark ballot_box_with_check=\u2705;heavy_check_mark=\u2714\uFE0F;cross_mark x=\u274C;negative_squared_cross_mark=\u274E;question=\u2753;exclamation=\u2757;warning=\u26A0\uFE0F;info information_source=\u2139\uFE0F;plus=\u2795;minus=\u2796;" +
        "thumbsup thumbs_up +1 yes=\uD83D\uDC4D;thumbsdown thumbs_down -1 no=\uD83D\uDC4E;ok_hand=\uD83D\uDC4C;clap=\uD83D\uDC4F;pray=\uD83D\uDE4F;wave=\uD83D\uDC4B;muscle=\uD83D\uDCAA;raised_hands=\uD83D\uDE4C;point_right=\uD83D\uDC49;point_left=\uD83D\uDC48;point_up=\u261D\uFE0F;point_down=\uD83D\uDC47;eyes=\uD83D\uDC40;" +
        "smile smiley grinning=\uD83D\uDE04;slight_smile slightly_smiling_face blush=\uD83D\uDE42;grin=\uD83D\uDE01;joy laughing=\uD83D\uDE02;wink=\uD83D\uDE09;sad slight_frown disappointed frowning=\uD83D\uDE41;cry=\uD83D\uDE22;sob=\uD83D\uDE2D;thinking thinking_face=\uD83E\uDD14;heart_eyes=\uD83D\uDE0D;tongue stuck_out_tongue=\uD83D\uDE1B;sunglasses=\uD83D\uDE0E;sweat_smile=\uD83D\uDE05;scream=\uD83D\uDE31;rage angry=\uD83D\uDE20;neutral_face=\uD83D\uDE10;" +
        "heart=\u2764\uFE0F;broken_heart=\uD83D\uDC94;star yellow_star=\u2B50;star2=\uD83C\uDF1F;sparkles=\u2728;fire=\uD83D\uDD25;tada party=\uD83C\uDF89;rocket=\uD83D\uDE80;bulb light_bulb=\uD83D\uDCA1;bug=\uD83D\uDC1B;zap=\u26A1;boom=\uD83D\uDCA5;100=\uD83D\uDCAF;" +
        "red_circle=\uD83D\uDD34;orange_circle=\uD83D\uDFE0;yellow_circle=\uD83D\uDFE1;green_circle=\uD83D\uDFE2;blue_circle large_blue_circle=\uD83D\uDD35;white_circle=\u26AA;black_circle=\u26AB;red_star=\u2B50;green_star=\u2B50;blue_star=\u2B50;flag_on flag triangular_flag_on_post=\uD83D\uDEA9;flag_off white_flag=\uD83C\uDFF3\uFE0F;checkered_flag=\uD83C\uDFC1;" +
        "stop octagonal_sign=\uD83D\uDED1;no_entry=\u26D4;no_entry_sign=\uD83D\uDEAB;construction=\uD83D\uDEA7;rotating_light=\uD83D\uDEA8;hourglass hourglass_flowing_sand=\u23F3;alarm_clock=\u23F0;stopwatch=\u23F1\uFE0F;calendar date=\uD83D\uDCC5;" +
        "pushpin=\uD83D\uDCCC;paperclip=\uD83D\uDCCE;link=\uD83D\uDD17;memo pencil notepad_spiral=\uD83D\uDCDD;pencil2=\u270F\uFE0F;clipboard=\uD83D\uDCCB;page_facing_up=\uD83D\uDCC4;books=\uD83D\uDCDA;book=\uD83D\uDCD6;file_folder=\uD83D\uDCC1;package=\uD83D\uDCE6;mag=\uD83D\uDD0D;lock=\uD83D\uDD12;unlock=\uD83D\uDD13;key=\uD83D\uDD11;gear=\u2699\uFE0F;wrench=\uD83D\uDD27;hammer=\uD83D\uDD28;bell=\uD83D\uDD14;email envelope=\u2709\uFE0F;speech_balloon=\uD83D\uDCAC;phone telephone=\u260E\uFE0F;iphone=\uD83D\uDCF1;computer=\uD83D\uDCBB;camera=\uD83D\uDCF7;art=\uD83C\uDFA8;trophy=\uD83C\uDFC6;dart=\uD83C\uDFAF;coffee=\u2615;" +
        "chart_with_upwards_trend=\uD83D\uDCC8;chart_with_downwards_trend=\uD83D\uDCC9;bar_chart=\uD83D\uDCCA;arrow_right=\u27A1\uFE0F;arrow_left=\u2B05\uFE0F;arrow_up=\u2B06\uFE0F;arrow_down=\u2B07\uFE0F;recycle=\u267B\uFE0F;repeat=\uD83D\uDD01;arrows_counterclockwise=\uD83D\uDD04;one=1\uFE0F\u20E3;two=2\uFE0F\u20E3;three=3\uFE0F\u20E3;four=4\uFE0F\u20E3;five=5\uFE0F\u20E3")
        .split(';').forEach { e -> val (n, c) = e.split('=', limit = 2); n.split(' ').forEach { put(it, c) } } }
    fun of(name: String) = names[name]
}
