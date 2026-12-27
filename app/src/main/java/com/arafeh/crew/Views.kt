package com.arafeh.crew

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** A view of the board: what it shows, and how. The values are those of HomeView.cs in Crew; what is empty lets everything through. */
data class View(val id: String = "", val name: String = "", val types: List<String> = emptyList(), val statuses: List<String> = emptyList(), val people: List<String> = emptyList(),
    val priorities: List<String> = emptyList(), val due: String = "", val epics: List<Choice> = emptyList(), val updated: String = "", val groupBy: String = "users", val sort: String = "updated") {
    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("types", JSONArray(types)).put("statuses", JSONArray(statuses)).put("people", JSONArray(people)).put("groupBy", groupBy).put("sort", sort)
        .put("filters", JSONObject().put("priorities", JSONArray(priorities)).put("due", due).put("updated", updated).put("epics", JSONArray(epics.map { JSONObject().put("key", it.id).put("name", it.name) })))
}
data class Members(val name: String, val of: List<String>)
data class Stage(val name: String, val kind: String, val category: String, val stage: Double)
/** What the board can be filtered by, and the PC's own views of it. */
data class Board(val views: List<View>, val view: String, val team: List<String>, val groups: List<Members>, val statuses: List<Stage>, val statusFilters: List<Members>, val types: List<String>, val priorities: List<String>, val epics: List<Choice>, val here: List<String> = emptyList())
/** What the PC found for filters the phone hasn't all issues for. */
data class Found(val id: String, val keys: List<String>, val more: Boolean, val at: Long)
data class Linked(val id: String, val name: String, val projects: List<String>)
data class PullView(val id: String, val name: String, val kind: String, val keys: List<String>, val more: Boolean)
data class PullBoard(val views: List<PullView>)
data class Typed(val id: String, val label: String, val options: List<String>)
/** One way to merge: a command of the project, or one of GitHub's. */
data class Method(val id: String, val name: String, val command: Boolean, val inputs: List<Typed>)
data class MergeRun(val id: String, val name: String, val state: String, val since: Long, val steps: List<String>, val text: String, val threadId: String) { val on get() = state == "running" }

/** The rules of Crew's board (Crew.Core/Board: HomeView, BoardFilter, BoardGrouping, BoardSort), so that a view means the same here. */
object Views {
    const val ME = "me"; const val NOBODY = "unassigned"; const val GROUP = "group:"; const val NO_EPIC = "No epic"
    val DUE = listOf("overdue" to "Overdue", "today" to "Today", "week" to "Next 7 days", "none" to "No due date")
    val UPDATED = listOf("1" to "Last 24 hours", "7" to "Last 7 days", "30" to "Last 30 days", "-7" to "Not for 7 days", "-30" to "Not for 30 days")
    val GROUPS = listOf("users" to "Person", "status" to "Status", "epic" to "Epic", "none" to "Nothing")
    val SORTS = listOf("updated" to "Last update", "priority" to "Priority", "status" to "Status", "instatus" to "Time in status", "newest" to "Newest")

    private fun List<String>.has(x: String) = any { it.equals(x, true) }
    private fun same(a: List<String>, b: List<String>) = a.map { it.lowercase() }.toSet() == b.map { it.lowercase() }.toSet()

    /** Whether two views show the same; their names aside. */
    fun same(a: View, b: View) = same(a.types, b.types) && same(a.statuses, b.statuses) && same(a.people, b.people) && same(a.priorities, b.priorities) && a.due == b.due && a.updated == b.updated && same(a.epics.map { it.id }, b.epics.map { it.id }) && a.groupBy == b.groupBy && a.sort == b.sort

