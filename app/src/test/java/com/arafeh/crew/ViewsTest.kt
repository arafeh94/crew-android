package com.arafeh.crew

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** The tests of Crew's own board (HomeViewTests, BoardSortTests, BoardGroupingTests), with the same cases. */
class ViewsTest {
    private val zone = ZoneId.of("Asia/Amman"); private val today = LocalDate.of(2026, 12, 5); private val now = today.atTime(1, 30).atZone(zone).toInstant().toEpochMilli(); private val hour = 3_600_000L; private val day = 24 * hour
    private fun i(key: String, status: String = "In Progress", kind: String = "doing", category: String = "indeterminate", priority: String = "", due: LocalDate? = null, epic: Choice? = null, updated: Long = now, since: Long = 0, who: String = "a", type: String = "Task", stage: Double = -1.0) =
        Issue(key, key, type, "task", status, kind, who, priority, due?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli() ?: 0, updated, "P", epic, category, stage, since)
    private fun keys(all: List<Issue>) = all.joinToString(",") { it.key }
    private val board = Board(emptyList(), "", listOf("a", "b", "c"), listOf(Members("Dev", listOf("a", "b", "left"))), listOf(Stage("To Do", "todo", "new", 0.0), Stage("In Progress", "doing", "indeterminate", 2.0), Stage("Done", "done", "done", 9.0)), emptyList(), emptyList(), emptyList(), emptyList(), listOf("In Progress"))

