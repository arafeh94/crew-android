package com.arafeh.crew

import androidx.collection.LruCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** One row of a chat with Claude. An answer is as many rows as it has parts, so only the part that changes is drawn again. */
sealed interface Bit {
    /** The same for as long as the row is there, also when the text it stands in grows or ends. */
    val key: String
    val turn: Turn
    /** The room above it. */
    val above: Int
    data class Mine(override val turn: Turn, override val key: String, override val above: Int) : Bit
    data class Head(override val turn: Turn, override val above: Int) : Bit { override val key get() = "${turn.id} head" }
    data class Part(override val turn: Turn, val n: Int, val block: Block, override val above: Int) : Bit { override val key get() = "${turn.id} $n" }
    data class Error(override val turn: Turn, override val above: Int) : Bit { override val key get() = "${turn.id} error" }
    data class Cards(override val turn: Turn, override val above: Int) : Bit { override val key get() = "${turn.id} files" }
    data class Edit(override val turn: Turn, val change: Change, override val above: Int) : Bit { override val key get() = "${turn.id} change ${change.id}" }
    data class Ask(override val turn: Turn, val ask: Question, override val above: Int) : Bit { override val key get() = "${turn.id} ask" }
}

/** Everything of a chat that can be drawn: newest first. [sent] are the requests that are messages of the chat by now. */
class Bits(val all: List<Bit>, val sent: Set<String>, val whole: Boolean) {
    val keys = all.map { it.key }
    /** Where the newest answer's text ends; -1 without one. */
    val tail = all.indexOfFirst { it is Bit.Part }
}

/** A text that grows. What can't change any more isn't read again: all before the last empty line with an ordinary beginning after it. */
class Growing(private val known: Known) {
    private var before = ""; private val done = ArrayList<Block>(); private var tail: List<Block> = emptyList()
    /** How many characters were read so far, to see that it isn't all of them each time. */
    var read = 0; private set

    fun read(text: String): List<Block> {
        val said = text.take(Markdown.MOST); if (!said.startsWith(before)) { before = ""; done.clear(); tail = emptyList() }
        val cut = cut(said, before.length)
        if (cut > before.length) { val more = parse(said.substring(before.length, cut)); more.forEachIndexed { i, b -> done += tail.getOrNull(i)?.takeIf { it == b } ?: b }; tail = tail.drop(more.size); before = said.substring(0, cut) }
        val was = tail; tail = parse(Markdown.closeOpen(said.substring(cut))).mapIndexed { i, b -> was.getOrNull(i)?.takeIf { it == b } ?: b }
        return done + tail
    }
    private fun parse(s: String): List<Block> { read += s.length; return Markdown.parse(s, known = known) }
    companion object {
        /** The last place at or after [from] where the text can be cut without either half meaning something else. */
        fun cut(s: String, from: Int): Int { var at = from; var i = from; var fence = 0; var wave = false; var box = 0; var empty = false
            while (i < s.length) { val e = s.indexOf('\n', i); if (e < 0) break // the last line is still being written
                val raw = s.substring(i, e); val l = raw.trim(); val inside = fence > 0 || wave || box > 0
                if (!inside && empty && l.isNotEmpty() && !raw[0].isWhitespace()) at = i
                if (fence > 0) { if (l.length >= fence && l.all { it == '`' }) fence = 0 } else if (wave) { if (l == "~~~") wave = false }
                else { val n = l.takeWhile { it == '`' }.length; if (n >= 3 && '`' !in l.drop(n)) fence = n else if (l.startsWith("~~~")) wave = true else if (l == ":::") box = (box - 1).coerceAtLeast(0) else if (l.startsWith(":::")) box++ }
                empty = l.isEmpty(); i = e + 1 }
            return at }
    }
}

/**
 * Reads one chat for the screen, off the main thread: a finished answer once, one that grows only at its end. A growing answer comes from the
 * PC about once a second; it is shown word by word in the time until the next piece, so it moves steadily and is never more than that behind.
 * It is kept after the page is left, so coming back shows the same rows in the first frame.
 */
class Answers(private val clock: () -> Long = System::currentTimeMillis) {
    /** [hold]: somebody reads further up and what is new would move the text; it waits until they are at the end again. [still]: no motion. */
    data class Input(val turns: List<Turn>, val working: Boolean, val requests: List<Request>, val known: Known, val hold: Boolean = false, val still: Boolean = false)
    private class Made(val turn: Turn, val growing: Boolean, val known: Known, val above: Int, val key: String, val bits: List<Bit>)

