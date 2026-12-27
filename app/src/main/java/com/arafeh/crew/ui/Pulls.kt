package com.arafeh.crew.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*

private fun approved(p: Pull) = p.reviews.any { it.state.startsWith("approved") }
private fun refused(p: Pull) = p.reviews.any { it.state.replace('_', ' ').startsWith("changes") }
/** What stands between a pull request and its merge, the most important thing first. */
@Composable fun pullState(p: Pull): Pair<String, Color> = when { p.state == "merged" -> "Merged" to look.review; p.state == "closed" -> "Closed" to look.quiet; p.conflicts -> "Conflicts" to look.bad; p.checks == "failed" -> "Checks failed" to look.bad; p.draft -> "Draft" to look.quiet
    refused(p) -> "Changes asked" to look.warn; p.checks == "running" -> "Checks running" to look.info; !approved(p) -> "Needs review" to look.warn; else -> "Ready" to look.ok }

@Composable fun PullsScreen() { val s = shell; val w = s.world; val find = rememberFind(); var part by rememberSaveable { mutableStateOf("open") }; val q = find.value.orEmpty().trim()
    val all = remember(w.pulls, part, q) { w.pulls.values.filter { p -> (q.isEmpty() || p.title.contains(q, true) || p.from.contains(q, true) || "#${p.number}".contains(q)) && when (part) { "me" -> p.state == "open" && p.forMe; "mine" -> p.state == "open" && p.mine; "merged" -> p.state == "merged"; else -> p.state == "open" } }.sortedByDescending { it.updated } }
    Column(Modifier.fillMaxSize()) {
        SubHead("Pull requests", find); Chips(listOf("open" to "Open", "me" to "For me", "mine" to "Mine", "merged" to "Merged"), part) { part = it }; OffLine()
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 9.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!w.loaded || w.pulls.isEmpty() && w.arriving) item("bones") { Box(Modifier.fillMaxWidth()) { BoneList(4, tall = 112.dp) } }
            else if (all.isEmpty()) item("none") { Nothing(if (q.isNotEmpty()) "Nothing found" else when (part) { "me" -> "Nothing waits for you"; "merged" -> "Nothing merged this week"; else -> "No open pull requests" }, icon = Icon.Pull) }
            else items(all, { it.key }, { "pr" }) { p -> val (name, c) = pullState(p); val who = p.who.ifEmpty { w.people[p.personId]?.name ?: "?" }
                Panel(Modifier.animateItem(), act = { s.go(Route("pr", p.key)) }) { Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 13.dp)) {
                    Row(Modifier.padding(start = 0.dp), verticalAlignment = Alignment.CenterVertically) { Face(who, p.personId.ifEmpty { who }, 26.dp); Say("#${p.number}", 13.5f, look.quiet, Semi, modifier = Modifier.weight(1f).padding(start = 9.dp)); Word(name, c) }
                    Say(p.title, 16f, weight = Semi, lines = 2, height = 21f, modifier = Modifier.padding(top = 8.dp)); Row(Modifier.padding(top = 5.dp)) { Say("${p.from} into ${p.into}", 13f, look.quiet, lines = 1, modifier = Modifier.weight(1f)); Counts(p.added, p.removed, Modifier.padding(start = 10.dp)) }
                } } }
        }
    }
}
@Composable fun PullScreen(key: String) { val s = shell; val w = s.world; val p = w.pulls[key]; val text = w.pullTexts[key]; val fetch = rememberFetch("prText", key, text != null); var way by rememberSaveable { mutableStateOf("") }; var ways by rememberSaveable { mutableStateOf(false) }; var sure by rememberSaveable { mutableStateOf(false) }
    if (p == null) return Column(Modifier.fillMaxSize()) { Bar(key.substringAfterLast('#').let { "#$it" }); if (w.loaded) Nothing("It isn't here any more", icon = Icon.Pull) else Bones(Modifier.padding(20.dp)) }
    val can = p.merges.ifEmpty { listOf("merge", "squash", "rebase") }; val how = way.takeIf { it in can } ?: can[0]
    Column(Modifier.fillMaxSize()) {
        Bar("#${p.number}", p.repo.substringAfterLast('/'), listOf("Ask Claude" to { s.go(Route("talk", w.projects.values.find { it.name == p.repo.substringAfterLast('/') }?.let { "+" + it.id }.orEmpty(), "#${p.number} ${p.title}: ")) }, "Copy the branch" to { s.copy(p.from) }, "Get it again" to { s.crew.open("prText", key, force = true) }))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            Say(p.title, 21f, weight = Bold, height = 28f, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)); Say("${p.from} into ${p.into}", 14f, look.quiet, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 3.dp, bottom = 9.dp))
            Words(p)
            Panel(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp)) { Row(Modifier.padding(start = 14.dp, top = 15.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Sign(Icon.Claude, 17f, look.accentText); Say("Summary", 14f, look.quiet, Semi) }
                if (text == null) { if (fetch == Fetch.Loading) Bones(Modifier.padding(16.dp), listOf(1f, .95f, .9f, .5f)) else Missing(fetch, "prText", key) {} } else if (text.summary.isBlank()) Say("No summary", 15f, look.faint, modifier = Modifier.padding(16.dp)) else Rich(text.summary, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 17.dp), 15f, 23f) }
            if (text == null) { if (fetch == Fetch.Loading) { Section("Files", Modifier.padding(top = 12.dp)); BoneList(3, tall = 64.dp) } }
            else if (text.files.isNotEmpty()) { Section("Files", Modifier.padding(top = 12.dp)); Panel(Modifier.padding(horizontal = 16.dp)) { text.files.forEachIndexed { i, f -> key(f.ref) { if (i > 0) Rule(); FileRow(f) { s.go(Route("diffs", key, "$i")) } } } } }
        }
        val merging = w.going["pr|$key"]; val failed = w.of("pr|$key", Act.Merge).lastOrNull()?.takeIf { it.step.bad }
        if (p.state == "open") Column(Modifier.fillMaxWidth().background(look.strip).navigationBarsPadding()) { Rule(0.dp, 0.dp)
            if (failed != null) WaitLineBad(failed)
            Row(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                val busy = merging != null
                Btn(when { busy -> "Merging"; !w.on -> if (w.reach == Reach.Checking) "Looking for your PC" else offTitle(w); p.draft -> "Still a draft"; p.conflicts -> "It has conflicts"; else -> "Merge" }, true, Modifier.weight(1f), 54.dp, on = w.on && !busy && !p.draft && !p.conflicts && p.head.isNotEmpty()) { sure = true }
                Row(Modifier.width(124.dp).heightIn(min = 54.dp).tap(RoundedCornerShape(12.dp), "Change how it is merged", on = can.size > 1 && !busy) { ways = true }.background(look.card2).padding(start = 16.dp, end = 13.dp), verticalAlignment = Alignment.CenterVertically) { Say(wayName(how), 15f, weight = Semi, lines = 1, modifier = Modifier.weight(1f)); if (can.size > 1) Sign(Icon.Down, 17f, look.quiet) }
            } }
    }
    if (ways) Sheet("How to merge", { ways = false }) { can.forEach { v -> PickRow(wayName(v), v == how) { way = v; ways = false } } }
    // The commit that was on the screen when the question came: with a newer one the PC refuses.
    val head = remember(sure) { p.head }
    if (sure) Sure("Merge #${p.number} into ${p.into}?", if (p.checks == "failed") "Its checks failed." else if (p.checks == "running") "Its checks are still running." else if (!approved(p)) "Nobody approved it yet." else null, if (how == "merge") "Merge" else "${wayName(how)} and merge", { sure = false }) { s.send(Wishes.merge(p, how, head)) }
}
@Composable private fun WaitLineBad(r: Request) { val s = shell; Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) { Say(r.text.ifEmpty { "It wasn't merged" }, 13.5f, look.bad, modifier = Modifier.weight(1f)); TextBtn("OK") { s.crew.seen(r.id); s.crew.remove(r.id) } } }
private fun wayName(w: String) = when (w) { "squash" -> "Squash"; "rebase" -> "Rebase"; "merge" -> "Merge"; else -> w.replaceFirstChar(Char::uppercase) }
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Words(p: Pull) = FlowRow(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
    if (p.state != "open" || p.draft || p.conflicts) pullState(p).let { (n, c) -> if (n != "Checks failed") Word(n, c) }
    when (p.checks) { "passed" -> Word("Checks passed", look.ok); "failed" -> Word("Checks failed", look.bad); "running" -> Word("Checks running", look.info) }
    p.reviews.forEach { r -> val who = r.who.substringBefore(' '); when { r.state.startsWith("approved") -> Word("$who approved", look.ok); r.state.startsWith("changes") -> Word("$who asked for changes", look.warn); r.state.startsWith("comment") -> Word("$who commented", look.quiet); else -> Word("Waits for $who", look.quiet) } }
}
@Composable private fun FileRow(f: Changed, act: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).tap(act = act).padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Sign(Icon.File, 19f, look.quiet)
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Say(f.name, 15f, weight = FontWeight.Medium, lines = 1); if (f.folder.isNotEmpty()) Say(f.folder, 13f, look.faint, lines = 1) }; Counts(f.added, f.removed); Spacer(Modifier.width(9.dp)); Sign(Icon.Next, 16f, look.faint) }

