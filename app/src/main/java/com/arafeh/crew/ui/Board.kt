package com.arafeh.crew.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*

@Composable fun kindColor(kind: String): Color = when (kind) { "doing" -> look.info; "review" -> look.review; "blocked" -> look.bad; "done" -> look.ok; else -> look.quiet }
private val kinds = listOf("todo", "doing", "review", "blocked", "done")

/** A PC without views: the board as it was. */
@Composable private fun BoardBefore() { val s = shell; val w = s.world; val find = rememberFind(); val now = rememberNow(60_000); var part by rememberSaveable { mutableStateOf("all") }; val q = find.value.orEmpty().trim()
    val groups = remember(w.issues, w.people, w.myId, part, q, now / 3_600_000) {
        w.issues.values.filter { i -> (if (q.isNotEmpty()) i.title.contains(q, true) || i.key.contains(q, true) else i.statusKind != "done") && when (part) { "me" -> i.personId == w.myId; "blocked" -> i.statusKind == "blocked"; "due" -> i.statusKind != "done" && s.times.soon(i.due, now); else -> true } }
            .groupBy { it.personId }.toList().sortedWith(compareBy({ it.first != w.myId }, { it.first.isEmpty() }, { w.people[it.first]?.name ?: "\uffff" }))
            .map { (id, list) -> id to list.sortedWith(compareBy({ listOf("blocked", "doing", "review", "todo", "done").indexOf(it.statusKind) }, { if (it.due == 0L) Long.MAX_VALUE else it.due }, { it.key })) }
    }
    Column(Modifier.fillMaxSize()) {
        Head("Board", find)
        Chips(listOf("all" to "Everyone", "me" to "Me", "blocked" to "Blocked", "due" to "Due soon"), part) { part = it }
        LazyColumn(Modifier.weight(1f).appears(w.loaded && (w.issues.isNotEmpty() || !w.arriving)), keptList(w.loaded && (w.issues.isNotEmpty() || !w.arriving)), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (!w.loaded || w.issues.isEmpty() && w.arriving) item("bones") { Arriving { Column { Spacer(Modifier.height(8.dp)); BoneList(6) } } }
            else if (groups.isEmpty()) item("none") { Nothing(if (q.isNotEmpty()) "Nothing found" else if (part == "blocked") "Nothing is blocked" else if (part == "due") "Nothing is due soon" else "No issues", icon = Icon.Board) }
            else groups.forEach { (id, list) ->
                item("person $id", "person") { val p = w.people[id]
                    Row(Modifier.fillMaxWidth().padding(start = 17.dp, end = 20.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (id.isEmpty()) Box(Modifier.size(30.dp).clip(CircleShape).background(look.card2), Alignment.Center) { Sign(Icon.User, 17f, look.quiet) } else Face(p, 30.dp, look.page, w.asOf == null)
                        Say(if (id.isEmpty()) "Unassigned" else p?.short ?: "Somebody", 16f, weight = Semi, lines = 1, modifier = Modifier.weight(1f).padding(start = 9.dp))
                        Say(counts(list), 13f, look.quiet, lines = 1)
                    }
                }
                items(list, { it.key }, { "issue" }) { i -> Box(Modifier.animateItem()) { Part(i === list.first(), i === list.last()) { IssueRow(i, now) } } }
                item("gap $id", "gap") { Spacer(Modifier.height(6.dp)) }
            }
        }
    }
}
/** The board by the PC's own views. What is changed here stays on this phone. */
@Composable fun BoardScreen() { val s = shell; val w = s.world; val b = w.board ?: return BoardBefore(); val find = rememberFind(); val now = rememberNow(60_000); val q = find.value.orEmpty().trim(); var sheet by rememberSaveable { mutableStateOf(false) }
    val pick by s.crew.boardPick.collectAsState(); val changed by s.crew.boardView.collectAsState(); val from = b.views.find { it.id == pick } ?: b.views.find { it.id == b.view } ?: b.views.firstOrNull() ?: View("all", "All")
    val view = changed ?: from; fun set(v: View) = s.crew.board(from.id, if (Views.same(v, from)) null else v)
    val name = { id: String -> if (id.isEmpty()) "Unassigned" else w.people[id]?.short ?: "Somebody" }
    val shown = remember(w.issues, b, view, w.myId, now / 3_600_000) { Views.show(w.issues.values, view, b, w.myId, now) }
    val parts = remember(shown, w.issues, w.people, view.groupBy, q) { val all = if (q.isEmpty()) shown else Views.sorted(w.issues.values.filter { it.title.contains(q, true) || it.key.contains(q, true) }, view.sort); Views.parts(all, view.groupBy, w.myId, name) }
    // Only open issues are always on the phone. For the others the PC looks, and what is here is shown meanwhile.
    val wants = remember(view, b) { Views.needsPc(view, b) }; val id = remember(view) { Views.id(view) }; val found = w.found[id]; val last = w.opened("board", id); LaunchedEffect(id, wants, w.on) { if (wants && w.on) { kotlinx.coroutines.delay(600); s.crew.find(view) } }
    val set = Views.set(view, from, name)
    Column(Modifier.fillMaxSize()) {
        Head("Board", find) { Box { IconButton(Icon.Filter, if (set.isEmpty()) "Filter" else "Filter, ${set.size} set", if (set.isEmpty()) look.quiet else look.accentText, 23f) { sheet = true }
            if (set.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 4.dp).defaultMinSize(17.dp, 17.dp).clip(CircleShape).background(look.accent).padding(horizontal = 4.dp).clearAndSetSemantics { }, Alignment.Center) { Say("${set.size}", 11f, look.onAccent, Bold, 1) } } }
        if (b.views.size > 1) Chips(b.views.map { it.id to it.name.ifEmpty { "View" } }, from.id) { s.crew.board(it, null) }
        Soft(set.ifEmpty { null }) { set -> Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { set.forEach { (kind, text) -> key(kind) { Box(Modifier.heightIn(min = 48.dp).tap(says = "Remove") { set(Views.without(view, kind, from)) }, Alignment.Center) {
            Row(Modifier.widthIn(max = 300.dp).heightIn(min = 32.dp).clip(RoundedCornerShape(8.dp)).background(look.soft(look.info)).padding(start = 12.dp, end = 10.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Say(text, 13f, look.info, Semi, 1, Modifier.weight(1f, false)); Sign(Icon.Close, 13f, look.info) } } } } } }
        if (wants && q.isEmpty() && w.loaded) when {
            w.on && (last?.step?.open == true || found == null && last?.step?.bad != true) -> Part("Looking for the rest on your PC", live = true); w.on && last?.step?.bad == true -> Part(last.text.ifEmpty { "Your PC couldn't look for the rest" })
            !w.on -> Part(offTitle(w) + if (found == null) ", so this is only a part" else ", as of ${s.times.since(found.at, now)}")
        }
        LazyColumn(Modifier.weight(1f).appears(w.loaded && (w.issues.isNotEmpty() || !w.arriving)), keptList(w.loaded && (w.issues.isNotEmpty() || !w.arriving)), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (!w.loaded || w.issues.isEmpty() && w.arriving) item("bones") { Arriving { Column { Spacer(Modifier.height(8.dp)); BoneList(6) } } }
            else if (parts.isEmpty()) item("none") { if (q.isEmpty() && set.isNotEmpty()) Nothing("Nothing fits these filters", icon = Icon.Board, button = "Clear") { set(from) } else Nothing(if (q.isNotEmpty()) "Nothing found" else "No issues", icon = Icon.Board) }
            else parts.forEach { p ->
                if (view.groupBy != "none") item("part ${p.id}", "part") { Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(start = 17.dp, end = 20.dp, top = 10.dp, bottom = 10.dp).semantics(true) { heading() }, verticalAlignment = Alignment.CenterVertically) {
                    when (view.groupBy) { "users" -> if (p.id.isEmpty()) Box(Modifier.size(30.dp).clip(CircleShape).background(look.card2), Alignment.Center) { Sign(Icon.User, 17f, look.quiet) } else Face(w.people[p.id], 30.dp, look.page, w.asOf == null); "status" -> Box(Modifier.padding(start = 4.dp).size(10.dp).clip(CircleShape).background(kindColor(p.issues[0].statusKind))); else -> Sign(Icon.Bolt, 18f, look.quiet) }
                    Say(p.title, 16f, weight = Semi, lines = 1, modifier = Modifier.weight(1f).padding(start = 9.dp, end = 10.dp)); Say(if (view.groupBy == "users") counts(p.issues) else "${p.issues.size}", 13f, look.quiet, lines = 1) } }
                else item("top") { Spacer(Modifier.height(8.dp)) }
                items(p.issues, { it.key }, { "issue" }) { i -> Box(Modifier.animateItem()) { Part(i === p.issues.first(), i === p.issues.last()) { IssueRow(i, now, view.groupBy == "status") } } }
                item("gap ${p.id}", "gap") { Spacer(Modifier.height(6.dp)) }
            }
            if (found?.more == true && q.isEmpty() && parts.isNotEmpty()) item("more") { Say("Only the newest are here. The rest is on your PC.", 13f, look.faint, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(20.dp)) }
        }
    }
    if (sheet) FilterSheet(b, from, view, shown.size, ::set) { sheet = false }
}
/** One line about how much of the board is here. */
@Composable private fun Part(text: String, live: Boolean = false) = Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (live) LiveDot(look.info) else Sign(Icon.Pc, 16f, look.warn); Say(text, 13f, look.quiet, lines = 2) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun FilterSheet(b: Board, from: View, v: View, count: Int, set: (View) -> Unit, close: () -> Unit) { val s = shell; val w = s.world; var page by rememberSaveable { mutableStateOf("") }; val name = { id: String -> if (id == w.myId) "Me" else w.people[id]?.short ?: "Somebody" }
    fun List<String>.flip(x: String) = if (any { it.equals(x, true) }) filter { !it.equals(x, true) } else this + x
    fun List<String>.has(x: String): Boolean = any { it.equals(x, true) }
    val titles = listOf("people" to "People", "status" to "Status", "type" to "Type", "priority" to "Priority", "due" to "Due date", "epic" to "Epic", "updated" to "Last update", "group" to "Group by", "sort" to "Sort by")
    // Back leaves a page of the sheet first, and then the sheet.
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), containerColor = look.card, contentColor = look.text, tonalElevation = 0.dp, scrimColor = look.scrim,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(CircleShape).background(look.faint)) }) { androidx.activity.compose.BackHandler(page.isNotEmpty()) { page = "" }
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = if (page.isEmpty()) 24.dp else 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (page.isNotEmpty()) IconButton(Icon.Back, "Back") { page = "" }; Say(titles.find { it.first == page }?.second ?: "Filter", 19f, weight = Bold, modifier = Modifier.weight(1f).padding(start = if (page.isEmpty()) 0.dp else 4.dp).semantics { heading() })
            when (page) { "" -> if (!Views.same(v, from)) TextBtn("Clear") { set(from) }; "people" -> if (v.people.isNotEmpty()) TextBtn("Everyone") { set(v.copy(people = emptyList())) }; "status" -> if (v.statuses.isNotEmpty()) TextBtn("All") { set(v.copy(statuses = emptyList())) }; "type" -> if (v.types.isNotEmpty()) TextBtn("All") { set(v.copy(types = emptyList())) }
                "priority" -> if (v.priorities.isNotEmpty()) TextBtn("All") { set(v.copy(priorities = emptyList())) }; "epic" -> if (v.epics.isNotEmpty()) TextBtn("All") { set(v.copy(epics = emptyList())) } }
        }
        LazyColumn(Modifier.weight(1f, false).fillMaxWidth(), contentPadding = PaddingValues(bottom = 8.dp)) { when (page) {
            "" -> items(titles, { it.first }) { (id, title) -> val value = when (id) { "people" -> Views.people(v, name); "status" -> v.statuses.joinToString(", "); "type" -> v.types.joinToString(", "); "priority" -> v.priorities.joinToString(", "); "due" -> Views.DUE.find { it.first == v.due }?.second.orEmpty(); "epic" -> v.epics.joinToString(", ") { it.name.ifBlank { it.id } }
                    "updated" -> Views.UPDATED.find { it.first == v.updated }?.second.orEmpty(); "group" -> Views.GROUPS.find { it.first == v.groupBy }?.second.orEmpty(); else -> Views.SORTS.find { it.first == v.sort }?.second.orEmpty() }; val any = value.isEmpty() || id == "people" && v.people.isEmpty()
                if (id == "group") Rule(24.dp, 24.dp)
                Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).tap { page = id }.padding(start = 24.dp, end = 20.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Sign(when (id) { "people" -> Icon.User; "status" -> Icon.Move; "type" -> Icon.Task; "priority" -> Icon.Up; "due" -> Icon.Calendar; "epic" -> Icon.Bolt; "updated" -> Icon.Clock; "group" -> Icon.Board; else -> Icon.List }, 20f, look.quiet)
                    Say(title, 16f, weight = FontWeight.Medium, lines = 1, modifier = Modifier.padding(start = 16.dp, end = 16.dp)); Say(value.ifEmpty { if (id == "due" || id == "updated") "Any time" else "All" }, 15f, if (any) look.faint else look.text, lines = 1, align = TextAlign.End, modifier = Modifier.weight(1f).padding(end = 8.dp)); Sign(Icon.Next, 16f, look.faint) } }
            "people" -> { val alone = listOf(Views.ME, Views.NOBODY); fun one(x: String) = set(v.copy(people = (v.people - alone.toSet()).flip(x)))
                item { PickRow("Everyone", v.people.isEmpty()) { set(v.copy(people = emptyList())) } }; item { PickRow("Me", Views.ME in v.people) { set(v.copy(people = listOf(Views.ME))) } }; item { PickRow("Unassigned", Views.NOBODY in v.people) { set(v.copy(people = listOf(Views.NOBODY))) } }
                if (b.groups.isNotEmpty()) item { Section("Groups") }; items(b.groups, { "g " + it.name }) { g -> TickRow(g.name, v.people.has(Views.GROUP + g.name), sub = g.of.filter { it in b.team }.joinToString(", ", transform = name)) { one(Views.GROUP + g.name) } }
                item { Section("Team") }; items(b.team.distinct().sortedBy { w.people[it]?.name ?: "\uffff" }, { it }) { id -> val p = w.people[id]; TickRow(p?.name ?: "Somebody", v.people.has(id), lead = { Face(p?.name ?: "?", id, 32.dp) }) { one(id) } } }
            "status" -> { items(b.statusFilters, { "f " + it.name }) { f -> PickRow(f.name, f.of.map { it.lowercase() }.toSet() == v.statuses.map { it.lowercase() }.toSet(), sub = f.of.joinToString(", "), lead = { Sign(Icon.Filter, 18f, look.quiet) }) { set(v.copy(statuses = f.of)) } }
                if (b.statusFilters.isNotEmpty()) item { Rule(24.dp, 24.dp) }; items((b.statuses + v.statuses.filter { x -> b.statuses.none { it.name.equals(x, true) } }.map { Stage(it, "", "", 0.0) }), { it.name }) { x -> TickRow(x.name, v.statuses.has(x.name), kindColor(x.kind)) { set(v.copy(statuses = v.statuses.flip(x.name))) } } }
            "type" -> items((b.types + v.types).distinctBy { it.lowercase() }, { it }) { x -> TickRow(x, v.types.has(x)) { set(v.copy(types = v.types.flip(x))) } }
            "priority" -> items((b.priorities + v.priorities).distinctBy { it.lowercase() }, { it }) { x -> TickRow(x, v.priorities.has(x)) { set(v.copy(priorities = v.priorities.flip(x))) } }
            "epic" -> { val all = (v.epics + b.epics).distinctBy { it.id }.sortedBy { it.name.lowercase() }; if (all.isEmpty()) item { Nothing("No epics") }; items(all, { it.id }) { e -> val on = v.epics.any { it.id == e.id }; TickRow(e.name.ifBlank { e.id }, on, sub = e.id) { set(v.copy(epics = if (on) v.epics.filter { it.id != e.id } else v.epics + e)) } } }
            "due" -> items(listOf("" to "Any time") + Views.DUE, { it.first }) { (id, n) -> PickRow(n, v.due == id) { set(v.copy(due = id)); page = "" } }
            "updated" -> items(listOf("" to "Any time") + Views.UPDATED, { it.first }) { (id, n) -> PickRow(n, v.updated == id) { set(v.copy(updated = id)); page = "" } }
            "group" -> items(Views.GROUPS, { it.first }) { (id, n) -> PickRow(n, v.groupBy == id) { set(v.copy(groupBy = id)); page = "" } }
            else -> items(Views.SORTS, { it.first }) { (id, n) -> PickRow(n, v.sort == id) { set(v.copy(sort = id)); page = "" } }
        } }
        Btn(if (count == 1) "Show 1 issue" else "Show $count issues", true, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), 54.dp, act = close)
    }
}
/** What matters most about somebody's issues: "1 blocked", or else "2 in progress". */
private fun counts(list: List<Issue>): String { for ((kind, name) in listOf("blocked" to "blocked", "doing" to "in progress", "review" to "in review", "todo" to "to do")) { val n = list.count { it.statusKind == kind }; if (n > 0) return "$n $name" }; return "${list.size} done" }