    private val made = HashMap<String, Made>(); private val keys = HashMap<String, String>(); private val sent = LinkedHashSet<String>()
    private var growing: Pair<String, Growing>? = null; private var shown = 0f; private var showing: String? = null; private var rate = 0f; private var length = 0; private var grewAt = 0L; private var pace = 900f; private var wentAt = 0L
    private val state = MutableStateFlow<Bits?>(null); val bits: StateFlow<Bits?> get() = state
    /** The part that is being written. While only its words change, [bits] stays the same and just this one row is drawn again. */
    private val end = MutableStateFlow<Bit.Part?>(null); val writing: StateFlow<Bit.Part?> get() = end
    private var last: Input? = null

    /** Keeps [bits] up with [input] for as long as the page is there. */
    suspend fun follow(input: StateFlow<Input?>) { while (true) { val i = input.first { it != null }!!; if (step(i)) withTimeoutOrNull(TICK) { input.first { it !== i } } else input.first { it !== i } } }

    /** Whether what is new in [i] would be seen at the end of the chat. */
    private fun grows(i: Input): Boolean { val a = i.turns.lastOrNull() ?: return false; val b = last?.turns?.lastOrNull() ?: return true; return a.id != b.id || showing == a.id && (!a.done || shown.toInt() < length || said(a).length != length) }

    /** Brings the rows up to date; true when there is more of the text to show in a moment. */
    @Synchronized fun step(i: Input): Boolean {
        val now = clock(); val first = state.value == null
        if (i.hold && !first && grows(i)) { wentAt = now; return false }
        // The end is drawn first; the rest follows at once.
        if (first && i.turns.size > FIRST) { val end = rows(i.copy(turns = i.turns.takeLast(FIRST)), now, true).first; state.value = Bits(end, sent.toSet(), false) }
        val (rows, more) = rows(i, now, first); last = i; made.keys.retainAll(i.turns.mapTo(HashSet()) { it.id }); 
        end.value = rows.firstOrNull { it is Bit.Part } as Bit.Part?; if (!same(state.value, rows)) state.value = Bits(rows, sent.toSet(), true); return more
    }
    /** Whether [rows] are what [was] shows, but for the words of the newest part. */
    private fun same(was: Bits?, rows: List<Bit>): Boolean { if (was == null || !was.whole || was.all.size != rows.size || was.sent.size != sent.size || was.tail < 0) return false
        for (k in rows.indices) { val a = was.all[k]; val b = rows[k]; if (a !== b && if (k == was.tail) a.key != b.key || a.turn != b.turn || a.above != b.above else a != b) return false }
        return true }

    private fun rows(i: Input, now: Long, first: Boolean): Pair<List<Bit>, Boolean> {
        val out = ArrayList<List<Bit>>(i.turns.size); var before: List<Bit>? = null; var more = false
        i.turns.forEachIndexed { at, t ->
            val text = if (t.mine) t.text else said(t); val part = if (at == i.turns.lastIndex && !t.mine) reveal(t, text, now, first, i.still) else text.length
            val whole = part >= text.length; if (!whole) more = true
            val above = before.let { b -> if (b == null) 8 else if (b.last() is Bit.Part) 22 else 16 }
            val key = if (t.mine) keys[t.id] ?: name(t, i.requests).also { keys[t.id] = it } else ""
            val grown = !t.mine && !(whole && t.done); val was = made[t.id]
            val bits = if (was != null && !grown && !was.growing && was.turn == t && was.known === i.known && was.above == above) was.bits
                else if (t.mine) listOf(Bit.Mine(t, key, above)) else answer(t, text.take(part), grown, whole, i.known, above, was?.bits)
            made[t.id] = Made(t, grown, i.known, above, key, bits); if (!grown && showing == t.id) { showing = null; growing = null }
            out += bits; before = bits
        }
        val rows = ArrayList<Bit>(out.sumOf { it.size }); for (k in out.indices.reversed()) for (j in out[k].indices.reversed()) rows += out[k][j]
        return rows to more
    }

