package com.arafeh.crew.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*
import kotlinx.coroutines.launch

/** "claude-opus-5-6" as people say it. */
fun modelName(m: String): String = Regex("(?:.*?)(opus|sonnet|haiku|fable)-(\\d+)(?:-(\\d{1,2}))?(?!\\d).*", RegexOption.IGNORE_CASE).matchEntire(m)?.destructured?.let { (n, a, b) -> n.lowercase().replaceFirstChar(Char::uppercase) + " $a" + if (b.isEmpty()) "" else ".$b" } ?: m
private fun modeName(m: String) = when (m) { "readonly" -> "Read only"; "", "auto" -> "Auto"; else -> m.replaceFirstChar(Char::uppercase) }

@Composable fun TalksScreen() { val s = shell; val w = s.world; val find = rememberFind(); val now = rememberNow(); var part by rememberSaveable { mutableStateOf("") }; val q = find.value.orEmpty().trim()
    val names = remember(w.talks) { w.talks.values.sortedByDescending { it.updated }.filter { it.link !in w.links }.map { it.project }.filter { it.isNotEmpty() }.distinct().take(12) }
    val links = remember(w.links) { w.links.values.sortedBy { it.name.lowercase() } }
    val all = remember(w.talks, part, q) { w.talks.values.filter { (part.isEmpty() || if (part.startsWith("+")) it.link == part.drop(1) else it.link.isEmpty() && it.project == part) && (q.isEmpty() || it.title.contains(q, true) || it.status.contains(q, true)) }.sortedByDescending { it.updated } }
    val new = w.requests.filter { it.act == Act.AskSend && it.about.isEmpty() && (it.step.open || it.step.bad) }
    Column(Modifier.fillMaxSize()) {
        Head("Claude", find)
        if (names.size + links.size > 1) Chips(listOf("" to "All") + links.map { "+" + it.id to it.name } + names.map { it to it }, part, icons = links.associate { "+" + it.id to Icon.Link }) { part = it }
        LazyColumn(Modifier.weight(1f).appears(w.loaded && (w.talks.isNotEmpty() || !w.arriving)), keptList(w.loaded && (w.talks.isNotEmpty() || !w.arriving)), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (!w.loaded || w.talks.isEmpty() && w.arriving) item("bones") { Arriving { Column { Spacer(Modifier.height(8.dp)); BoneList(5, tall = 82.dp) } } }
            else {
                items(new, { "new " + it.id }) { r -> WaitCard(r, Modifier.animateItem().padding(horizontal = 16.dp, vertical = 5.dp)) }
                if (all.isEmpty() && new.isEmpty()) item("none") { if (q.isNotEmpty()) Nothing("Nothing found") else Nothing("No chats yet", icon = Icon.Claude, button = "New chat") { s.go(Route("talk")) } }
                listOf("Now" to all.filter { it.busy }, "Earlier" to all.filter { !it.busy }).forEach { (name, list) -> if (list.isNotEmpty()) {
                    item("part $name") { Section(name, Modifier.animateItem()) }
                    items(list, { it.id }, { "talk" }) { t -> Box(Modifier.animateItem()) { Part(t === list.first(), t === list.last()) { TalkRow(t, now) } } }
                } }
            }
        }
    }
}
@Composable private fun TalkRow(t: Talk, now: Long) { val s = shell
    Column(Modifier.fillMaxWidth().heightIn(min = 82.dp).tap { s.go(Route("talk", t.id)) }.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Say(t.title, 15.5f, weight = Semi, lines = 1, modifier = Modifier.weight(1f).padding(end = 10.dp)); if (t.state == "working") Ticking(t.since) else if (t.state != "asks") Say(s.times.list(t.updated, now), 12.5f, look.faint, lines = 1) }
        if (t.project.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) { if (t.link.isNotEmpty()) { Sign(Icon.Link, 14f, look.faint); Spacer(Modifier.width(6.dp)) }; Say(t.project, 13f, look.faint, lines = 1) }
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) { val c = when (t.state) { "working" -> look.accentText; "asks" -> look.warn; "failed" -> look.bad; else -> look.quiet }
            if (t.busy) { Spacer(Modifier.width(1.dp)); if (t.state == "working") LiveDot(c) else Box(Modifier.size(8.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(7.dp)) }
            Say(t.status.ifEmpty { when (t.state) { "working" -> "Working"; "asks" -> "Asks you a question"; "failed" -> "It stopped with an error"; else -> "Done" } }, 13.5f, c, if (t.busy) FontWeight.Medium else FontWeight.Normal, 1, Modifier.changes(t.state)) }
    }
}
/** A stopwatch, which only redraws itself. */
@Composable private fun Ticking(since: Long, size: Float = 12.5f) { val now = rememberNow(1000); if (since > 0) Say(Times.watch((now - since) / 1000), size, look.faint, lines = 1) }

