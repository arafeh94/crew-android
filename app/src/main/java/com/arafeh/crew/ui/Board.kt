package com.arafeh.crew.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*

@Composable fun kindColor(kind: String): Color = when (kind) { "doing" -> look.info; "review" -> look.review; "blocked" -> look.bad; "done" -> look.ok; else -> look.quiet }
private val kinds = listOf("todo", "doing", "review", "blocked", "done")

@Composable fun BoardScreen() { val s = shell; val w = s.world; val find = rememberFind(); val now = rememberNow(60_000); var part by rememberSaveable { mutableStateOf("all") }; val q = find.value.orEmpty().trim()
    val groups = remember(w.issues, w.people, w.myId, part, q, now / 3_600_000) {
        w.issues.values.filter { i -> (if (q.isNotEmpty()) i.title.contains(q, true) || i.key.contains(q, true) else i.statusKind != "done") && when (part) { "me" -> i.personId == w.myId; "blocked" -> i.statusKind == "blocked"; "due" -> i.statusKind != "done" && s.times.soon(i.due, now); else -> true } }
            .groupBy { it.personId }.toList().sortedWith(compareBy({ it.first != w.myId }, { it.first.isEmpty() }, { w.people[it.first]?.name ?: "\uffff" }))
            .map { (id, list) -> id to list.sortedWith(compareBy({ listOf("blocked", "doing", "review", "todo", "done").indexOf(it.statusKind) }, { if (it.due == 0L) Long.MAX_VALUE else it.due }, { it.key })) }
    }
    Column(Modifier.fillMaxSize()) {
        Head("Board", find)
        Chips(listOf("all" to "Everyone", "me" to "Me", "blocked" to "Blocked", "due" to "Due soon"), part) { part = it }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (!w.loaded || w.issues.isEmpty() && w.arriving) item("bones") { Spacer(Modifier.height(8.dp)); BoneList(6) }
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
/** What matters most about somebody's issues: "1 blocked", or else "2 in progress". */
private fun counts(list: List<Issue>): String { for ((kind, name) in listOf("blocked" to "blocked", "doing" to "in progress", "review" to "in review", "todo" to "to do")) { val n = list.count { it.statusKind == kind }; if (n > 0) return "$n $name" }; return "${list.size} done" }

@Composable private fun IssueRow(i: Issue, now: Long) { val s = shell; val due = if (i.statusKind == "done") null else s.times.due(i.due, now)
    Column(Modifier.fillMaxWidth().heightIn(min = 76.dp).tap { s.go(Route("issue", i.key)) }.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            KeyName(i.key, i.typeKind); if (due != null) Say(due.first, 13f, if (due.second) look.bad else look.warn, FontWeight.Medium, 1, Modifier.padding(start = 10.dp))
            Spacer(Modifier.weight(1f).widthIn(min = 8.dp)); Word(i.status.ifEmpty { "?" }, kindColor(i.statusKind))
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
    val changes = w.of("issue|$key", Act.IssueMove, Act.IssueAssign).filter { it.step.open || it.step.bad }
    Column(Modifier.fillMaxSize()) {
        Bar(key, i?.let { w.jira[it.project]?.name ?: it.project } ?: "", listOf("Ask Claude" to { s.go(Route("talk", "", "$key: ${i?.title.orEmpty()}")) }, "Copy the key" to { s.copy(key) }, "Get it again" to { s.crew.open("issueText", key, force = true) }))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            if (i == null && w.loaded) { if (fetch is Fetch.Loading) Bones(Modifier.padding(20.dp), listOf(.8f, .4f, 1f, .7f)) else Missing(fetch, "issueText", key) {} }
            if (i != null) {
                Say(i.title, 21f, weight = Bold, height = 28f, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    Fact("Status", i.status, kindColor(i.statusKind), Modifier.weight(1f)) { move = true }
                    Fact("Assignee", if (i.personId.isEmpty()) "Nobody" else w.people[i.personId]?.short ?: "Somebody else", look.text, Modifier.weight(1f)) { assign = true }
                }
                changes.forEach { if (slow(it)) WaitLine(it, Modifier.padding(horizontal = 20.dp), named = true) }
                Label("Description")
                if (text == null) Missing(fetch, "issueText", key) { Bones(Modifier.padding(horizontal = 20.dp)) }
                else {
                    if (text.text.isBlank() && text.pictures.isEmpty()) Say("No description", 15f, look.faint, modifier = Modifier.padding(horizontal = 20.dp)) else Placed(text.text, text.pictures, 20.dp)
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
@Composable private fun Fact(name: String, value: String, color: Color, modifier: Modifier, act: () -> Unit) = Row(modifier.heightIn(min = 62.dp).tap(androidx.compose.foundation.shape.RoundedCornerShape(14.dp), "Change", act = act).background(look.card).padding(start = 16.dp, end = 13.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Say(name, 12.5f, look.quiet); Say(value, 16f, color, Semi, 1) }; Sign(Icon.Down, 18f, look.quiet)
}
@Composable private fun CommentRow(who: String, id: String, at: String, text: String, pictures: List<Pic> = emptyList(), under: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp)) {
    Face(who, id.ifEmpty { who }, 28.dp)
    Column(Modifier.padding(start = 10.dp)) { Row(Modifier.heightIn(min = 24.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Say(who.substringBefore(' '), 14.5f, weight = Semi, lines = 1); Say(at, 12.5f, look.faint) }; Placed(text, pictures, 0.dp, 21f); under() }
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
/** Words with their pictures where the issue has them. */
@Composable private fun Placed(text: String, pictures: List<Pic>, side: androidx.compose.ui.unit.Dp, height: Float = 22f) { val parts = remember(text, pictures) { placed(text, pictures) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { parts.forEach { (words, pics) -> if (words.isNotBlank()) Rich(words, Modifier.padding(horizontal = side), height = height); PictureRow(pics, side = side) } }
}
/** People to finish an "@" with. */
@Composable fun ColumnScope.Mentions(text: String, set: (String) -> Unit) { val w = shell.world; val at = Regex("(^|\\s)@([\\p{L}]{0,20})$").find(text) ?: return; val q = at.groupValues[2]
    val people = w.workers.filter { it.id != w.myId && it.name.startsWith(q, true) && !it.short.equals(q, true) }.sortedBy { it.name }.take(12); if (people.isEmpty()) return
    PeopleChips(people, null, Modifier.padding(top = 8.dp)) { set(text.dropLast(q.length) + it.short + " ") }
}
