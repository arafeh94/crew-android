package com.arafeh.crew

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordsTest {
    private fun read(t: String, k: String, d: String) = Envelope.parse("""{"v":1,"t":"$t","k":"$k","d":$d}""")!!.record()

    @Test fun an_envelope_comes_back_as_it_went() {
        val e = Envelope.parse(Envelope("issue", "SHOP-1", JSONObject().put("title", "Größe ✓ عربي")).text())!!
        assertEquals("issue", e.t); assertEquals("SHOP-1", e.k); assertEquals("Größe ✓ عربي", (e.record() as Issue).title)
    }
    @Test fun what_is_not_of_the_contract_is_left_out() {
        for (bad in listOf("", "null", "[]", "{", "{}", """{"v":2,"t":"issue","k":"a","d":{}}""", """{"v":1,"t":"issue","k":"a"}""", """{"v":1,"t":"issue","k":"","d":{}}""", """{"v":1,"t":"issue","k":"a","d":[]}""")) assertNull(bad, Envelope.parse(bad))
        assertNull(read("hologram", "x", "{}")); assertNull(Envelope.parse("[".repeat(200_000)))
    }
    @Test fun every_type_can_be_read_from_nothing_at_all() {
        for (t in listOf("pc", "me", "person", "jira", "card", "activity", "issue", "issueText", "comment", "picture", "draft", "project", "output", "thread", "turn", "pr", "prText", "diff", "chat", "message", "meeting", "result")) assertNotNull(t, read(t, "a", "{}"))
    }
    @Test fun wrong_kinds_of_values_do_no_harm() {
        val junk = """{"title":{},"due":"soon","updated":"x","steps":5,"changes":[1,null,{"id":"c","files":"two"}],"ask":[],"pictures":["ref",{"ref":"b"},7,null],"hunks":[{"lines":[[],["+",null,"x"],3,["-",1,0,"gone"]]}],"reviews":{},"at":-5,"extra":true}"""
        for (t in listOf("pc", "me", "person", "jira", "card", "activity", "issue", "issueText", "comment", "draft", "project", "output", "thread", "turn", "pr", "prText", "diff", "chat", "message", "meeting", "result")) assertNotNull(t, read(t, "SHOP-1", junk))
        val i = read("issue", "SHOP-1", junk) as Issue; assertEquals("SHOP-1", i.title); assertEquals(0, i.due); assertEquals("SHOP", i.project)
        assertEquals(listOf("ref", "b", "7"), (read("issueText", "SHOP-1", junk) as IssueText).pictures.map { it.ref })
        val d = read("diff", "x", junk) as Diff; assertEquals(listOf(' ', '+', '-'), d.hunks[0].lines.map { it.kind }); assertEquals("gone", d.hunks[0].lines[2].text)
    }
    @Test fun long_things_are_cut() {
        assertEquals(400, (read("issue", "A-1", """{"title":"${"x".repeat(5000)}"}""") as Issue).title.length)
        assertEquals(400, (read("output", "p", """{"lines":[${(1..900).joinToString(",") { "\"$it\"" }}]}""") as Output).lines.size)
    }
    @Test fun a_turn_with_a_question_and_changes() {
        val t = read("turn", "t1/12", """{"threadId":"t1","n":12,"by":"claude","text":"Hi","steps":["Read 4 files",{"text":"Ran it"}],"changes":[{"id":"c1","title":"Fix","files":2,"added":18,"removed":6}],"ask":{"id":"q","text":"Which?","options":[{"id":"a","title":"One"}],"answered":false},"done":false}""") as Turn
        assertFalse(t.mine); assertEquals(12, t.n); assertEquals(listOf("Read 4 files", "Ran it"), t.steps); assertEquals(2, t.changes[0].files); assertFalse(t.ask!!.answered); assertFalse(t.done)
        val files = read("turn", "t1/3", """{"changes":[{"id":"c1","files":[{"ref":"r1","name":"a.py"},{"ref":"r2","name":"b.py"}]}]}""") as Turn; assertEquals(3, files.n); assertEquals(2, files.changes[0].files); assertEquals("r2", files.changes[0].list[1].ref)
    }
    @Test fun a_pull_request_knows_its_number_from_its_key() { val p = read("pr", "shop#412", "{}") as Pull; assertEquals(412, p.number); assertEquals("shop", p.repo) }
    @Test fun days_come_as_a_time_or_as_a_date() {
        val a = (read("issue", "A-1", """{"due":"2026-12-30"}""") as Issue).due; assertEquals(a, (read("issue", "A-1", """{"due":$a}""") as Issue).due); assertTrue(a > 0)
    }
    @Test fun what_the_pc_says_about_claude() { val m = read("me", "me", """{"models":[{"id":"claude:claude-opus-5-6","name":"claude-opus-5-6 · claude"},{}],"model":"claude:claude-opus-5-6","mode":"readonly"}""") as Me; assertEquals(1, m.models.size); assertEquals("readonly", m.mode) }
    @Test fun people_the_pc_knows_little_about() {
        val w = World(people = listOf("a" to "in", "b" to null, "teams:c" to null, "teams:d" to "break").associate { (id, s) -> id to (read("person", id, if (s == null) "{}" else """{"state":"$s"}""") as Person) })
        assertEquals(listOf("a", "b", "teams:d"), w.team.map { it.id }); assertEquals(listOf("a", "b"), w.workers.map { it.id }); assertEquals("", w.people["b"]!!.state)
    }
    @Test fun the_head_of_a_pull_request_goes_back_with_the_merge() { val p = read("pr", "me/shop#4", """{"head":"abc"}""") as Pull; assertEquals("abc", Wishes.merge(p, "squash", p.head).args.getString("head")); assertEquals("me/shop#4", Wishes.merge(p, "squash", p.head).args.getString("key")) }
}