// ---------------- one chat ----------------

/** [id] is a thread, "" for a new one, or "+" and a project for a new one there. [begin] is written already. */
@Composable fun TalkScreen(id: String, begin: String) = TalkScreen(id, begin.substringBefore(ABOUT), begin.substringAfter(ABOUT, ""))
/** Stands between what is written already and the file it is about. */
const val ABOUT = "\u001e"
@Composable private fun TalkScreen(at: String, begin: String, file: String) { val s = shell; val adding = rememberAdding(); val now = rememberNow(); val known = LocalKnown.current; val still = rememberStill()
    var sent by rememberSaveable { mutableStateOf<String?>(null) }
    // A new chat becomes the one the PC made of it, on the same page.
    var became by rememberSaveable { mutableStateOf("") }; val first by remember { derivedStateOf { s.world.requests.find { it.id == sent } } }
    LaunchedEffect(first?.step) { if (first?.step == Step.Done) first?.ref?.let { if (it.isNotEmpty()) became = it } }
    val id = became.ifEmpty { at }; val new = id.isEmpty() || id.startsWith("+"); DisposableEffect(became) { s.talk = became; onDispose { if (s.talk == became) s.talk = "" } }
    // Only what this page shows, so that it isn't drawn again for anything else that arrives.
    val t by remember(id) { derivedStateOf { s.world.talks[id] } }; val me by remember { derivedStateOf { s.world.me } }; val projects by remember { derivedStateOf { s.world.projects } }; val links by remember { derivedStateOf { s.world.links } }
    val turns by remember(id) { derivedStateOf { s.world.turns.values.filter { it.threadId == id }.sortedBy { it.n } } }
    val requests by remember(id) { derivedStateOf { s.world.requests.filter { it.about == "thread|$id" || it.id == sent } } }
    var text by rememberSaveable { mutableStateOf(begin) }; var project by rememberSaveable { mutableStateOf(at.drop(1)) }
    var mode by rememberSaveable(t?.mode, me?.mode) { mutableStateOf(t?.mode?.ifEmpty { null } ?: me?.mode.orEmpty()) }; var model by rememberSaveable(t?.model, me?.model) { mutableStateOf(t?.model?.ifEmpty { null } ?: me?.model.orEmpty()) }
    var about by rememberSaveable { mutableStateOf(file) }; val aboutName = remember(about) { if (about.isEmpty()) "" else s.world.turns.values.firstNotNullOfOrNull { x -> x.files.find { it.ref == about } }?.name.orEmpty() }
    var pick by rememberSaveable { mutableStateOf("") }; var undo by remember { mutableStateOf<Change?>(null) }
    val fetch = if (new) null else { val fresh by remember(id) { derivedStateOf { s.world.talks.values.sortedByDescending { it.updated }.take(30).any { it.id == id } } }; rememberFetch("turn", id, turns.isNotEmpty(), turns.isNotEmpty() && fresh) }
    if (project.isEmpty() && new) LaunchedEffect(projects) { val w = s.world; project = (w.talks.values.maxByOrNull { it.updated }?.let { it.link.ifEmpty { it.projectId } }?.takeIf { it in w.projects || it in w.links } ?: w.projects.keys.firstOrNull()).orEmpty() }

    val answers = remember(id) { if (new) null else Answers.of(id) }; val reading = rememberReading(); val last = turns.lastOrNull(); val works = t?.state == "working"
    fun input(hold: Boolean) = Answers.Input(turns, works, requests, known, hold, still)
    // Somebody comes back after a lot was written: the page is as it was, with all of it below.
    val stay = remember(id) { reading.back && answers?.bits?.value != null && last != null && reading.seen?.split('|')?.let { (was, n) -> was != last.id || last.text.length > n.toInt() + 600 } == true && answers.step(input(false).copy(still = true)).let { true } }
    val bits = answers?.bits?.collectAsState()?.value
    val asked = requests.filter { r -> r.act == Act.AskSend && (r.step.open || r.step.bad || r.step == Step.Done && now - r.endedAt < Request.SETTLE && turns.none { r.said(it) }) && bits?.sent?.contains(r.id) != true }
    val pending = asked.asReversed().map { Pending(it, if (it == asked.first() && bits?.all?.firstOrNull() is Bit.Part) 22 else 16) }
    val rows: List<Any> = remember(bits, pending) { pending + bits?.all.orEmpty() }; val keys = remember(rows) { listOf(Reading.END) + pending.map { it.key } + bits?.keys.orEmpty() }
    val ready = new || turns.isEmpty() || bits != null && (bits.whole || !reading.back)
    val empty = remember { androidx.compose.foundation.lazy.LazyListState() }; val list = if (ready && s.world.loaded) reading.open(keys, stay) else empty
    remember(keys, bits) { reading.now(keys) }
    SideEffect { if (last != null) reading.newest = "${last.id}|${last.text.length}" }
    // What is new and would push away what somebody reads waits below, until they are back at the end.
    val hold by remember(bits, pending.size) { derivedStateOf { !reading.follow && bits != null && (reading.list?.firstVisibleItemIndex ?: 0) <= 1 + pending.size + bits.tail } }
    if (answers != null) { val flow = remember(answers) { kotlinx.coroutines.flow.MutableStateFlow<Answers.Input?>(null) }; val i = remember(turns, works, requests, known, hold, still) { input(hold) }; SideEffect { if (turns.isNotEmpty()) flow.value = i }
        LaunchedEffect(answers) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { answers.follow(flow) } } }

    val ask = last?.ask?.takeIf { !it.answered }; val answering = requests.filter { it.act == Act.AskAnswer && (it.step.open && slow(it) || it.step.bad) }
    // It waits for something only the PC can allow; the phone can read what, and stop it.
    val permission = t?.state == "asks" && ask == null && turns.isNotEmpty() && answering.isEmpty()
    val stopping = requests.filter { it.act in stops && (it.step.bad || it.step.open && slow(it)) }
    // The PC has the message and Claude hasn't said that it began.
    val got = asked.any { it.step == Step.Working || it.step == Step.Done } && t?.busy != true
    val doing = if (t != null && (works || permission)) t else if (got) (t ?: Talk.EMPTY).copy(state = "working", status = "") else null
    val shown = remember { arrayOfNulls<Talk>(1) }; if (!hold) shown[0] = doing
    val run = rememberCoroutineScope()
    fun send() { val said = text.trim(); val picture = adding.read(); if (said.isEmpty() && picture == null) return
        if (ask != null && picture == null) { if (s.send(Wishes.answer(id, ask.id, null, said)) != null) text = "" }
        else s.send(Wishes.ask(id.takeIf { !new }, if (new) project else t?.let { it.link.ifEmpty { it.projectId } }.orEmpty(), said, mode, model, picture, about.ifEmpty { null }))?.let { if (new) sent = it; text = ""; about = ""; adding.clear() }
        run.launch { reading.toEnd(true) }
    }
    Column(Modifier.fillMaxSize()) {
        Bar(t?.title ?: if (new) "New chat" else "Chat", t?.let { listOf(it.project, it.branch).filter { x -> x.isNotEmpty() }.joinToString(", ") } ?: if (new) links[project]?.let { "${it.name}, ${it.projects.size} repos" } ?: projects[project]?.name else null,
            if (new) emptyList() else listOf("New chat here" to { s.go(Route("talk", "+" + t?.let { it.link.ifEmpty { it.projectId } }.orEmpty())) }, "Copy the last answer" to { s.copy(turns.lastOrNull { !it.mine }?.text.orEmpty()) }))
        Box(Modifier.weight(1f)) {
            // Upside down, so the newest part stays in place while it grows; one that is shorter than the screen still begins at the top.
            // One selection for the whole chat, so that it goes on over the parts of an answer. Only what was written can be selected.
            SelectionContainer { LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = 4.dp, bottom = 12.dp), reverseLayout = true, verticalArrangement = Arrangement.Top) {
                item(Reading.END, "end") { DisableSelection { Column(Modifier.fillMaxWidth().padding(top = 12.dp)) { Soft(shown[0], from = Alignment.Top) { Live(it) }; (stopping + answering).forEach { key(it.id) { WaitLine(it, Modifier.padding(horizontal = 20.dp), named = true) } } } } }
                items(rows.size, { keys[it + 1] }, { kindOf(rows[it]) }) { n -> val r = rows[n]
                    Box(Modifier.fillMaxWidth().arrives(remember { reading.new(keys[n + 1]) })) { when (r) { is Pending -> Mine(r.of.arg("text").ifEmpty { "A picture" }, r.of, r.above); is Bit.Mine -> Mine(r.turn.text, null, r.above); is Bit.Part -> { val tail = n == bits!!.tail + pending.size; BitRow(if (tail) answers!!.writing.collectAsState().value?.takeIf { it.key == r.key } ?: r else r, works, tail && !r.turn.done) { undo = it } }; is Bit -> DisableSelection { BitRow(r, works, n == bits!!.tail + pending.size && !r.turn.done) { undo = it } } } }
                }
                if (turns.isEmpty() && asked.isEmpty()) item("none") { DisableSelection {
                    if (new) Column(Modifier.padding(top = 4.dp)) { links.values.sortedBy { it.name.lowercase() }.let { list -> if (list.isNotEmpty()) Section("Linked projects"); list.forEach { l -> Part(l === list.first(), l === list.last()) { PickRow(l.name, l.id == project, sub = l.projects.mapNotNull { projects[it]?.name }.joinToString(", "), lead = { Sign(Icon.Link, 20f, look.accentText) }) { project = l.id } } } }
                        Section("Project"); projects.values.sortedBy { it.name }.let { list -> list.forEach { p -> Part(p === list.first(), p === list.last()) { PickRow(p.name, p.id == project, sub = p.branch) { project = p.id } } } }; if (projects.isEmpty()) Nothing("No projects yet", icon = Icon.Folder) }
                    else Missing(fetch!!, "turn", id) { Column(Modifier.padding(20.dp), Arrangement.spacedBy(24.dp)) { Bones(lines = listOf(.7f, .5f)); Bones(lines = listOf(1f, .9f, .95f, .4f)) } }
                } }
            } }
            ToNewest(reading.far && turns.isNotEmpty(), works, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) { run.launch { reading.toEnd(still) } }
        }
        Composer(text, { text = it }, when { ask != null -> if (ask.options.isEmpty()) "Write your answer" else "Or write your own answer"; works -> "Add to it while it works"; else -> "Ask Claude" }, aboutName, { about = "" }, mode, me?.models?.find { it.id == model }?.name ?: model, adding, permission || works && text.isBlank() && !adding.here,
            !permission && (text.isNotBlank() || adding.here) && !adding.busy.value && (!new || project.isNotEmpty() && first?.step?.open != true), { pick = it }, { s.send(Wishes.stop(id)) }, ::send)
    }
    if (pick == "mode") Sheet("Mode", { pick = "" }) { listOf("auto" to "Edits files and runs commands", "readonly" to "Answers questions, changes nothing").forEach { (m, sub) -> PickRow(modeName(m), m == mode, sub = sub, lead = { Sign(if (m == "readonly") Icon.Eye else Icon.Bolt, 21f, look.accentText) }) { mode = m; pick = "" } } }
    if (pick == "model") Sheet("Model", { pick = "" }) { (me?.models.orEmpty().ifEmpty { listOf(Choice("", "Default")) }).let { all -> if (all.any { it.id == model }) all else listOf(Choice(model, model)) + all }.forEach { m -> PickRow(modelName(m.name).ifEmpty { "Default" }, m.id == model) { model = m.id; pick = "" } } }
    undo?.let { c -> Sure("Undo \"${c.title}\"?", null, "Undo", { undo = null }) { s.send(Wishes.undo(id, c)) } }
}
private val stops = setOf(Act.AskStop, Act.AskUndo)
/** A message that isn't a turn of the chat yet. It keeps its row when it becomes one. */
private data class Pending(val of: Request, val above: Int) { val key get() = "sent ${of.id}" }
private fun kindOf(r: Any): Any = when (r) { is Bit.Part -> r.block::class; is Pending, is Bit.Mine -> "mine"; else -> r::class }

