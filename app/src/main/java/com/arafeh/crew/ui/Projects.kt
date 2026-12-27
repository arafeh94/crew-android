package com.arafeh.crew.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun runs(p: Project, going: Request?, off: Long?, times: Times, now: Long): String = when {
    going != null -> if (going.act == Act.ProjectStart) "Starting" else "Stopping"
    p.state == "running" -> if (off != null) "Running as of ${times.since(off, now)}" else if (p.since > 0) "Running for ${Times.span(now - p.since)}" else "Running"
    p.state == "failed" -> if (p.since > 0) "Stopped by an error at ${times.since(p.since, now)}" else "Stopped by an error"
    else -> "Stopped"
}
@Composable private fun runColor(p: Project) = when (p.state) { "running" -> look.ok; "failed" -> look.bad; else -> look.faint }

@Composable fun ProjectsScreen() { val s = shell; val w = s.world; val now = rememberNow(); val all = remember(w.projects) { w.projects.values.sortedWith(compareBy({ when (it.state) { "running" -> 0; else -> 1 } }, { it.name })) }
    Column(Modifier.fillMaxSize()) { SubHead("Projects"); OffLine()
        LazyColumn(Modifier.weight(1f).appears(w.loaded && (w.projects.isNotEmpty() || !w.arriving)), keptList(w.loaded && (w.projects.isNotEmpty() || !w.arriving)), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!w.loaded || w.projects.isEmpty() && w.arriving) item("bones") { Arriving { Column { BoneList(4, tall = 92.dp) } } } else if (all.isEmpty()) item("none") { Nothing("No projects yet", icon = Icon.Folder) }
            else items(all, { it.id }) { p -> val going = w.going["project|${p.id}"]; val failed = w.of("project|${p.id}", Act.ProjectStart, Act.ProjectStop).lastOrNull()?.takeIf { it.step.bad }
                Panel(Modifier.animateItem(), act = { s.go(Route("output", p.id)) }) { Row(Modifier.fillMaxWidth().heightIn(min = 92.dp).padding(start = 16.dp, end = 12.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) { Say(p.name, 16.5f, weight = Semi, lines = 1); Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Sign(Icon.Branch, 14f, look.faint); Say(p.branch, 13f, look.quiet, lines = 1) }
                        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { if (going != null) LiveDot(look.accentText) else Box(Modifier.size(8.dp).clip(CircleShape).fill(runColor(p))); Say(failed?.text ?: runs(p, going, w.asOf, s.times, now), 13f, if (failed != null || p.state == "failed" && going == null) look.bad else look.quiet, lines = 2) } }
                    if (p.canRun) { val on = w.on && going == null; val stop = p.state == "running"; Box(Modifier.size(48.dp).tap(CircleShape, on = on) { s.send(Wishes.run(p, !stop)) }.background(if (stop || !on) look.card2 else look.accent), Alignment.Center) { Sign(if (stop) Icon.Stop else Icon.Run, 20f, if (!on) look.faint else if (stop) look.text else look.onAccent, (if (stop) "Stop " else "Start ") + p.name, filled = true) } }
                } } }
        } }
}

private val badLine = Regex("(^|\\W)(error|exception|failed|fatal|traceback|panic|keyerror|[A-Z]\\w*(Error|Exception))\\b|\\s5\\d\\d$|ended with code [1-9]", RegexOption.IGNORE_CASE)