    @Test fun due_dates_filter_as_in_crew() {
        val all = listOf(i("late", due = today.minusDays(1)), i("lateDone", due = today.minusDays(1), category = "done"), i("today", due = today), i("in6", due = today.plusDays(6)), i("in7", due = today.plusDays(7)), i("none"))
        for ((due, want) in listOf("overdue" to "late", "today" to "today", "week" to "today,in6", "none" to "none", "nonsense" to "late,lateDone,today,in6,in7,none")) assertEquals(want, keys(all.filter { Views.matches(it, View(due = due), now, zone) }))
    }
    @Test fun priority_epic_and_last_update_filter_too() {
        val e = Choice("PROJ-9", "Login"); val all = listOf(i("a", priority = "High", epic = e), i("b", priority = "Low", updated = now - 8 * day), i("c", priority = "highest", epic = e, updated = now - 40 * day)); fun k(v: View): String = keys(all.filter { Views.matches(it, v, now, zone) })
        assertEquals("a,c", k(View(priorities = listOf("High", "Highest")))); assertEquals("a,c", k(View(epics = listOf(Choice("proj-9", "Login"))))); assertEquals("a", k(View(updated = "7"))); assertEquals("b,c", k(View(updated = "-7"))); assertEquals("a,b,c", k(View(updated = "nonsense"))); assertEquals("a,b,c", k(View(updated = "5")))
    }
    @Test fun people_are_the_team_me_nobody_or_a_group() {
        val all = listOf(i("1", who = "a"), i("2", who = "b"), i("3", who = "c"), i("4", who = ""), i("5", who = "stranger")); fun k(vararg p: String): String = keys(Views.show(all, View(people = p.toList(), sort = "newest"), board, "b", now, zone).reversed())
        assertEquals("1,2,3", k()); assertEquals("2", k("me")); assertEquals("4", k("unassigned")); assertEquals("1,2", k("group:dev")); assertEquals("1,2,3", k("group:Dev", "c")); assertEquals("3", k("c")); assertEquals("1,2,3", k("gone"))
    }
    @Test fun the_five_orders() {
        val all = listOf(i("P-9", "In Review", "review", "indeterminate", "Low", updated = now - 5 * hour, since = now - 50 * hour, stage = 3.0), i("P-12", "To Do", "todo", "new", "Highest", updated = now - hour, since = now - 2 * hour, stage = 0.0), i("P-3", updated = now - 3 * hour, since = now - 200 * hour, stage = 2.0), i("P-10", priority = "Medium", updated = now - 2 * hour, since = now - 10 * hour, stage = 2.0))
        for ((sort, want) in listOf("updated" to "P-12,P-10,P-3,P-9", "nonsense" to "P-12,P-10,P-3,P-9", "priority" to "P-12,P-10,P-9,P-3", "status" to "P-12,P-10,P-3,P-9", "instatus" to "P-3,P-9,P-10,P-12", "newest" to "P-12,P-10,P-9,P-3")) assertEquals(sort, want, keys(Views.sorted(all, sort)))
    }
    @Test fun parts_by_epic_have_the_rest_last() {
        val p = Views.parts(listOf(i("P-1"), i("P-2", epic = Choice("P-50", "Search")), i("P-3", epic = Choice("P-40", "Login revamp")), i("P-4", epic = Choice("P-50", "Search")), i("P-5", epic = Choice("P-60", ""))), "epic", "", { it })
        assertEquals(listOf("Login revamp", "P-60", "Search", Views.NO_EPIC), p.map { it.title }); assertEquals("P-2,P-4", keys(p[2].issues)); assertEquals("", p[3].id); assertTrue(Views.parts(emptyList(), "epic", "", { it }).isEmpty()); assertTrue(Views.parts(emptyList(), "none", "", { it }).isEmpty())
    }
    @Test fun parts_by_status_follow_the_workflow() {
        val p = Views.parts(listOf(i("P-1", "Done", "done", "done"), i("P-2", "In Review"), i("P-3", "New", category = "new"), i("P-4"), i("P-5", "in review"), i("P-6", "Odd", "other", ""), i("P-7", "Backlog", category = "new")), "status", "", { it })
        assertEquals(listOf("Backlog", "New", "In Progress", "In Review", "Odd", "Done"), p.map { it.title }); assertEquals("P-2,P-5", keys(p[3].issues))
    }
    @Test fun parts_by_person_begin_with_me_and_end_with_nobody() = assertEquals(listOf("c", "a", "b", ""), Views.parts(listOf(i("1", who = ""), i("2", who = "b"), i("3", who = "a"), i("4", who = "c")), "users", "c", { it }).map { it.id })
    @Test fun what_is_set_is_said_and_comes_off_one_by_one() {
        val from = View("v", "Dev", people = listOf("group:Dev"), statuses = listOf("In Progress")); var v = from.copy(people = listOf("me"), priorities = listOf("High"), due = "overdue", epics = listOf(Choice("PROJ-9", "Login")), updated = "30")
        assertEquals(listOf("Me", "Priority: High", "Due: overdue", "Epic: Login", "Updated: last 30 days"), Views.set(v, from) { it }.map { it.second })
        for (k in listOf("people", "priority", "due", "epic", "updated")) v = Views.without(v, k, from); assertTrue(Views.set(v, from) { it }.isEmpty()); assertTrue(Views.same(v, from)); assertEquals("Status: all", Views.set(from.copy(statuses = emptyList()), from) { it }.single().second)
    }
    @Test fun the_pc_is_asked_only_for_what_isnt_here() {
        assertTrue(Views.needsPc(View(), board)); assertTrue(Views.needsPc(View(statuses = listOf("Done")), board)); assertTrue(Views.needsPc(View(statuses = listOf("Unknown")), board)); assertTrue(Views.needsPc(View(statuses = listOf("To Do"), people = listOf("unassigned")), board)); assertFalse(Views.needsPc(View(statuses = listOf("in progress")), board))
        assertTrue(Views.needsPc(View(statuses = listOf("to do", "In Progress")), board)); assertFalse(Views.needsPc(View(statuses = listOf("to do", "In Progress"), people = listOf("me")), board))
    }
    @Test fun the_same_filters_have_the_same_id_and_the_name_isnt_sent() {
        val a = View("1", "One", statuses = listOf("Done", "To Do"), sort = "newest"); assertEquals(Views.id(a), Views.id(View("2", "Two", statuses = listOf("to do", "done"), groupBy = "none"))); assertNotEquals(Views.id(a), Views.id(a.copy(due = "today"))); assertTrue(Regex("[0-9a-f]{32}").matches(Views.id(a)))
        val w = Wishes.board(a); assertEquals(setOf("types", "statuses", "people", "filters"), w.args.getJSONObject("view").keys().asSequence().toSet())
    }
    @Test fun a_view_is_read_as_it_was_kept_and_a_broken_one_does_no_harm() {
        val v = View("1", "One", listOf("Bug"), listOf("Done"), listOf("me"), listOf("High"), "week", listOf(Choice("P-1", "E")), "-7", "epic", "newest"); assertEquals(v, view(v.json()))
        val odd = view(JSONObject("""{"id":5,"types":"x","filters":[],"groupBy":"moon","sort":7}""")); assertEquals("users", odd.groupBy); assertEquals("updated", odd.sort)
        fun read(t: String, d: String): Any? = Envelope.parse("""{"v":1,"t":"$t","k":"k","d":$d}""")!!.record()
        for (t in listOf("board", "boardFound", "link", "prBoard")) for (d in listOf("{}", """{"views":[1,null,{"id":"a"}],"keys":{},"statuses":[{}],"projects":5,"groups":[{"name":"x"}]}""")) assertTrue(read(t, d) != null)
        val p = read("pr", """{"methods":[{"id":""},{"id":"cmd","kind":"command","inputs":[{"label":"x"},{"id":"b","options":["dev"]}]},{"id":"merge","name":"Merge"}],"run":{"state":"running"},"hidden":true}""") as Pull; assertEquals(listOf("Command", "Merge"), p.methods.map { it.name }); assertEquals(1, p.methods[0].inputs.size); assertNull(p.run); assertTrue(p.hidden)
    }
    @Test fun merging_says_the_method_and_never_its_command() {
        val p = Envelope.parse("""{"v":1,"t":"pr","k":"demo/x#4","d":{"head":"abc","number":4}}""")!!.record() as Pull; val c = Method("m1", "Claude Merge", true, listOf(Typed("b", "Target", emptyList())))
        val m = Wishes.merge(p, c, mapOf("b" to "dev"), "abc").args; assertEquals(setOf("key", "method", "inputs", "head"), m.keys().asSequence().toSet()); assertEquals("dev", m.getJSONObject("inputs").getString("b")); assertEquals("m1", m.getString("method")); val g = Wishes.merge(p, Method("squash", "Squash and merge", false, emptyList()), emptyMap(), "abc"); assertEquals("squash", g.args.getString("way")); assertFalse(g.args.has("inputs"))
        assertTrue(listOf(Act.Merge, Act.PullClose, Act.PullStop).all { it.needsPc }); assertFalse(Act.PullHide.needsPc)
        val w = Wishes.hide(p, true); val r = Request("r", w.act, w.args, w.label, w.about, w.show, 1000, 1000 + w.act.lasts); assertTrue(Overlay(listOf(r), 2000) { 0 }.pull(p).hidden); assertFalse(Overlay(listOf(r.copy(step = Step.Failed)), 2000) { 0 }.pull(p).hidden)
    }
}