/** What the person wrote, and under it how far it is on its way. */
@Composable private fun Mine(text: String, r: Request?, above: Int) = Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = above.dp), horizontalAlignment = Alignment.End) {
    Box(Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(18.dp)).background(look.card2).padding(horizontal = 17.dp, vertical = 10.dp)) { Rich(text, size = 15.5f, selects = false) }
    if (r != null) DisableSelection { if (slow(r)) WaitLine(r) else Soft(r.takeIf { it.step == Step.Waiting }) { Say("Sending", 12f, look.faint, modifier = Modifier.padding(top = 4.dp)) } }
}
/** One part of an answer. */
@Composable private fun BitRow(b: Bit, works: Boolean, grows: Boolean, undo: (Change) -> Unit) { val s = shell; val x = b.turn; Column(Modifier.fillMaxWidth().padding(top = b.above.dp)) { when (b) {
    is Bit.Head -> {
        Row(Modifier.padding(horizontal = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Sign(Icon.Claude, 19f, look.accentText); Say("Claude", 15f, weight = Semi); if (!x.done && works) Ticking(x.at, 13f) else if (x.seconds > 0) Say(Times.watch(x.seconds.toLong()), 13f, look.faint) }
        if (x.steps.isNotEmpty()) { var all by rememberSaveable(x.id) { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap(says = if (all) "Fewer steps" else "All steps") { all = !all }.padding(horizontal = 19.dp, vertical = 8.dp), Arrangement.spacedBy(9.dp), if (all) Alignment.Top else Alignment.CenterVertically) { Sign(Icon.Check, 16f, look.faint, modifier = Modifier.padding(top = if (all) 2.dp else 0.dp))
                Column(Modifier.animateContentSize(Motion.medium()), Arrangement.spacedBy(6.dp)) { if (all) x.steps.forEach { Say(it, 14f, look.quiet, height = 19f) } else Say(x.steps.first() + x.steps.drop(1).joinToString("") { ", " + it.replaceFirstChar(Char::lowercase) }, 14f, look.quiet, lines = 1) } }
        } else Spacer(Modifier.height(8.dp))
    }
    is Bit.Part -> RichPart(b.block, Modifier.padding(horizontal = 20.dp).grows(grows), 15.5f, 23f) { f -> s.go(Route("file", f.ref, "link|${x.id}|${f.line}")) }
    is Bit.Error -> Say(x.error, 14.5f, look.bad, modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 4.dp), height = 21f)
    is Bit.Cards -> FileCards(x)
    is Bit.Edit -> ChangeCard(b.change, if (b.change.list.isEmpty()) null else ({ s.go(Route("diffs", x.id, b.change.id)) })) { undo(b.change) }
    is Bit.Ask -> AskCard(b.ask, x.threadId)
    is Bit.Mine -> {}
} } }
@Composable private fun ChangeCard(c: Change, diff: (() -> Unit)?, undo: () -> Unit) = Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 14.dp, bottom = 11.dp)) {
    Sign(Icon.Branch, 18f, if (c.undone) look.faint else look.accentText, modifier = Modifier.padding(top = 3.dp))
    Column(Modifier.padding(start = 11.dp)) { Say(c.title, 15f, if (c.undone) look.quiet else look.text, Semi, 2)
        Row(Modifier.padding(top = 2.dp, bottom = 7.dp), Arrangement.spacedBy(8.dp)) { Say(if (c.undone) "Undone" else if (c.files == 1) "1 file" else if (c.files == 0) "Changed" else "${c.files} files", 13f, look.quiet); Counts(c.added, c.removed) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (diff != null) Btn("Diff", tall = 40.dp, modifier = Modifier.widthIn(min = 78.dp), act = diff); if (!c.undone) Btn("Undo", tall = 40.dp, modifier = Modifier.widthIn(min = 84.dp), act = undo) } }
} }
@Composable fun Counts(added: Int, removed: Int, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(7.dp)) { if (added > 0) Say("+$added", 13f, look.ok, Semi); if (removed > 0) Say("\u2212$removed", 13f, look.bad, Semi) }