@Composable fun OutputScreen(id: String) { val s = shell; val w = s.world; val p = w.projects[id]; val now = rememberNow()
    val out by remember(id) { s.crew.heavy("output", id) }.collectAsState(null); val lines = (out as? Output)?.lines; val fetch = rememberFetch("output", id, lines != null); val going = w.going["project|$id"]; val failed = w.of("project|$id", Act.ProjectStart, Act.ProjectStop).lastOrNull()?.takeIf { it.step.bad }
    if (p == null) return Column(Modifier.fillMaxSize()) { Bar("Project"); if (w.loaded) Nothing("It isn't here any more", icon = Icon.Folder) else Bones(Modifier.padding(20.dp)) }
    Column(Modifier.fillMaxSize()) {
        Bar(p.name, p.branch, listOf("Copy the output" to { s.copy(lines.orEmpty().joinToString("\n")) }, "New chat here" to { s.go(Route("talk", "+$id")) }))
        Row(Modifier.fillMaxWidth().padding(start = 21.dp, end = 20.dp, top = 14.dp, bottom = 12.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { if (going != null) LiveDot(look.accentText) else Box(Modifier.size(8.dp).clip(CircleShape).fill(runColor(p))); Say(failed?.text ?: runs(p, going, w.asOf, s.times, now), 14f, if (failed != null || p.state == "failed" && going == null) look.bad else look.quiet, FontWeight.Medium, 2, Modifier.changes(p.state)) }
        if (p.error.isNotEmpty() && p.state == "failed") Say(p.error, 13f, look.quiet, lines = 3, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp))
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(14.dp)).background(look.strip).appears(lines != null)) {
            if (lines == null) Missing(fetch, "output", id) { Bones(Modifier.padding(16.dp), listOf(.7f, .5f, .8f, .6f, .75f, .4f)) } else if (lines.isEmpty()) Nothing("No output yet")
            else { val list = rememberLazyListState(); val end by remember { derivedStateOf { list.layoutInfo.let { i -> i.totalItemsCount > 0 && (i.visibleItemsInfo.lastOrNull()?.index ?: 0) >= i.totalItemsCount - 3 } } }; var begun by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(lines) { if (!begun || end) { list.scrollToItem((lines.size - 1).coerceAtLeast(0)); begun = true } }
                LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(horizontal = 16.dp, vertical = 14.dp)) { itemsIndexed(lines) { i, l -> val c = if (badLine.containsMatchIn(l)) (if (l.startsWith("Traceback")) look.quiet else look.bad) else if (i == 0 && l.startsWith("$")) look.quiet else look.text; Say(l.ifEmpty { " " }, 13f, c, family = Mono, height = 18f, modifier = Modifier.padding(vertical = 3.5.dp)) } } }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 16.dp, bottom = 12.dp).navigationBarsPadding(), Arrangement.spacedBy(10.dp)) {
            if (p.state == "failed") Btn("Ask Claude to fix it", modifier = Modifier.fillMaxWidth(), tall = 52.dp, icon = Icon.Claude) {
                val end = lines.orEmpty().takeLast(40).joinToString("\n").takeLast(4000); s.go(Route("talk", "+$id", "${p.name} was stopped by an error. Find out why and fix it." + if (end.isBlank()) "" else "\n\n```\n$end\n```")) }
            if (p.canRun) { val stop = p.state == "running"; Btn(when { going != null -> runs(p, going, null, s.times, now); !w.on -> if (w.reach == Reach.Checking) "Looking for your PC" else offTitle(w); stop -> "Stop"; else -> "Start" }, !stop, Modifier.fillMaxWidth(), 52.dp, on = w.on && going == null, busy = going != null) { s.send(Wishes.run(p, !stop)) } }
        }
    }
}

// ---------------- more, and the account ----------------

@Composable fun MoreScreen() { val s = shell; val w = s.world; val now = rememberNow(); Column(Modifier.fillMaxSize()) { Head("More")
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp)) {
        val next = nextMeeting(w, s.times, now); val open = w.pulls.values.count { it.state == "open" }; val mine = w.pulls.values.count { it.state == "open" && it.forMe }; val run = w.projects.values.count { it.state == "running" }; val bad = w.projects.values.count { it.state == "failed" }
        Place(Icon.Calendar, "Calendar", if (next == null) "No more meetings today" else if (next.from <= now) "${next.title} now" else "${next.title} ${Times.until(next.from - now).replaceFirstChar(Char::lowercase)}") { s.go(Route("calendar")) }
        Place(Icon.Pull, "Pull requests", if (open == 0) "None open" else "$open open" + if (mine > 0) ", $mine ${if (mine == 1) "waits" else "wait"} for you" else "") { s.go(Route("prs")) }
        Place(Icon.Run, "Projects", if (w.projects.isEmpty()) "None yet" else (if (run == 0) "None running" else "$run running") + if (bad > 0) ", $bad stopped by an error" else "") { s.go(Route("projects")) }
        Place(Icon.User, "Account", if (w.pc == null || w.reach == Reach.NoInternet) offTitle(w) else "${w.pc.name} is ${if (w.on) "connected" else if (w.reach == Reach.Checking) "looked for" else "off"}") { s.go(Route("account")) }
    } } }
@Composable private fun Place(icon: Icon, name: String, sub: String, act: () -> Unit) = Panel(act = act) { Row(Modifier.fillMaxWidth().heightIn(min = 80.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(look.card2), Alignment.Center) { Sign(icon, 22f, look.accentText) }
    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) { Say(name, 16.5f, weight = Semi, lines = 1); Say(sub, 13.5f, look.quiet, lines = 1, modifier = Modifier.padding(top = 2.dp)) }; Sign(Icon.Next, 18f, look.faint) } }

