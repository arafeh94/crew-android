package com.arafeh.crew

import com.arafeh.myapps.sdk.CloudStatus
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestsTest {
    private val issue = Issue("SHOP-1", "Title", "Bug", "bug", "To do", "todo", "sam", "High", 0, 0, "SHOP")
    private val move = Move("31", "Send to review", "Review", "review")
    private fun request(w: Wish, at: Long = 1000, step: Step = Step.Waiting) = Request("id${w.act}$at", w.act, w.args, w.label, w.about, w.show, at, at + w.act.lasts, step)
    private fun over(vararg r: Request, now: Long = 2000, received: Long = 0) = Overlay(r.toList(), now) { received }

    @Test fun a_request_is_written_as_the_contract_says() {
        val e = request(Wishes.move("SHOP-1", move)).envelope("phone1")
        assertEquals("request", e.t); assertEquals("issue.move", e.d.getString("do")); assertEquals("phone1", e.d.getString("phoneId")); assertEquals(1000, e.d.getLong("madeAt")); assertEquals(1000 + 3_600_000, e.d.getLong("until"))
        assertEquals(setOf("key", "move"), e.d.getJSONObject("args").keys().asSequence().toSet()); assertEquals(setOf("do", "args", "phoneId", "madeAt", "until"), e.d.keys().asSequence().toSet())
    }
    @Test fun arguments_without_a_value_are_left_out() {
        assertEquals(setOf("key"), Wishes.assign("SHOP-1", null).args.keys().asSequence().toSet()); assertEquals(setOf("projectId", "text", "mode"), Wishes.ask(null, "p", "Hi", "auto", "", null).args.keys().asSequence().toSet())
        assertEquals(setOf("threadId", "askId", "option"), Wishes.answer("t", "q", Option("a", "One", ""), "").args.keys().asSequence().toSet()); assertEquals(setOf("threadId", "askId", "text"), Wishes.answer("t", "q", null, "Mine").args.keys().asSequence().toSet())
        assertEquals(setOf("chatId", "text"), Wishes.say("c", Person("p", "P", "in", 0, "", true), "P", "Hi", null).args.keys().asSequence().toSet()); assertEquals(setOf("t", "k"), Wishes.open("diff", "x").args.keys().asSequence().toSet())
    }
    @Test fun how_long_each_may_wait() {
        val minutes = mapOf("open" to 2, "refresh" to 2, "card.done" to 60, "issue.comment" to 60, "issue.move" to 60, "issue.assign" to 60, "issue.draft" to 10, "issue.create" to 60, "ask.send" to 10, "ask.answer" to 60, "ask.stop" to 2, "ask.undo" to 2, "pr.merge" to 1, "pr.hide" to 60, "pr.close" to 1, "pr.stop" to 1, "project.start" to 1, "project.stop" to 1, "chat.send" to 10, "chat.read" to 60, "meeting.answer" to 60)
        minutes.forEach { (word, m) -> assertEquals(word, m * 60_000L, Act.of(word)!!.lasts) }
        val clock = Act.entries.filter { it.word.startsWith("clock.") }; assertEquals(4, clock.size); clock.forEach { assertEquals(30_000, it.lasts) }
        assertEquals((clock.map { it.word } + listOf("pr.merge", "pr.close", "pr.stop", "project.start", "project.stop")).toSet(), Act.entries.filter { it.needsPc }.map { it.word }.toSet()); assertEquals(minutes.size + 4, Act.entries.size)
    }
    @Test fun the_change_shows_at_once_and_goes_back_when_it_fails() {
        val r = request(Wishes.move("SHOP-1", move)); assertEquals("Review", over(r).issue(issue).status); assertEquals("review", over(r).issue(issue).statusKind)
        for (state in listOf("failed", "late", "unsure")) { val bad = r.answered(Result(r.id, state, "Jira said no", 0, ""), 1500); assertTrue(bad.step.bad); assertEquals("Jira said no", bad.text); assertEquals("To do", over(bad).issue(issue).status) }
        assertEquals("To do", over(request(Wishes.move("SHOP-2", move))).issue(issue).status)
    }
    @Test fun a_done_change_stays_until_the_record_itself_comes() {
        val done = request(Wishes.move("SHOP-1", move)).answered(Result("", "done", "", 0, ""), 1500); assertEquals(Step.Done, done.step)
        assertEquals("Review", over(done, received = 500).issue(issue).status); assertEquals("To do", over(done, received = 1700).issue(issue).status); assertEquals("To do", over(done, now = 1500 + Request.SETTLE).issue(issue).status)
    }
    @Test fun the_newest_of_two_changes_wins() { val a = request(Wishes.move("SHOP-1", move), 1000); val b = request(Wishes.move("SHOP-1", Move("51", "", "Done", "done")), 1100); assertEquals("Done", over(b, a).issue(issue).status) }
    @Test fun working_comes_before_the_end_and_the_end_is_final() {
        val r = request(Wishes.comment("SHOP-1", "Hi")); val w = r.answered(Result("", "working", "", 0, ""), 1100); assertEquals(Step.Working, w.step); assertEquals(0, w.endedAt)
        val d = w.answered(Result("", "done", "", 0, "ref"), 1200); assertEquals("ref", d.ref); assertEquals(Step.Done, d.answered(Result("", "failed", "", 0, ""), 1300).step); assertEquals(r, r.answered(Result("", "sleeping", "", 0, ""), 1100))
    }
    @Test fun nobody_answered() {
        val r = request(Wishes.clockOut()); assertNull(r.expired(r.until)); val late = r.expired(r.until + Request.GRACE + 1)!!; assertEquals(Step.Late, late.step); assertEquals(Request.LATE, late.text)
        assertEquals(Step.Done, late.answered(Result("", "done", "", 0, ""), 9).step); assertEquals(Step.Unsure, r.copy(step = Step.Working).expired(r.until + Request.LONGEST + 1)!!.step); assertNull(r.copy(step = Step.Done).expired(Long.MAX_VALUE))
        val gaveUp = r.copy(step = Step.Unsure, seen = true); val end = gaveUp.answered(Result("", "failed", "No", 0, ""), 9); assertEquals(Step.Failed, end.step); assertFalse(end.seen); assertEquals(gaveUp, gaveUp.answered(Result("", "working", "", 0, ""), 9))
    }
    @Test fun the_clock_the_meeting_and_the_question() {
        val me = Me("sam", "Sam", "", emptyList(), "Office", Clock("in", 500, "Office"), true); assertEquals(Clock("break", 1000, "Office"), over(request(Wishes.clockBreak())).me(me).clock); assertEquals(Clock("in", 1000, "Remote"), over(request(Wishes.clockIn("Remote"))).me(me).clock)
        val m = Meeting("m", "M", 0, 0, false, "", 0, "", "", "", "none", false); assertEquals("declined", over(request(Wishes.meeting(m, "decline"))).meeting(m).answer)
        val t = Turn("t/2", "t", 2, false, "", 0, emptyList(), 0, listOf(Change("c", "C", 1, emptyList(), 1, 0, false)), Question("q", "?", listOf(Option("a", "One", "")), false, ""), false, "")
        val o = over(request(Wishes.answer("t", "q", t.ask!!.options[0], "")), request(Wishes.undo("t", t.changes[0]), 1100)).turn(t); assertTrue(o.ask!!.answered); assertEquals("One", o.ask!!.answer); assertTrue(o.changes[0].undone)
        val said = request(Wishes.answer("t", "q", t.ask!!.options[0], "")).answered(Result("", "done", "", 0, ""), 1500); assertEquals("One", over(said, received = 1700).turn(t.copy(ask = t.ask!!.copy(answered = true))).ask!!.answer)
        assertNull(over(request(Wishes.cardDone(Card("c", "", "", "", "", "")))).card(Card("c", "", "", "", "", "")))
    }
    @Test fun projects_and_merges_are_never_shown_as_done_early() { val p = Project("p", "P", "", "stopped", 0, "", true); assertEquals(Act.ProjectStart, over(request(Wishes.run(p, true))).going("project|p")!!.act); assertNull(over(request(Wishes.run(p, true), step = Step.Failed)).going("project|p")) }

    // ---------------- is the PC there? ----------------

    private fun pc(seen: Long, on: Boolean = true) = Pc("a", "PC", "1", 1, seen, on)
    @Test fun the_pc_is_off_when_it_says_so_or_does_not_answer() {
        val t = 1_800_000_000_000; val w = PcWatch(); val up = CloudStatus.UpToDate
        assertEquals(Reach.NoPc, w.reach(null, up, t)); w.again(); w.ping(t); assertEquals(Reach.Checking, w.reach(pc(t - 3_600_000), up, t + 1000))
        w.heard(pc(t + 900), pc(t - 3_600_000), t + 1000); assertEquals(Reach.On, w.reach(pc(t + 900), up, t + 2000)); assertEquals(Reach.Off, w.reach(pc(t + 900, false), up, t + 2000))
        w.ping(t + 60_000); w.ping(t + 70_000); assertEquals(Reach.On, w.reach(pc(t), up, t + 79_000)); assertEquals(Reach.Off, w.reach(pc(t), up, t + 80_001)); assertEquals(Reach.NoInternet, w.reach(pc(t), CloudStatus.Offline, t + 80_001))
        w.heard(pc(t + 81_000), pc(t + 900), t + 81_000); assertEquals(Reach.On, w.reach(pc(t), up, t + 81_000))
    }
    @Test fun an_old_record_that_only_arrived_now_is_no_answer() {
        val t = 1_800_000_000_000; val w = PcWatch(); w.again(); w.ping(t); w.heard(pc(t - 3_600_000), null, t + 500); assertEquals(Reach.Checking, w.reach(pc(t - 3_600_000), CloudStatus.UpToDate, t + 600)); assertEquals(Reach.Off, w.reach(pc(t - 3_600_000), CloudStatus.UpToDate, t + 21_000))
        // Its clock is an hour behind: the second answer counts.
        w.heard(pc(t - 3_599_000), pc(t - 3_600_000), t + 22_000); assertEquals(Reach.On, w.reach(pc(t - 3_599_000), CloudStatus.UpToDate, t + 22_000))
    }
    @Test fun a_result_that_is_not_for_us_changes_nothing() { val r = request(Wishes.refresh()); assertFalse(r.step.bad); assertEquals(JSONObject().toString(), r.args.toString()) }
}
