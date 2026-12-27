package com.arafeh.crew.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*

@Composable fun InboxScreen() {
    val s = shell; val w = s.world; val find = rememberFind(); val now = rememberNow()
    var clockIn by rememberSaveable { mutableStateOf(false) }; var assign by rememberSaveable { mutableStateOf<String?>(null) }
    val cards = remember(w.cards) { w.cards.values.toList() }
    val days = remember(w.activity, now / 60_000) { w.activity.values.sortedByDescending { it.at }.groupBy { s.times.day(it.at) }.toList() }
    val waiting = w.requests.filter { !it.act.quiet && it.step.open && !it.act.needsPc }
    Column(Modifier.fillMaxSize()) {
        Head("Inbox", find)
        if (!find.value.isNullOrBlank()) SearchAll(find.value!!.trim())
        else LazyColumn(Modifier.weight(1f).appears(w.loaded && (w.me != null || !w.arriving)), keptList(w.loaded && (w.me != null || !w.arriving)), PaddingValues(top = 8.dp, bottom = 96.dp)) {
            item("top") { Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) { when {
                !w.loaded || w.me == null && (w.arriving || w.reach == Reach.On || w.reach == Reach.Checking) -> Arriving { Panel(Modifier.late()) { Column(Modifier.padding(18.dp), Arrangement.spacedBy(20.dp)) { Bones(lines = listOf(.5f, .3f)); Bones(lines = listOf(.6f, .4f)); Bones(lines = listOf(.5f)) } } }
                w.pc == null -> NoPcCard()
                w.reach == Reach.Off || w.reach == Reach.NoInternet -> OffCard(now)
                else -> ClockCard(now) { clockIn = true }
            } } }
            items(waiting, { "wait " + it.id }) { if (slow(it)) WaitCard(it, Modifier.animateItem().padding(horizontal = 16.dp).padding(bottom = 10.dp)) }
            if (!w.loaded || w.me == null && w.arriving) item("bones") { Arriving { Column { Section("For you"); BoneList(3, tall = 120.dp) } } }
            else {
                if (cards.isNotEmpty()) item("for you") { Section("For you") }
                items(cards, { "card " + it.id }, { "card" }) { c -> InboxCard(c, Modifier.animateItem().padding(horizontal = 16.dp).padding(bottom = 10.dp)) { assign = c.issueKey } }
                days.forEach { (d, list) ->
                    item("day $d") { Section(s.times.day(d, s.times.day(now)), Modifier.animateItem()) }
                    items(list, { "at " + it.id }, { "activity" }) { ActivityRow(it, Modifier.animateItem()) }
                }
                if (cards.isEmpty() && days.isEmpty() && w.pc != null) item("empty") { Nothing("Nothing waits for you", icon = Icon.Inbox) }
            }
        }
    }
    if (clockIn) ClockInSheet { clockIn = false }
    assign?.let { AssignSheet(it) { assign = null } }
}

@Composable private fun ClockCard(now: Long, clockIn: () -> Unit) { val s = shell; val w = s.world; val me = w.me
    Panel {
        val c = me?.clock ?: Clock("out", 0, ""); val moving = w.going["me|me"]?.step?.open == true; val can = w.on && !moving && me?.clockReady != false; val place = c.place.ifEmpty { me?.place.orEmpty() }
        Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(start = 16.dp, end = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Box(Modifier.width(20.dp), Alignment.Center) { if (c.state == "out") Sign(Icon.Clock, 22f, look.quiet) else Box(Modifier.size(12.dp).clip(CircleShape).fill(if (c.state == "in") look.ok else look.warn)) }
            val since = if (c.since > 0) Times.span(now - c.since) else ""
            Column(Modifier.weight(1f).padding(start = 4.dp).then(if (c.state == "out") Modifier.tap(RoundedCornerShape(8.dp), "Choose the place", on = can, act = clockIn) else Modifier)) {
                Say(when (c.state) { "in" -> listOf(place, since).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { "Clocked in" }; "break" -> "On break, $since".removeSuffix(", "); else -> "Not clocked in" }, 15.5f, weight = Semi, lines = 2, modifier = Modifier.changes(c.state))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (moving) { LiveDot(look.accentText); Spacer(Modifier.width(7.dp)) }; Say(when { moving -> "Sending"; me?.clockReady == false -> "Not ready on your PC"; c.state == "out" -> place.ifEmpty { "Choose a place" }; c.since == 0L -> ""; c.state == "in" -> "In since ${s.times.since(c.since, now)}"; else -> "Since ${s.times.since(c.since, now)}" }, 13f, look.quiet, lines = 1)
                    if (c.state == "out" && !moving && me?.clockReady != false) Sign(Icon.Down, 14f, look.quiet, modifier = Modifier.padding(start = 5.dp))
                }
            }
            when {
                me?.clockReady == false -> Btn("Teams") { s.teams() }
                c.state == "in" -> { Btn("Break", on = can) { s.send(Wishes.clockBreak()) }; Btn("Out", on = can) { s.send(Wishes.clockOut()) } }
                c.state == "break" -> { Btn("Back", true, on = can) { s.send(Wishes.clockBack()) }; Btn("Out", on = can) { s.send(Wishes.clockOut()) } }
                else -> Btn("Clock in", true, on = can, act = clockIn)
            }
        }
        NextMeeting(now); TeamRow()
    }
}
/** The meeting that is on, or the next one of today. */
fun nextMeeting(w: World, times: Times, now: Long) = w.meetings.values.filter { !it.cancelled && !it.allDay && it.answer != "declined" && it.to > now && times.day(it.from) == times.day(now) }.minByOrNull { it.from }

