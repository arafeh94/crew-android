package com.arafeh.crew.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*

private val words = Regex("@[\\p{L}\\p{N}_]+")
private val priorities = listOf("Highest", "High", "Medium", "Low", "Lowest")

@Composable fun PeopleChips(people: List<Person>, on: ((Person) -> Boolean)?, modifier: Modifier = Modifier, pick: (Person) -> Unit) =
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { people.forEach { p -> key(p.id) { val yes = on?.invoke(p) == true
        Row(Modifier.heightIn(min = 48.dp).tap(CircleShape) { pick(p) }.background(if (yes) look.card2 else look.page).border(1.dp, if (yes) look.card2 else look.line, CircleShape).padding(start = 9.dp, end = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Face(p.name, p.id, 26.dp); Say(p.short, 14f, weight = Semi, modifier = Modifier.padding(start = 7.dp), lines = 1)
        } } } }

@Composable fun NewIssueScreen(begin: String) { val s = shell; val w = s.world; val focus = LocalFocusManager.current; val adding = rememberAdding()
    var text by rememberSaveable { mutableStateOf(begin) }; var asked by rememberSaveable { mutableStateOf<String?>(null) }; var made by rememberSaveable { mutableStateOf<String?>(null) }
    // The draft as the person changed it; empty until one is here.
    var have by rememberSaveable { mutableStateOf(false) }; var title by rememberSaveable { mutableStateOf("") }; var body by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("") }; var project by rememberSaveable { mutableStateOf("") }; var who by rememberSaveable { mutableStateOf("") }; var priority by rememberSaveable { mutableStateOf("") }
    var pick by rememberSaveable { mutableStateOf("") }
    val ask = w.requests.find { it.id == asked }; val draft = asked?.let { w.drafts[it] }; val create = w.requests.find { it.id == made }
    LaunchedEffect(draft?.id) { if (draft != null && !have) { title = draft.title; body = draft.text; project = draft.project; type = draft.type; who = draft.personId; priority = draft.priority; have = true } }
    LaunchedEffect(create?.step) { if (create?.step == Step.Done) { adding.clear(); if (create.ref.isNotEmpty()) s.replace(Route("issue", create.ref)) else s.back() } }
    val bad = look.bad; val info = look.info; val p = look; val names = remember(w.people) { w.workers.map { it.short.lowercase() }.toSet() }
    val paint: (String) -> AnnotatedString = { t -> buildAnnotatedString { append(t); words.findAll(t).forEach { m -> val n = m.value.drop(1).lowercase(); val c = when { n == "bug" -> bad; n == "story" -> p.ok; n == "task" -> info; n in names -> info; else -> null }; if (c != null) addStyle(SpanStyle(c, fontWeight = Semi, background = p.soft(c)), m.range.first, m.range.last + 1) } } }
    val drafting = ask?.step?.open == true || ask?.step == Step.Done && draft == null && !have
    fun draftIt() { focus.clearFocus(); val id = s.send(Wishes.draft(text.trim())); if (id != null) { asked = id; have = false } }

    // On its side a phone has no room for the button under the text and over the keyboard.
    val short = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
    val end = @Composable {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp).navigationBarsPadding()) {
            if (have) Btn(if (create?.step?.open == true) "Creating" else "Create", true, Modifier.fillMaxWidth(), 54.dp, on = title.isNotBlank() && project.isNotEmpty() && type.isNotEmpty() && create?.step?.open != true, busy = create?.step?.open == true) {
                focus.clearFocus(); create?.let { s.crew.remove(it.id) }; made = s.send(Wishes.create(title.trim(), body.trim(), w.jira[project]?.types?.find { it.id == type }?.name ?: type, project, who, priority, adding.read()))
            } else Btn(if (drafting) "Drafting" else "Draft", true, Modifier.fillMaxWidth(), 50.dp, on = !drafting && text.isNotBlank() && !adding.busy.value, busy = drafting, act = ::draftIt)
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Bar("New issue", close = true)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val first = remember { FocusRequester() }; LaunchedEffect(Unit) { if (asked == null && text.isEmpty()) first.requestFocus() }
            var focused by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp).clip(RoundedCornerShape(18.dp)).background(look.card).border(1.dp, if (focused && !have) look.accentText else look.line, RoundedCornerShape(18.dp)).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
                Field(text, { text = it }, "What is wrong, or what is missing?", Modifier.fillMaxWidth().heightIn(min = 52.dp).focusRequester(first).onFocus { focused = it }, height = 26f, paint = paint)
                val shows = adding.here || adding.busy.value || adding.failed.value
                Row(Modifier.padding(top = 8.dp).offset(x = if (shows) 0.dp else (-12).dp), verticalAlignment = Alignment.CenterVertically) { if (shows) Added(adding, modifier = Modifier.padding(end = 6.dp)); IconButton(Icon.Camera, "Take a photo", look.quiet, 23f, act = adding.shoot); IconButton(Icon.Clip, "Add a picture", look.quiet, 22f, act = adding.pick) }
            }
            when {
                drafting -> { DraftTitle(); Panel(Modifier.padding(horizontal = 16.dp), 18.dp) { Column(Modifier.padding(16.dp), Arrangement.spacedBy(18.dp)) { Bone(.7f, 16.dp); Bones(lines = listOf(1f, .8f)); Rule(0.dp, 0.dp); repeat(4) { Bone(1f, 14.dp) } } }
                    if (ask != null && ask.step.open && slow(ask)) WaitLine(ask, Modifier.padding(horizontal = 20.dp)) }
                have -> { DraftTitle()
                    Panel(Modifier.padding(horizontal = 16.dp), 18.dp) {
                        Field(title, { title = it }, "Title", Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 15.dp), 18f, weight = Bold, height = 25f)
                        Field(body, { body = it }, "Description", Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 7.dp, bottom = 14.dp), 15f, color = look.quiet, most = 14)
                        Rule(); val j = w.jira[project]
                        Row1("Type", j?.types?.find { it.id == type || it.name == type }?.name ?: type.ifEmpty { "Choose" }) { pick = "type" }
                        Row1("Project", j?.name ?: project.ifEmpty { "Choose" }) { pick = "project" }
                        Row1("Assignee", if (who.isEmpty()) "Nobody" else w.people[who]?.short ?: "Somebody") { pick = "who" }
                        Row1("Priority", priority.ifEmpty { "None" }) { pick = "priority" }
                        Spacer(Modifier.height(6.dp))
                    }
                    if (create != null && (create.step.bad || slow(create))) WaitLine(create, Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
                else -> {
                    if (ask != null && ask.step.bad) Nothing("No draft", sub = ask.text, button = "Write it yourself") { have = true; title = words.replace(text.lineSequence().first(), "").trim().replaceFirstChar(Char::uppercase); body = words.replace(text, "").trim(); project = w.jira.keys.firstOrNull().orEmpty(); who = w.workers.find { text.contains("@${it.short}", true) }?.id.orEmpty(); type = w.jira[project]?.types?.find { text.contains("@${it.name}", true) }?.id.orEmpty(); asked = null }
                    val people = remember(w.people, w.myId) { w.workers.filter { it.id != w.myId }.sortedBy { it.name } }
                    if (people.isNotEmpty()) { Say("People", 14f, look.quiet, Semi, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp))
                        PeopleChips(people, { text.contains("@${it.short}", true) }) { x -> val tag = "@${x.short.lowercase()}"; text = if (text.contains(tag, true)) text.replace(Regex(Regex.escape(tag) + "\\s?", RegexOption.IGNORE_CASE), "") else "$tag $text" } }
                }
            }
            if (short) end() else Spacer(Modifier.height(16.dp))
        }
        if (!short) end()
    }
    val j = w.jira[project]
    when (pick) {
        "type" -> Sheet("Type", { pick = "" }) { j?.types.orEmpty().forEach { t -> PickRow(t.name, t.id == type || t.name == type) { type = t.id.ifEmpty { t.name }; pick = "" } } }
        "project" -> Sheet("Project", { pick = "" }) { w.jira.values.sortedBy { it.name }.forEach { q -> PickRow(q.name, q.key == project, sub = q.key) { val name = j?.types?.find { it.id == type || it.name == type }?.name ?: type; project = q.key; type = q.types.find { it.name == name }?.id.orEmpty(); pick = "" } } }
        "who" -> PeopleSheet("Assignee", who, "Nobody", w.workers, { pick = "" }) { who = it?.id.orEmpty(); pick = "" }
        "priority" -> Sheet("Priority", { pick = "" }) { w.issues.values.map { it.priority }.filter { it.isNotEmpty() }.toSet().let { seen -> if (seen.any { it !in priorities }) seen.sortedWith(compareBy({ priorities.indexOf(it) }, { it })) else priorities }.forEach { v -> PickRow(v, v == priority) { priority = v; pick = "" } } }
    }
}
@Composable private fun DraftTitle() = Row(Modifier.padding(start = 19.dp, top = 22.dp, bottom = 10.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Sign(Icon.Claude, 17f, look.accentText); Say("Draft", 14f, look.quiet, Semi) }
@Composable private fun Row1(name: String, value: String, act: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap(act = act).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Say(name, 14.5f, look.quiet); Say(value, 15f, weight = Semi, lines = 1, align = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)); Sign(Icon.Next, 16f, look.faint)
}