    private fun answer(t: Turn, text: String, live: Boolean, whole: Boolean, team: Known, above: Int, was: List<Bit>?): List<Bit> {
        val out = ArrayList<Bit>(); out += Bit.Head(t, above)
        val known = if (t.files.isEmpty()) team else team.copy(files = t.names)
        val blocks = if (text.isBlank()) emptyList() else if (live && t.files.isEmpty()) (growing?.takeIf { it.first == t.id } ?: (t.id to Growing(known)).also { growing = it }).second.read(text) else Markdown.parse(if (live) Markdown.closeOpen(text) else text, known = known)
        val old = was?.filterIsInstance<Bit.Part>().orEmpty()
        blocks.forEachIndexed { n, b -> val o = old.getOrNull(n)?.block; out += Bit.Part(t, n, if (o != null && o == b) o else b, if (n == 0) 0 else 10) }
        fun gap() = if (out.last() is Bit.Part) 6 else 0
        if (whole) {
            if (t.error.isNotEmpty()) out += Bit.Error(t, 4 + gap())
            if (t.files.any { it.how == "made" || it.how == "changed" }) out += Bit.Cards(t, gap())
            t.changes.forEach { out += Bit.Edit(t, it, gap()) }
            card(t)?.let { out += Bit.Ask(t, it, gap()) }
        }
        return out
    }

    /** How much of the newest answer is shown now. What was there when the page opened is there at once. */
    private fun reveal(t: Turn, text: String, now: Long, first: Boolean, still: Boolean): Int {
        if (first || still || showing != t.id && last?.turns?.any { it.id == t.id } == true) { shown = text.length.toFloat(); length = text.length; grewAt = now; wentAt = now; showing = t.id; return text.length }
        if (showing != t.id) { showing = t.id; shown = 0f; length = 0; grewAt = now; wentAt = now; rate = 0f; pace = 900f }
        if (shown > text.length) shown = text.length.toFloat()
        if (text.length != length) { if (length > 0) pace = pace * .6f + (now - grewAt).toFloat().coerceIn(150f, 1100f) * .4f; grewAt = now; length = text.length; rate = (length - shown) / pace.coerceIn(150f, 1000f) }
        if (t.done) rate = maxOf(rate, (length - shown) / DONE)
        shown = (shown + rate * (now - wentAt).coerceIn(0, 200)).coerceAtMost(length.toFloat()); wentAt = now
        if (length - shown < 1f) shown = length.toFloat()
        var n = shown.toInt(); while (n < text.length && !text[n].isWhitespace()) n++
        return n
    }

    /** The message keeps the key it had while it was being sent, so it stays where it is when the PC has it. */
    private fun name(t: Turn, requests: List<Request>): String = requests.firstOrNull { it.id !in sent && it.said(t) }?.let { sent += it.id; "sent ${it.id}" } ?: t.id

    companion object {
        /** Between two steps of a growing text. */
        const val TICK = 48L
        private const val DONE = 260f; private const val FIRST = 8
        private val kept = LruCache<String, Answers>(4)
        fun of(id: String): Answers = synchronized(kept) { kept[id] ?: Answers().also { kept.put(id, it) } }
        fun forget() = kept.evictAll()
        /** The question ends the text, too. It is shown once: as a card when there is something to choose or was chosen. */
        fun card(t: Turn) = t.ask?.takeIf { it.options.isNotEmpty() || it.answer.isNotEmpty() }
        fun said(t: Turn) = card(t).let { ask -> if (ask == null) t.text else t.text.trimEnd().removeSuffix(ask.text).trimEnd() }
    }
}
/** This request is that message of the chat. */
fun Request.said(t: Turn) = act == Act.AskSend && t.mine && t.at >= madeAt - 120_000 && t.text.trim() == arg("text").trim()

/** Texts that were read already: the same one is read once, however often it is drawn. */
object Texts {
    private class Key(val text: String, val pictures: List<Pic>, val known: Known, val from: Source) { override fun hashCode() = text.hashCode() * 31 + from.ordinal; override fun equals(other: Any?) = other is Key && other.from == from && other.known === known && other.text == text && other.pictures == pictures }
    private val cache = object : LruCache<Key, List<Block>>(1_000_000) { override fun sizeOf(key: Key, value: List<Block>) = key.text.length + 200 }
    fun read(text: String, pictures: List<Pic>, known: Known, from: Source): List<Block> { val k = Key(text, pictures, known, from); return cache[k] ?: Markdown.parse(text, pictures, known, from).also { cache.put(k, it) } }
    fun has(text: String, pictures: List<Pic>, known: Known, from: Source) = cache[Key(text, pictures, known, from)] != null
    fun forget() = cache.evictAll()
}