@Composable fun AccountScreen() { val s = shell; val w = s.world; var out by remember { mutableStateOf(false) }; val now = rememberNow(); val theme by s.crew.theme.collectAsState()
    val size by produceState(-1L) { value = withContext(Dispatchers.IO) { s.crew.size() } }
    Column(Modifier.fillMaxSize()) { Bar("Account")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Panel(Modifier.padding(start = 16.dp, end = 16.dp, top = 19.dp)) { Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { val name = w.me?.name?.ifEmpty { null } ?: w.account.ifEmpty { "?" }; Face(name, w.myId, 48.dp); Column(Modifier.padding(start = 14.dp)) { Say(name, 17f, weight = Semi, lines = 1); Say(w.email.ifEmpty { w.me?.email.orEmpty() }, 14f, look.quiet, lines = 1, modifier = Modifier.padding(top = 2.dp)) } } }
            Section("Your PC", Modifier.padding(top = 10.dp))
            Panel(Modifier.padding(horizontal = 16.dp)) {
                val c = when (w.reach) { Reach.On -> look.ok; Reach.Checking, Reach.NoPc -> look.quiet; else -> look.warn }
                Row(Modifier.fillMaxWidth().heightIn(min = 74.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Sign(Icon.Pc, 24f, c); Column(Modifier.padding(start = 16.dp)) { Say(w.pc?.name ?: "No PC yet", 16f, weight = Semi, lines = 1); Say(when (w.reach) { Reach.On -> "Connected"; Reach.Checking -> "Looking for it"; Reach.NoPc -> "In Crew on your PC: Settings, Phone"; Reach.NoInternet -> "No internet"; Reach.Off -> "Off, seen ${s.times.since(w.pc?.seenAt ?: 0, now)}" }, 13.5f, if (w.on) look.ok else look.quiet, FontWeight.Medium, 1) } }
                Rule(); Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Say("Space used", 15f, modifier = Modifier.weight(1f)); Say(if (w.cloud == com.arafeh.myapps.sdk.CloudStatus.Full) "Full" else if (size < 0) "" else if (size < 1_000_000) "Under 1 MB" else "${size / 1_000_000} MB", 15f, if (w.cloud == com.arafeh.myapps.sdk.CloudStatus.Full) look.bad else look.quiet) }
            }
            val last = w.requests.filter { !it.act.quiet }.sortedByDescending { it.madeAt }.take(20)
            if (last.isNotEmpty()) { Section("Last requests", Modifier.padding(top = 10.dp)); Panel(Modifier.padding(horizontal = 16.dp)) { last.forEachIndexed { i, r -> key(r.id) { if (i > 0) Rule()
                Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(start = 17.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Sign(if (r.step.open) Icon.Clock else if (r.step.bad) Icon.Close else Icon.Check, 18f, if (r.step.open) look.quiet else if (r.step.bad) look.bad else look.ok)
                    Column(Modifier.weight(1f).padding(start = 13.dp, end = 8.dp)) { Say(r.label, 15f, weight = FontWeight.Medium, lines = 1); Say(waits(r), 13f, if (r.step.bad) look.bad else look.quiet, lines = 2) }; if (r.step == Step.Waiting) TextBtn("Cancel") { s.crew.cancel(r.id) } } } } } }
            Section("Theme", Modifier.padding(top = 10.dp))
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(look.card).padding(4.dp)) { listOf(Triple("dark", "Dark", 1f), Triple("light", "Light", 1f), Triple("phone", "Same as phone", 1.7f)).forEach { (id, name, wide) -> val on = theme == id
                Box(Modifier.weight(wide).heightIn(min = 48.dp).semantics { selected = on }.tap(RoundedCornerShape(11.dp)) { s.crew.theme(id) }.background(if (on) look.card2 else look.card), Alignment.Center) { Say(name, 14f, if (on) look.text else look.quiet, if (on) Semi else FontWeight.Medium, 1) } } }
        }
        Btn("Sign out", modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).navigationBarsPadding(), tall = 52.dp, color = look.bad) { out = true }
    }
    if (out) Sure("Sign out?", "What Crew keeps on this phone is deleted.", "Sign out", { out = false }) { s.crew.signOut() }
}