@Composable private fun IssueRow(i: Issue, now: Long, person: Boolean = false) { val s = shell; val due = if (i.statusKind == "done") null else s.times.due(i.due, now)
    Column(Modifier.fillMaxWidth().heightIn(min = 76.dp).tap { s.go(Route("issue", i.key)) }.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            KeyName(i.key, i.typeKind); if (due != null) Say(due.first, 13f, if (due.second) look.bad else look.warn, FontWeight.Medium, 1, Modifier.padding(start = 10.dp))
            Spacer(Modifier.weight(1f).widthIn(min = 8.dp)); if (person) Word(if (i.personId.isEmpty()) "Nobody" else s.person(i.personId)?.short ?: "Somebody", look.quiet) else Word(i.status.ifEmpty { "?" }, kindColor(i.statusKind))
        }
        Say(i.title, 15f, weight = FontWeight.Medium, lines = 2, modifier = Modifier.padding(top = 4.dp), height = 20f)
    }
}

// ---------------- one issue ----------------

@Composable fun IssueScreen(key: String, begin: String) { val s = shell; val w = s.world; val i = w.issues[key]; val text = w.texts[key]; val now = rememberNow()
    val fetch = rememberFetch("issueText", key, text != null, i != null && i.personId == w.myId && i.statusKind != "done")
    var write by rememberSaveable { mutableStateOf(begin) }; var move by rememberSaveable { mutableStateOf(false) }; var assign by rememberSaveable { mutableStateOf(false) }
    val comments = remember(w.comments, key) { w.comments.values.filter { it.issueKey == key }.sortedBy { it.at } }
    val sent = w.of("issue|$key", Act.IssueComment).filter { r -> r.step.open || r.step.bad || r.step == Step.Done && now - r.endedAt < Request.SETTLE && comments.none { it.personId == w.myId && it.at >= r.madeAt - 120_000 && it.text.trim() == r.arg("text").trim() } }
    val ready = if (text == null) fetch !is Fetch.Loading else isRead(text.text, text.pictures, Source.Description)
    val changes = w.of("issue|$key", Act.IssueMove, Act.IssueAssign).filter { it.step.open || it.step.bad }
    Column(Modifier.fillMaxSize()) {
        Bar(key, i?.let { w.jira[it.project]?.name ?: it.project } ?: "", listOf("Ask Claude" to { s.go(Route("talk", "", "$key: ${i?.title.orEmpty()}")) }, "Copy the key" to { s.copy(key) }, "Get it again" to { s.crew.open("issueText", key, force = true) }))
        Column(Modifier.weight(1f).verticalScroll(keptScroll(i != null && ready)).padding(bottom = 20.dp)) {
            if (i == null && w.loaded) Missing(fetch, "issueText", key) { Bones(Modifier.padding(20.dp), listOf(.8f, .4f, 1f, .7f)) }
            if (i != null) {
                Say(i.title, 21f, weight = Bold, height = 28f, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    Fact("Status", i.status, kindColor(i.statusKind), Modifier.weight(1f), changes.any { it.act == Act.IssueMove && it.step.open }) { move = true }
                    Fact("Assignee", if (i.personId.isEmpty()) "Nobody" else w.people[i.personId]?.short ?: "Somebody else", look.text, Modifier.weight(1f), changes.any { it.act == Act.IssueAssign && it.step.open }) { assign = true }
                }
                changes.forEach { if (slow(it)) WaitLine(it, Modifier.padding(horizontal = 20.dp), named = true) }
                Label("Description")
                if (text == null) Missing(fetch, "issueText", key) { Bones(Modifier.padding(horizontal = 20.dp)) } else if (!ready) Bones(Modifier.padding(horizontal = 20.dp))
                else Column(Modifier.appears(ready)) {
                    if (text.text.isBlank() && text.pictures.isEmpty()) Say("No description", 15f, look.faint, modifier = Modifier.padding(horizontal = 20.dp)) else Rich(text.text, Modifier.padding(horizontal = 20.dp), from = Source.Description, pictures = text.pictures)
                }
                Label("Comments", if (comments.isEmpty()) null else "${comments.size}")
                if (comments.isEmpty() && sent.isEmpty()) { if (text == null && fetch is Fetch.Loading) Bones(Modifier.padding(horizontal = 20.dp), listOf(.4f, .8f)) else Say("No comments", 15f, look.faint, modifier = Modifier.padding(horizontal = 20.dp)) }
                comments.forEach { c -> key(c.id) { CommentRow(c.who.ifEmpty { w.people[c.personId]?.name.orEmpty() }, c.personId, s.times.list(c.at, now), c.text, c.pictures) {} } }
                sent.forEach { r -> key(r.id) { CommentRow(w.me?.name.orEmpty(), w.myId, "", r.arg("text")) { if (slow(r)) WaitLine(r) } } }
            }
        }
        if (i != null) WriteBar(write, { write = it }, "Comment", write.isNotBlank(), above = { Mentions(write) { write = it } }) { if (s.send(Wishes.comment(key, write.trim())) != null) write = "" }
    }
    if (move && i != null) MoveSheet(i, text, fetch) { move = false }
    if (assign) AssignSheet(key) { assign = false }
}
@Composable private fun Label(text: String, end: String? = null) = Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 9.dp)) { Say(text, 14f, look.quiet, Semi, modifier = Modifier.weight(1f)); if (end != null) Say(end, 14f, look.quiet) }
@Composable private fun Fact(name: String, value: String, color: Color, modifier: Modifier, busy: Boolean, act: () -> Unit) = Row(modifier.heightIn(min = 62.dp).tap(androidx.compose.foundation.shape.RoundedCornerShape(14.dp), "Change", act = act).background(look.card).padding(start = 16.dp, end = 13.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically) { Say(name, 12.5f, look.quiet); if (busy) { Spacer(Modifier.width(7.dp)); LiveDot(look.accentText, 7.dp) } }; Say(value, 16f, color, Semi, 1, Modifier.changes(value)) }; Sign(Icon.Down, 18f, look.quiet)
}
@Composable private fun CommentRow(who: String, id: String, at: String, text: String, pictures: List<Pic> = emptyList(), under: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp)) {
    Face(who, id.ifEmpty { who }, 28.dp)
    Column(Modifier.padding(start = 10.dp)) { Row(Modifier.heightIn(min = 24.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Say(who.substringBefore(' '), 14.5f, weight = Semi, lines = 1); Say(at, 12.5f, look.faint) }; Rich(text, height = 21f, from = Source.Comment, pictures = pictures); under() }
}

@Composable private fun MoveSheet(i: Issue, text: IssueText?, fetch: Fetch, close: () -> Unit) { val s = shell
    Sheet("Move ${i.key}", close) {
        if (text == null) Missing(fetch, "issueText", i.key) { Bones(Modifier.padding(24.dp), listOf(.4f, .5f, .35f)) }
        else {
            val all = (text.moves.filter { it.to.ifEmpty { it.name } != i.status }.map { it to (it.to.ifEmpty { it.name } to it.kind) } + (null to (i.status to i.statusKind))).sortedBy { kinds.indexOf(it.second.second) }
            all.forEach { (m, to) -> PickRow(to.first, m == null, kindColor(to.second)) { if (m != null) s.send(Wishes.move(i.key, m)); close() } }
            if (text.moves.isEmpty()) Say("It can't be moved from here.", 14f, look.quiet, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        }
    }
}
@Composable fun AssignSheet(key: String, close: () -> Unit) { val s = shell; val now = s.world.issues[key]?.personId
    PeopleSheet("Assign $key", now, "Nobody", s.world.workers, close) { p -> if (p?.id.orEmpty() != now) s.send(Wishes.assign(key, p)); close() }
}
/** People to finish an "@" with. */
@Composable fun ColumnScope.Mentions(text: String, set: (String) -> Unit) { val w = shell.world; val at = Regex("(^|\\s)@([\\p{L}]{0,20})$").find(text) ?: return; val q = at.groupValues[2]
    val people = w.workers.filter { it.id != w.myId && it.name.startsWith(q, true) && !it.short.equals(q, true) }.sortedBy { it.name }.take(12); if (people.isEmpty()) return
    PeopleChips(people, null, Modifier.padding(top = 8.dp)) { set(text.dropLast(q.length) + it.short + " ") }
}
