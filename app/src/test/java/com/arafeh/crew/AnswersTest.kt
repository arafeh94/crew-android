package com.arafeh.crew

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AnswersTest {
    private val known = Known(setOf("Maya"), setOf("SHOP"))
    private val text = """First words about SHOP-12 and **bold
over two lines**.

- one
- two

  still two

- three

    indented

```kotlin
val a = 1

val b = 2
```
After it.

| a | b |
|---|---|
| 1 | 2 |

> quoted

> again

:::panel info
In a box

still in it
:::

1. first

2. second

## A title
Under it, `code

and an end.
"""
    @Test fun a_growing_text_is_read_like_a_whole_one() {
        for (size in listOf(1, 3, 17, 60)) { val g = Growing(known); for (n in (size..text.length step size) + text.length) { val part = text.take(n); assertEquals("at $n by $size: ${part.takeLast(30)}", Markdown.parse(Markdown.closeOpen(part), known = known), g.read(part)) } }
    }
    @Test fun only_the_end_is_read_again() { val all = (1..200).joinToString("\n\n") { "A sentence, number $it, about nothing in particular." }; val g = Growing(known); var n = 0; while (n < all.length) { n = (n + 50).coerceAtMost(all.length); g.read(all.take(n)) }; assertTrue("${g.read} of ${all.length}", g.read < all.length * 4) }

    private var now = 1_000_000L; private fun turn(n: Int, text: String, mine: Boolean = false, done: Boolean = true, ask: Question? = null) = Turn("t/$n", "t", n, mine, text, 1000L + n, emptyList(), 0, emptyList(), ask, done, "")
    private fun input(vararg t: Turn, hold: Boolean = false, still: Boolean = false, requests: List<Request> = emptyList(), working: Boolean = true) = Answers.Input(t.toList(), working, requests, known, hold, still)
    private fun Answers.parts() = bits.value!!.let { b -> b.all.mapIndexedNotNull { i, x -> if (i == b.tail) writing.value else x as? Bit.Part } }
    private fun Answers.said() = parts().asReversed().joinToString("|") { p -> p.block.toString() }
    private fun Answers.length(i: Answers.Input): Int { step(i); return parts().filter { it.turn.id == i.turns.last().id }.sumOf { Regex("w\\d+").findAll(it.block.toString()).count() } }
    private fun words(n: Int) = (1..n).joinToString(" ") { "w$it" }

    @Test fun text_comes_steadily_and_is_never_far_behind() { val a = Answers { now }; a.step(input(turn(1, "Hi", true))); var seen = 0; val steps = ArrayList<Int>()
        for (second in 1..6) { val i = input(turn(1, "Hi", true), turn(2, words(second * 20), done = false)); repeat(20) { val n = a.length(i); assertTrue(n >= seen); steps += n - seen; seen = n; now += 50 }; assertTrue("after $second s: $seen", seen >= second * 20 - 6) }
        assertTrue("jumps: $steps", steps.max() <= 4)
        val end = input(turn(1, "Hi", true), turn(2, words(140)), working = false); repeat(7) { seen = a.length(end); now += 50 }; assertEquals(140, seen); assertFalse(a.step(end)) }
    @Test fun what_was_there_and_without_motion_comes_at_once() { val i = input(turn(1, words(90), done = false)); assertEquals(90, Answers { now }.length(i)); val a = Answers { now }; a.step(input(turn(0, "Hi", true), still = true)); assertEquals(90, a.length(i.copy(still = true))) }
    @Test fun a_finished_answer_keeps_its_rows() { val a = Answers { now }; a.step(input(turn(2, text, done = false))); val was = a.bits.value!!; a.step(input(turn(2, text), working = false)); val b = a.bits.value!!; assertEquals(was.keys, b.keys)
        was.all.zip(b.all).forEach { (x, y) -> if (x is Bit.Part) assertSame(x.block, (y as Bit.Part).block) } }
    @Test fun words_that_come_change_one_row() { val a = Answers { now }; a.step(input(turn(1, words(5), done = false))); val i = input(turn(1, words(50), done = false)); a.step(i); now += 50; a.step(i); val was = a.bits.value; val row = a.writing.value; repeat(4) { now += 50; a.step(i) }; assertSame(was, a.bits.value); assertNotEquals(row, a.writing.value) }
    @Test fun it_waits_while_somebody_reads() { val a = Answers { now }; a.step(input(turn(1, words(5), done = false))); val was = a.bits.value; a.step(input(turn(1, words(50)), hold = true)); assertSame(was, a.bits.value); now += 9000; repeat(9) { a.step(input(turn(1, words(50)))); now += 50 }; assertEquals(50, a.length(input(turn(1, words(50))))) }
    @Test fun a_sent_message_keeps_its_row() { val r = Request("r1", Act.AskSend, JSONObject().put("text", "Do it "), "", "thread|t", JSONObject(), 900, 9999999); val a = Answers { now }; a.step(input(turn(1, "a")))
        a.step(input(turn(1, "a"), turn(2, "Do it", true), requests = listOf(r))); assertEquals("sent r1", a.bits.value!!.keys[0]); assertEquals(setOf("r1"), a.bits.value!!.sent); a.step(input(turn(1, "a"), turn(2, "Do it", true))); assertEquals("sent r1", a.bits.value!!.keys[0])
        a.step(input(turn(1, "a"), turn(2, "Do it", true), turn(3, "Do it", true), requests = listOf(r))); assertEquals("t/3", a.bits.value!!.keys[0]) }
    @Test fun rows_have_different_names() { val a = Answers { now }; a.step(input(*(1..60).map { turn(it, if (it % 2 == 1) "q" else text, it % 2 == 1) }.toTypedArray())); val k = a.bits.value!!.keys; assertEquals(k.size, k.toSet().size); assertTrue(a.bits.value!!.whole) }
    @Test fun a_question_is_shown_once() { val q = Question("q", "Which one?", listOf(Option("a", "A", "")), false, ""); val a = Answers { now }; a.step(input(turn(1, "Well.\n\nWhich one?", ask = q))); assertEquals(1, a.bits.value!!.all.count { it is Bit.Part }); assertTrue(a.bits.value!!.all[0] is Bit.Ask) }
}