@Composable private fun NextMeeting(now: Long) { val s = shell; val m = nextMeeting(s.world, s.times, now) ?: return
    Rule()
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).tap { s.go(Route("calendar", m.id)) }.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Sign(Icon.Calendar, 21f, look.quiet)
        Column(Modifier.weight(1f).padding(start = 3.dp)) { Say(m.title, 15.5f, weight = FontWeight.Medium, lines = 1); Say(if (m.from <= now) "Now, until ${s.times.clock(m.to)}" else "${Times.until(m.from - now)}, ${Times.span(m.to - m.from)}", 13f, look.quiet, lines = 1) }
        if (Markdown.safe(m.join) != null) Btn("Join", tall = 40.dp) { s.link(m.join) }
    }
}
@Composable private fun TeamRow() { val s = shell; val w = s.world; if (w.people.isEmpty()) return
    val off = w.asOf; val online = w.team.count { it.state == "in" }; val away = w.team.count { it.state == "break" }
    val faces = remember(w.people, w.myId) { w.team.filter { it.id != w.myId }.sortedWith(compareBy({ order(it.state) }, { it.name })).take(3) }
    Rule()
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).tap(says = "Team") { s.go(Route("team")) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) { faces.forEach { Box(Modifier.clip(CircleShape).background(look.card).padding(2.dp)) { Face(it.name, it.id, 26.dp) } } }
        Spacer(Modifier.width(12.dp))
        Say(if (w.team.all { it.state.isEmpty() }) "${w.team.size} people" else "$online online", 15f, if (off == null && online > 0) look.ok else look.quiet, Semi, 1)
        if (off != null) Say("as of ${s.times.since(off, System.currentTimeMillis())}", 15f, look.faint, lines = 1, modifier = Modifier.padding(start = 6.dp))
        else if (away > 0) Say("$away on break", 15f, look.warn, FontWeight.Medium, 1, Modifier.padding(start = 10.dp))
        Spacer(Modifier.weight(1f)); Sign(Icon.Next, 17f, look.faint)
    }
}
private fun order(state: String) = when (state) { "in" -> 0; "break" -> 1; else -> 2 }

@Composable private fun OffCard(now: Long) { val s = shell; val w = s.world; val c = w.me?.clock
    Panel(round = 14.dp, border = true) {
        Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(horizontal = 15.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Sign(Icon.Pc, 22f, look.warn)
            Column(Modifier.padding(start = 13.dp)) { Say(offTitle(w), 15f, weight = Semi); Say("Seen ${w.pc?.seenAt?.let { s.times.since(it, now) }}. You can still read everything.", 13f, look.quiet) } }
        Rule()
        Row(Modifier.fillMaxWidth().heightIn(min = 57.dp).tap(says = "Open Teams") { s.teams() }.padding(horizontal = 15.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Sign(Icon.Clock, 21f, look.quiet)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Say(when (c?.state) { "in" -> "Clocked in since ${s.times.since(c.since, now)}"; "break" -> "On break since ${s.times.since(c.since, now)}"; else -> "Not clocked in" }, 15f, weight = FontWeight.Medium, lines = 1)
                Say(when (c?.state) { "in" -> "To take a break or clock out, use Teams"; "break" -> "To come back or clock out, use Teams"; else -> "To clock in, use Teams" }, 13f, look.quiet, lines = 1)
            } }
        NextMeeting(now); TeamRow()
    }
}
@Composable private fun NoPcCard() { val w = shell.world
    Panel(round = 14.dp, border = true) { Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Sign(Icon.Pc, 22f, look.quiet)
        Column(Modifier.padding(start = 13.dp)) { Say(if (w.reach == Reach.NoInternet) "No internet" else "Waiting for your PC", 15f, weight = Semi); Say("In Crew on your PC: Settings, Phone", 13f, look.quiet) } } }
}