// ---------------- the changes of one file ----------------

/** The files of a pull request, or of one change of Claude's; [at] is where it begins, or the change. */
@Composable fun DiffsScreen(of: String, at: String) { val s = shell; val w = s.world; val change = w.turns[of]?.changes?.find { it.id == at }
    val doc = if (at.startsWith("=")) w.turns.values.firstNotNullOfOrNull { t -> t.files.find { it.diff == at.drop(1) } } else null
    val files = if (doc != null) listOf(Changed(doc.diff, doc.name, doc.folder, doc.added, doc.removed)) else w.pullTexts[of]?.files ?: change?.list?.ifEmpty { null } .orEmpty(); var n by rememberSaveable { mutableIntStateOf(if (change == null) at.toIntOrNull() ?: 0 else 0) }; val f = files.getOrNull(n)
    if (f == null) return Column(Modifier.fillMaxSize()) { Bar("Changes"); if (w.loaded) Nothing("It isn't here any more", icon = Icon.File) else Bones(Modifier.padding(20.dp)) }
    val diff by remember(f.ref) { s.crew.heavy("diff", f.ref) }.collectAsState(null); val d = (diff as? Diff)?.takeIf { it.ref == f.ref }; val fetch = rememberFetch("diff", f.ref, d != null)
    val lines = remember(d) { d?.hunks?.flatMap { h -> (if (h.head.isEmpty()) emptyList() else listOf(h.head to null)) + h.lines.map { "" to it } }.orEmpty() }
    Column(Modifier.fillMaxSize()) {
        Bar(d?.name?.substringAfterLast('/')?.ifEmpty { null } ?: f.name, if (files.size > 1) "${n + 1} of ${files.size} files" else f.folder, listOf("Copy the name" to { s.copy(listOf(f.folder, f.name).filter { it.isNotEmpty() }.joinToString("/")) }, "Get it again" to { s.crew.open("diff", f.ref, force = true) })) { Counts(f.added, f.removed) }
        Box(Modifier.weight(1f)) { key(f.ref) {
            if (d == null) Missing(fetch, "diff", f.ref) { Bones(Modifier.padding(20.dp), listOf(.5f, .8f, .7f, .9f, .4f, .75f, .6f, .85f)) } else if (lines.isEmpty()) Nothing("Nothing to show", icon = Icon.File)
            else LazyColumn(Modifier.fillMaxSize()) { itemsIndexed(lines, { i, _ -> i }, { _, l -> if (l.second == null) "head" else "line" }) { _, (head, l) -> if (l == null) Say(head, 13f, look.quiet, lines = 2, family = Mono, modifier = Modifier.fillMaxWidth().background(look.card).padding(horizontal = 16.dp, vertical = 8.dp)) else DiffLine(l) }; if (d.cut) item("cut") { Say("The rest is on your PC", 13f, look.faint, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(20.dp)) } }
        } }
        if (files.size > 1) Column(Modifier.fillMaxWidth().background(look.strip).navigationBarsPadding()) { Rule(0.dp, 0.dp); Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(Icon.Back, "The file before", size = 22f, on = n > 0) { n-- }; Say(f.name, 15f, look.quiet, FontWeight.Medium, 1, Modifier.weight(1f), TextAlign.Center); IconButton(Icon.Next, "The next file", size = 22f, on = n < files.size - 1) { n++ } } }
        else Spacer(Modifier.navigationBarsPadding())
    }
}
@Composable private fun DiffLine(l: Line) { val c = when (l.kind) { '+' -> look.ok; '-' -> look.bad; else -> null }
    Row(Modifier.fillMaxWidth().heightIn(min = 30.dp).then(if (c != null) Modifier.background(c.copy(alpha = .13f)) else Modifier).height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(c ?: look.page)); val number = if (l.kind == '-') l.old else if (l.new > 0) l.new else l.old
        Say(if (number > 0) "$number" else "", 12f, look.faint, align = TextAlign.End, family = Mono, modifier = Modifier.width(36.dp).padding(top = 7.dp), lines = 1); Say(when (l.kind) { '+' -> "+"; '-' -> "\u2212"; else -> "" }, 13.5f, c ?: look.faint, align = TextAlign.Center, family = Mono, modifier = Modifier.width(24.dp).padding(top = 6.dp))
        // A long line goes on under its own beginning.
        val text = l.text.replace("\t", "    "); val lead = text.takeWhile { it == ' ' }.length.coerceAtMost(24)
        Say(text.drop(lead), 13.5f, family = Mono, height = 18f, modifier = Modifier.weight(1f).padding(start = (lead * 8.1f).dp, end = 10.dp, top = 6.dp, bottom = 6.dp))
    }
}