    /** Who a view shows; null for whoever has an issue at all. Somebody who left doesn't empty the board: then it is the whole team. */
    private fun people(v: View, b: Board, me: String): Set<String> = when {
        ME in v.people -> setOf(me); NOBODY in v.people -> setOf("")
        else -> v.people.flatMap { p -> if (p.startsWith(GROUP)) b.groups.find { it.name.equals(p.removePrefix(GROUP), true) }?.of.orEmpty() else listOf(p) }.filter { it in b.team }.toSet().ifEmpty { b.team.toSet() }
    }
    fun matches(i: Issue, v: View, now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (v.types.isNotEmpty() && !v.types.has(i.type) || v.statuses.isNotEmpty() && !v.statuses.has(i.status) || v.priorities.isNotEmpty() && !v.priorities.has(i.priority)) return false
        // A due day is its midnight in UTC, whatever zone this is; today is the one here.
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate(); val due: LocalDate? = if (i.due == 0L) null else Instant.ofEpochMilli(i.due).atZone(ZoneOffset.UTC).toLocalDate()
        if (!when (v.due) { "overdue" -> due != null && due < today && !done(i); "today" -> due == today; "week" -> due != null && due >= today && due < today.plusDays(7); "none" -> due == null; else -> true }) return false
        if (v.epics.isNotEmpty() && v.epics.none { it.id.equals(i.epic?.id, true) }) return false
        val days = v.updated.toLongOrNull()?.takeIf { n -> UPDATED.any { it.first == "$n" } } ?: return true
        return if (days > 0) i.updated >= now - days * DAY else i.updated < now + days * DAY
    }
    private fun done(i: Issue) = if (i.category.isEmpty()) i.statusKind == "done" else i.category == "done"
    fun show(all: Collection<Issue>, v: View, b: Board, me: String, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<Issue> { val who = people(v, b, me); return sorted(all.filter { it.personId in who && matches(it, v, now, zone) }, v.sort) }

    /** Whether the phone may not have all of it: always here are only my own open issues, and everyone's of the statuses the PC watches. */
    fun needsPc(v: View, b: Board) = v.statuses.isEmpty() || v.statuses.any { s -> b.statuses.find { it.name.equals(s, true) }.let { it == null || it.category == "done" } } || NOBODY in v.people || v.people != listOf(ME) && v.statuses.any { !b.here.has(it) }

    fun sorted(all: List<Issue>, sort: String): List<Issue> { val new = compareByDescending<Issue> { it.updated }; return all.sortedWith(when (sort) {
        "priority" -> compareBy<Issue> { rank(it.priority) }.then(new)
        "status" -> compareBy<Issue> { stage(it) }.thenBy { it.status.lowercase() }.then(new)
        "instatus" -> compareBy<Issue> { if (it.statusSince > 0) it.statusSince else it.updated }.then(new)
        "newest" -> compareByDescending<Issue> { it.key.substringAfterLast('-').toIntOrNull() ?: 0 }.then(new)
        else -> new }) }
    fun rank(priority: String) = when (priority.trim().lowercase()) { "blocker", "highest", "critical" -> 0; "high", "major" -> 1; "medium" -> 2; "low", "minor" -> 3; "lowest", "trivial" -> 4; "" -> 6; else -> 2 }
    private fun stage(i: Issue) = if (i.stage >= 0) i.stage else when (i.statusKind) { "todo" -> 0.0; "doing" -> 2.0; "review" -> 3.0; "done" -> 9.0; else -> 3.5 }

    /** One part of the board: whose, which status or epic it is, and its issues in their order. */
    data class Part(val id: String, val title: String, val issues: List<Issue>)
    fun parts(all: List<Issue>, groupBy: String, me: String, name: (String) -> String): List<Part> = when (groupBy) {
        "status" -> all.groupBy { it.status.trim().lowercase() }.map { (k, l) -> Part(k, l[0].status.trim(), l) }.sortedWith(compareBy<Part>({ when (it.issues[0].category) { "new" -> 0; "done" -> 2; "" -> when (it.issues[0].statusKind) { "todo" -> 0; "done" -> 2; else -> 1 }; else -> 1 } }).thenBy { it.title.lowercase() })
        "epic" -> all.groupBy { it.epic?.id.orEmpty().uppercase() }.map { (k, l) -> Part(k, if (k.isEmpty()) NO_EPIC else l[0].epic!!.name.ifBlank { l[0].epic!!.id }, l) }.sortedWith(compareBy<Part>({ it.id.isEmpty() }, { it.title.lowercase() }, { it.id }))
        "none" -> if (all.isEmpty()) emptyList() else listOf(Part("", "", all))
        else -> all.groupBy { it.personId }.map { (k, l) -> Part(k, name(k), l) }.sortedWith(compareBy({ it.id != me }, { it.id.isEmpty() }, { it.title.lowercase() }, { it.id }))
    }

    /** The filters that are said over the board: the four that narrow it, and what was changed from the view it began with. */
    fun set(v: View, from: View, person: (String) -> String): List<Pair<String, String>> = listOfNotNull(
        if (!same(v.people, from.people)) "people" to people(v, person) else null, if (!same(v.statuses, from.statuses)) "status" to "Status: " + v.statuses.joinToString(", ").ifEmpty { "all" } else null, if (!same(v.types, from.types)) "type" to "Type: " + v.types.joinToString(", ").ifEmpty { "all" } else null,
        if (v.priorities.isNotEmpty()) "priority" to "Priority: " + v.priorities.joinToString(", ") else null, DUE.find { it.first == v.due }?.let { "due" to "Due: " + it.second.lowercase() }, if (v.epics.isNotEmpty()) "epic" to "Epic: " + v.epics.joinToString(", ") { it.name.ifBlank { it.id } } else null, UPDATED.find { it.first == v.updated }?.let { "updated" to "Updated: " + it.second.lowercase() })
    fun people(v: View, person: (String) -> String) = when { ME in v.people -> "Me"; NOBODY in v.people -> "Unassigned"; v.people.isEmpty() -> "Everyone"; else -> v.people.joinToString(", ") { if (it.startsWith(GROUP)) it.removePrefix(GROUP) else person(it) } }
    fun without(v: View, kind: String, from: View) = when (kind) { "people" -> v.copy(people = from.people); "status" -> v.copy(statuses = from.statuses); "type" -> v.copy(types = from.types); "priority" -> v.copy(priorities = emptyList()); "due" -> v.copy(due = ""); "epic" -> v.copy(epics = emptyList()); "updated" -> v.copy(updated = ""); else -> v }

    /** What the PC is asked to look for, and the phone's own id of it: the same filters always have the same one. */
    fun query(v: View): JSONObject = v.json().apply { listOf("id", "name", "groupBy", "sort").forEach(::remove) }
    private fun l(x: List<String>) = x.map { it.lowercase() }.sorted().joinToString("\u0001")
    fun id(v: View): String { val s = listOf(l(v.types), l(v.statuses), l(v.people), l(v.priorities), v.due, l(v.epics.map { it.id }), v.updated).joinToString("\u0002"); return MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(16).joinToString("") { "%02x".format(it) } }
    private const val DAY = 86_400_000L
}