@Composable private fun InboxCard(c: Card, modifier: Modifier, assign: () -> Unit) { val s = shell; val w = s.world; val i = w.issues[c.issueKey]; val who = w.people[c.personId]
    Panel(modifier, act = if (c.issueKey.isEmpty()) null else ({ s.go(Route("issue", c.issueKey)) })) { Column(Modifier.padding(16.dp)) {
        if (c.issueKey.isNotEmpty() || who != null) Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) { if (c.issueKey.isNotEmpty()) KeyName(c.issueKey, i?.typeKind); Spacer(Modifier.weight(1f)); if (who != null) Face(who.name, who.id, 28.dp) }
        Say(c.title, 16f, weight = Semi, lines = 3, modifier = Modifier.padding(top = 2.dp), height = 21f)
        if (c.why.isNotEmpty()) Say(c.why, 14f, look.quiet, lines = 4, modifier = Modifier.padding(top = 4.dp), height = 19f)
        Row(Modifier.padding(top = 9.dp), Arrangement.spacedBy(8.dp)) {
            val wide = Modifier.widthIn(min = 96.dp)
            when {
                c.reply.isNotEmpty() && c.issueKey.isNotEmpty() -> Btn("Reply", true, Modifier.widthIn(min = 112.dp)) { s.go(Route("issue", c.issueKey, c.reply)) }
                i != null && i.personId.isEmpty() -> Btn("Assign", true, Modifier.widthIn(min = 112.dp), act = assign)
                c.issueKey.isNotEmpty() -> Btn("Open", true, Modifier.widthIn(min = 112.dp)) { s.go(Route("issue", c.issueKey)) }
            }
            Btn("Done", modifier = wide) { s.send(Wishes.cardDone(c)) }
        }
    } }
}
@Composable fun KeyName(key: String, kind: String?) = Row(verticalAlignment = Alignment.CenterVertically) {
    when (kind) { "bug" -> Sign(Icon.Bug, 17f, look.bad); "story" -> Sign(Icon.Story, 17f, look.ok); else -> Sign(Icon.Task, 17f, look.info) }
    Say(key, 13f, look.quiet, Semi, 1, Modifier.padding(start = 6.dp))
}
@Composable private fun ActivityRow(a: Activity, modifier: Modifier) { val s = shell
    Row(modifier.fillMaxWidth().heightIn(min = 62.dp).tap(on = a.issueKey.isNotEmpty()) { s.go(Route("issue", a.issueKey)) }.padding(start = 19.dp, end = 20.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val who = a.who.ifEmpty { s.person(a.personId)?.name ?: "" }.substringBefore(' '); Face(who, a.personId.ifEmpty { who }, 30.dp)
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) { Say(if (who.isEmpty() || a.text.startsWith(who)) a.text else "$who ${a.text}", 14.5f, weight = FontWeight.Medium, lines = 2); if (a.title.isNotEmpty()) Say(a.title, 13f, look.faint, lines = 1) }
        Say(s.times.clock(a.at), 12.5f, look.faint)
    }
}

@Composable private fun ClockInSheet(close: () -> Unit) { val s = shell; val me = s.world.me
    val places = me?.places.orEmpty().ifEmpty { listOf("Office", "Remote") }; var place by rememberSaveable { mutableStateOf(me?.place?.takeIf { it in places } ?: places[0]) }
    Sheet("Clock in", close) {
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { places.forEach { p -> val on = p == place; val home = p.contains("remote", true) || p.contains("home", true)
            val sub = if (p == me?.place) "Your usual place" else if (home) "Working from home" else null
            Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).semantics { selected = on }.tap(RoundedCornerShape(14.dp), role = Role.RadioButton) { place = p }.background(if (on) look.card2 else look.card).border(1.dp, if (on) look.accentText else look.line, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Sign(if (home) Icon.Home else Icon.Building, 23f, if (on) look.accentText else look.quiet)
                Column(Modifier.weight(1f).padding(start = 17.dp)) { Say(p, 16f, weight = Semi, lines = 1); if (sub != null) Say(sub, 13f, look.quiet) }
                if (on) Sign(Icon.Check, 21f, look.accentText)
            } }
            Btn(if (s.world.on) "Clock in" else "Your PC is off", true, Modifier.fillMaxWidth().padding(top = 12.dp), 54.dp, on = s.world.on) { if (s.send(Wishes.clockIn(place)) != null) close() }
        }
    }
}

