package com.arafeh.crew

import com.arafeh.crew.ui.modelName
import com.arafeh.crew.ui.slots
import com.arafeh.crew.ui.teamsLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class TextTest {
    private fun words(s: String) = Markdown.spans(s).map { x -> x.text + (if (x.bold) "/b" else "") + (if (x.italic) "/i" else "") + (if (x.code) "/c" else "") + (x.link?.let { ">$it" } ?: "") }

    @Test fun marks_inside_a_line() {
        assertEquals(listOf("a ", "b/b", " and ", "c/c", " d"), words("a **b** and `c` d"));
        assertEquals(listOf("snake_case_name and 2 * 3 * 4"), words("snake_case_name and 2 * 3 * 4")); assertEquals(listOf("see ", "here>https://a.b/c", "."), words("see [here](https://a.b/c).")); assertEquals(listOf("https://a.b/c>https://a.b/c", ", ok"), words("https://a.b/c, ok"))
    }
    @Test fun only_web_and_mail_links_open() {
        for (bad in listOf("javascript:alert(1)", "file:///sdcard/x", "intent://x#Intent;end", "content://a", "//a.b", "", "https://a b")) assertNull(bad, Markdown.safe(bad)); assertEquals("https://a.b", Markdown.safe("https://a.b"))
        assertEquals(listOf("tap"), words("[tap](javascript:alert)"))
    }
    @Test fun blocks() {
        val b = Markdown.parse("# Top\n\nOne\nline\n\n- a\n  - b\n1. c\n- [x] d\n\n```kt\nval x = 1\n\n# no\n```\n> q\n\n---\n|a|b|\n|-|-|\n|1|2|")
        assertEquals(listOf("Text", "Text", "Item", "Item", "Item", "Item", "Code", "Quote", "Line", "Code"), b.map { it::class.simpleName }); assertEquals("val x = 1\n\n# no", (b[6] as Block.Code).text); assertEquals(1, (b[3] as Block.Item).level); assertEquals(true, (b[5] as Block.Item).done); assertEquals("a  b\n1  2", (b[9] as Block.Code).text)
    }
    @Test fun hostile_text_ends_quickly() { val at = System.nanoTime(); for (s in listOf("*".repeat(60_000), "[".repeat(60_000), "`".repeat(60_000), "**a".repeat(20_000), "> ".repeat(30_000), "_a ".repeat(20_000), "- ".repeat(20_000), "a\n".repeat(30_000), "~~".repeat(30_000))) Markdown.parse(s); assertTrue("took ${(System.nanoTime() - at) / 1_000_000} ms", System.nanoTime() - at < 5_000_000_000) }
    @Test fun an_open_fence_goes_to_the_end() = assertEquals(listOf(Block.Code("a\nb")), Markdown.parse("```\na\nb"))

    private val zone = ZoneId.of("Asia/Beirut"); private val times = Times(zone, true); private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(zone).toInstant().toEpochMilli()
    @Test fun times_as_people_say_them() {
        val now = at(23, 10, 24); assertEquals("9:47", times.list(at(23, 9, 47), now)); assertEquals("Yesterday", times.list(at(22, 9), now)); assertEquals("Monday", times.list(at(21, 9), now)); assertEquals("3 Dec", times.list(at(3, 9), now)); assertEquals("2:30", Times(zone, false).clock(at(23, 14, 30)))
        assertEquals("1 h 24 min", Times.span(84 * 60_000)); assertEquals("In 12 minutes", Times.until(12 * 60_000)); assertEquals("In 1 minute", Times.until(20_000)); assertEquals("2:14", Times.watch(134)); assertEquals("1:01:05", Times.watch(3665))
    }
    private fun utc(d: Int) = LocalDate.of(2026, 12, d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    @Test fun a_due_day_is_never_shifted_by_the_zone() {
        val now = at(23, 1); val d = LocalDate.of(2026, 12, 21); for (z in listOf("Asia/Beirut", "Pacific/Auckland", "America/Los_Angeles").map(ZoneId::of)) assertEquals("2 days late" to true, Times(z, true).due(d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), LocalDateTime.of(2026, 12, 23, 1, 0).atZone(z).toInstant().toEpochMilli()))
        assertEquals("Today" to false, times.due(utc(23), now)); assertNull(times.due(0, now)); assertTrue(times.soon(utc(25), now))
    }
    private fun meeting(id: String, from: Long, to: Long) = Meeting(id, id, from, to, false, "", 0, "", "", "", "accepted", false)
    @Test fun meetings_at_the_same_time_stand_side_by_side() {
        val s = slots(listOf(meeting("a", at(23, 14), at(23, 15)), meeting("b", at(23, 14, 30), at(23, 15, 30)), meeting("c", at(23, 15, 45), at(23, 16)), meeting("d", at(23, 23), at(24, 2))), LocalDate.of(2026, 12, 23), times).associateBy { it.m.id }
        assertEquals(0 to 2, s["a"]!!.let { it.column to it.columns }); assertEquals(1 to 2, s["b"]!!.let { it.column to it.columns }); assertEquals(0 to 1, s["c"]!!.let { it.column to it.columns }); assertEquals(24f, s["d"]!!.to)
    }
    @Test fun pictures_stand_where_the_text_has_them() {
        val a = Pic("r1", "a.png", 0, 0); val b = Pic("r2", "shot.png", 0, 0); val c = Pic("r3", "c.png", 0, 0)
        assertEquals(listOf("One" to listOf(a), "Two" to listOf(b), "End" to listOf(c)), placed("One\n\n[image: A.png]\n\nTwo [image]\nEnd".replace("Two ", "Two"), listOf(b, a, c)))
        assertEquals(listOf("x" to listOf(a)), placed("x", listOf(a))); assertEquals(listOf("x" to emptyList<Pic>()), placed("x\n[image: gone.png]", emptyList())); assertEquals(emptyList<Any>(), placed("", emptyList()))
    }
    @Test fun names() { assertEquals("Opus 5.6", modelName("claude-opus-5-6")); assertEquals("Haiku 5.5", modelName("claude · claude-haiku-5-5-20261001")); assertEquals("gpt-x", modelName("gpt-x")); assertEquals("https://teams.microsoft.com/l/chat/19%3Aabc_def%40thread.v2/0", teamsLink("19:abc_def@thread.v2")); assertEquals("https://teams.microsoft.com", teamsLink("x/../y")) }
}