private val of = Regex("(\\d+)\\s*(?:of|/)\\s*(\\d+)")
/** What Claude does right now, with a bar when the PC says how far it is ("41 of 63 passed"). */
@Composable private fun Live(t: Talk) = Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { val m = of.find(t.status); val far = m?.let { it.groupValues[1].toFloat() / it.groupValues[2].toFloat().coerceAtLeast(1f) }?.coerceIn(0f, 1f)
    val title = if (m == null) t.status else t.status.substring(0, m.range.first).trimEnd(',', ':', ' '); val sub = if (m == null || title.isEmpty()) "" else t.status.substring(m.range.first)
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 17.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { if (t.state == "asks") Box(Modifier.size(10.dp).clip(CircleShape).background(look.warn)) else LiveDot(look.accentText, 10.dp)
        Column(Modifier.weight(1f).padding(start = 13.dp, end = 12.dp)) { Say(title.ifEmpty { t.status.ifEmpty { "Working" } }, 15f, weight = Semi, lines = if (t.state == "asks") 5 else 2); if (sub.isNotEmpty()) Say(sub, 13f, look.quiet, lines = 1) }
        if (far != null) Box(Modifier.size(90.dp, 6.dp).clip(CircleShape).background(look.card2)) { Box(Modifier.fillMaxHeight().fillMaxWidth(far).clip(CircleShape).background(look.accentText)) }
    }
}
@Composable private fun AskCard(q: Question, thread: String) { val s = shell; var pick by rememberSaveable(q.id) { mutableStateOf(q.options.firstOrNull()?.id) }
    Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), 18.dp, true) { Column(Modifier.padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
        Rich(q.text, size = 16.5f, height = 24f, weight = Semi)
        if (q.answered) { if (q.answer.isNotEmpty()) Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(8.dp)) { Sign(Icon.Check, 18f, look.accentText); Say(q.answer, 15f, look.quiet, FontWeight.Medium) } else Say("Answered", 14f, look.quiet) }
        else {
            q.options.forEach { o -> val on = o.id == pick; Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics { selected = on }.tap(RoundedCornerShape(12.dp), role = Role.RadioButton) { pick = o.id }.background(if (on) look.card2 else look.card).border(1.dp, if (on) look.accentText else look.line, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Say(o.title, 15f, weight = Semi); if (o.why.isNotEmpty()) Say(o.why, 13f, look.quiet) }; if (on) Sign(Icon.Check, 20f, look.accentText) } }
            if (q.options.isNotEmpty()) Btn("Answer", true, Modifier.widthIn(min = 120.dp), 44.dp, on = pick != null) { q.options.find { it.id == pick }?.let { s.send(Wishes.answer(thread, q.id, it, "")) } }
        }
    } }
}
@Composable private fun Composer(text: String, set: (String) -> Unit, hint: String, file: String, noFile: () -> Unit, mode: String, model: String, adding: Adding, stop: Boolean, ready: Boolean, pick: (String) -> Unit, halt: () -> Unit, send: () -> Unit) = Column(Modifier.fillMaxWidth().background(look.page).navigationBarsPadding().imePadding().padding(horizontal = 12.dp).padding(top = 4.dp, bottom = 6.dp)) {
    var focused by remember { mutableStateOf(false) }; val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(look.card).border(1.dp, if (focused) look.accentText else look.line, shape).padding(top = 15.dp, bottom = 6.dp)) {
        Field(text, set, hint, Modifier.fillMaxWidth().padding(horizontal = 17.dp).heightIn(min = 44.dp).onFocus { focused = it }, most = 8)
        if (file.isNotEmpty()) Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp).clip(RoundedCornerShape(10.dp)).background(look.card2).padding(start = 11.dp), verticalAlignment = Alignment.CenterVertically) { Sign(Icon.File, 16f, look.quiet); Say(file, 13.5f, weight = FontWeight.Medium, lines = 1, modifier = Modifier.weight(1f, false).padding(start = 8.dp)); IconButton(Icon.Close, "Not about ${file}", look.quiet, 15f, act = noFile) }
        if (adding.here || adding.busy.value || adding.failed.value) Added(adding, modifier = Modifier.padding(start = 16.dp))
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icon.Clip, "Add a picture", look.quiet, 22f, act = adding.pick)
            Box(Modifier.heightIn(min = 48.dp).tap(CircleShape, "Change the mode") { pick("mode") }, Alignment.Center) { Row(Modifier.heightIn(min = 36.dp).clip(CircleShape).background(look.page).border(1.dp, look.line, CircleShape).padding(start = 11.dp, end = 7.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Sign(if (mode == "readonly") Icon.Eye else Icon.Bolt, 16f, look.accentText); Say(modeName(mode), 14f, weight = Semi, lines = 1); Sign(Icon.Down, 14f, look.quiet) } }
            Box(Modifier.weight(1f)) { Row(Modifier.heightIn(min = 48.dp).tap(CircleShape, "Change the model") { pick("model") }.padding(horizontal = 14.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Say(if (model.isEmpty()) "Default" else modelName(model), 14f, look.quiet, lines = 1, modifier = Modifier.weight(1f, false)); Sign(Icon.Down, 14f, look.quiet) } }
            AnimatedContent(stop, transitionSpec = { (fadeIn(Motion.small()) + scaleIn(Motion.small(), .8f)) togetherWith fadeOut(Motion.small()) }, label = "send") { if (it) Box(Modifier.size(48.dp).tap(CircleShape, act = halt).background(look.accent), Alignment.Center) { Sign(Icon.Stop, 20f, look.onAccent, "Stop", filled = true) } else SendButton(ready, send) }
        }
    }
}