// ---------------- searching everything ----------------

@Composable private fun SearchAll(q: String) { val s = shell; val w = s.world
    val issues = remember(q, w.issues) { w.issues.values.filter { it.title.contains(q, true) || it.key.contains(q, true) }.sortedByDescending { it.updated }.take(40) }
    val talks = remember(q, w.talks) { w.talks.values.filter { it.title.contains(q, true) }.sortedByDescending { it.updated }.take(20) }
    val pulls = remember(q, w.pulls) { w.pulls.values.filter { it.title.contains(q, true) || "#${it.number}" == q || it.number.toString() == q }.sortedByDescending { it.updated }.take(20) }
    val people = remember(q, w.people) { w.people.values.filter { it.name.contains(q, true) }.take(20) }
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        fun <T> part(name: String, list: List<T>, key: (T) -> String, row: @Composable (T) -> Unit) { if (list.isNotEmpty()) { item(name) { Section(name) }; items(list, { name + key(it) }) { row(it) } } }
        part("Issues", issues, { it.key }) { i -> Found(i.title, i.key, { KeyMark(i.typeKind) }) { s.go(Route("issue", i.key)) } }
        part("People", people, { it.id }) { p -> Found(p.name, if (w.asOf == null) stateName(p.state) else null, { Face(p.name, p.id, 30.dp) }) { if (p.canChat) s.go(chatWith(w, p)) } }
        part("Claude", talks, { it.id }) { t -> Found(t.title, t.project, { Sign(Icon.Claude, 19f, look.accentText) }) { s.go(Route("talk", t.id)) } }
        part("Pull requests", pulls, { it.key }) { p -> Found(p.title, "#${p.number}, ${p.repo.substringAfterLast('/')}", { Sign(Icon.Pull, 20f, look.quiet) }) { s.go(Route("pr", p.key)) } }
        if (issues.isEmpty() && talks.isEmpty() && pulls.isEmpty() && people.isEmpty()) item("none") { Nothing("Nothing found") }
    }
}
@Composable private fun KeyMark(kind: String) = when (kind) { "bug" -> Sign(Icon.Bug, 20f, look.bad); "story" -> Sign(Icon.Story, 20f, look.ok); else -> Sign(Icon.Task, 20f, look.info) }
@Composable private fun Found(title: String, sub: String?, lead: @Composable () -> Unit, act: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).tap(act = act).padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(30.dp), Alignment.Center) { lead() }; Column(Modifier.padding(start = 12.dp)) { Say(title, 15f, weight = FontWeight.Medium, lines = 1); if (sub != null) Say(sub, 13f, look.faint, lines = 1) }
}

// ---------------- team ----------------

@Composable fun TeamScreen() { val s = shell; val w = s.world; val find = rememberFind(); val now = rememberNow(); var part by rememberSaveable { mutableStateOf("all") }; val off = w.asOf
    val all = remember(w.people, w.myId, find.value) { w.team.filter { it.name.contains(find.value.orEmpty().trim(), true) }.sortedWith(compareBy({ it.id != w.myId }, { it.name })) }
    val groups = listOf("in" to "Online", "break" to "On break", "out" to "Offline", "" to "Not known")
    Column(Modifier.fillMaxSize()) {
        SubHead("Team", find)
        if (off == null && w.people.isNotEmpty()) Chips(listOf("all" to "All ${w.team.size}", "in" to "${w.team.count { it.state == "in" }} online", "break" to "${w.team.count { it.state == "break" }} break", "out" to "${w.team.count { it.state == "out" }} offline"), part, mapOf("in" to "in", "break" to "break", "out" to "out")) { part = it }
        LazyColumn(Modifier.weight(1f).appears(w.loaded && (w.people.isNotEmpty() || !w.arriving)), keptList(w.loaded && (w.people.isNotEmpty() || !w.arriving)), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (!w.loaded || w.people.isEmpty() && w.arriving) item("bones") { Arriving { Column { Spacer(Modifier.height(8.dp)); BoneList(6, true, 60.dp) } } }
            else if (all.isEmpty()) item("none") { Nothing(if (find.value.isNullOrBlank()) "Nobody here yet" else "Nothing found", icon = Icon.User) }
            else if (off != null) group("As of ${s.times.since(off, now)}", all, off, now)
            else groups.forEach { (id, name) -> val list = all.filter { it.state == id }; if ((part == "all" || part == id) && list.isNotEmpty()) group(name, list, null, now) }
        }
    }
}
/** Rows of one card, each with its own key, so one that changes doesn't redraw the others. */
private fun LazyListScope.group(name: String, list: List<Person>, off: Long?, now: Long) {
    item("group $name") { Section(name, Modifier.animateItem()) }
    items(list, { it.id }, { "person" }) { p -> Box(Modifier.animateItem()) { Part(p === list.first(), p === list.last(), 60.dp) { PersonRow(p, off, now) } } }
}
/** One row of a card whose rows are list items of their own. */
@Composable fun Part(first: Boolean, last: Boolean, rule: androidx.compose.ui.unit.Dp = 16.dp, content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    .clip(RoundedCornerShape(if (first) 16.dp else 0.dp, if (first) 16.dp else 0.dp, if (last) 16.dp else 0.dp, if (last) 16.dp else 0.dp)).background(look.card)) { if (!first) Rule(rule); content() }

fun whereabouts(p: Person, times: Times, now: Long): String = when (p.state) {
    "in" -> listOf(p.place, if (p.since > 0) "since ${times.since(p.since, now)}" else "").filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { "Online" }.replaceFirstChar(Char::uppercase)
    "break" -> if (p.since > 0) "For ${Times.span(now - p.since).replace(" min", if (now - p.since < 120_000) " minute" else " minutes")}" else "On break"
    "" -> "No clock in Teams"
    else -> if (p.since > 0 && times.day(p.since) == times.day(now)) "Left at ${times.clock(p.since)}" else "Not in today"
}
@Composable private fun PersonRow(p: Person, off: Long?, now: Long) { val s = shell; val me = p.id == s.world.myId
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).tap(on = !me && p.canChat, says = "Chat with ${p.short}") { s.go(chatWith(s.world, p)) }.padding(start = 13.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Face(p, 34.dp, look.card, off == null)
        Column(Modifier.weight(1f).padding(start = 13.dp)) { Say(p.name, 15.5f, weight = Semi, lines = 1); Say(if (off == null) whereabouts(p, s.times, now) else listOf(stateName(p.state), p.place.takeIf { p.state == "in" }.orEmpty().lowercase()).filter { it.isNotEmpty() }.joinToString(", "), 13f, look.quiet, lines = 1) }
        if (me) Say("You", 13f, look.faint, align = TextAlign.End, modifier = Modifier.padding(end = 4.dp)) else if (p.canChat) Sign(Icon.Comment, 21f, look.quiet)
    }
}
fun chatWith(w: World, p: Person): Route = w.chats.values.firstOrNull { !it.group && it.personIds.filter { id -> id != w.myId } == listOf(p.id) }?.let { Route("chat", it.id) } ?: Route("chat", "", p.id)

/** One of the team, for an issue or a new chat. */
@Composable fun PeopleSheet(title: String, now: String?, none: String?, people: List<Person>, close: () -> Unit, pick: (Person?) -> Unit) { val w = shell.world; var q by remember { mutableStateOf("") }
    Sheet(title, close) {
        if (people.size > 8) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(look.card2).padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Sign(Icon.Find, 19f, look.quiet); Field(q, { q = it }, "Search", Modifier.weight(1f), one = true) }
        LazyColumn(Modifier.fillMaxWidth()) {
            if (none != null && q.isBlank()) item("none") { PickRow(none, now == "", lead = { Box(Modifier.size(34.dp).border(1.dp, look.line, CircleShape), Alignment.Center) { Sign(Icon.User, 18f, look.quiet) } }) { pick(null) } }
            items(people.filter { it.name.contains(q.trim(), true) }.sortedWith(compareBy({ it.id != w.myId }, { it.name })), { it.id }) { p -> PickRow(if (p.id == w.myId) "${p.name} (you)" else p.name, p.id == now, lead = { Face(p, 34.dp, look.card, w.asOf == null) }) { pick(p) } }
        }
    }
}
