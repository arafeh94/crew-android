package com.arafeh.crew.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*
import kotlinx.coroutines.launch

@Composable fun ChatsScreen(pickPerson: Boolean, picked: () -> Unit) { val s = shell; val w = s.world; val find = rememberFind(); val now = rememberNow(60_000); var part by rememberSaveable { mutableStateOf("all") }; val q = find.value.orEmpty().trim()
    val all = remember(w.chats, part, q) { w.chats.values.filter { c -> (q.isEmpty() || c.name.contains(q, true) || c.last.contains(q, true)) && when (part) { "unread" -> c.unread; "people" -> !c.group; "groups" -> c.group; else -> true } }.sortedByDescending { it.at } }
    Column(Modifier.fillMaxSize()) {
        Head("Chat", find)
        Chips(listOf("all" to "All", "unread" to "Unread", "people" to "People", "groups" to "Groups"), part) { part = it }
        LazyColumn(Modifier.weight(1f).appears(w.loaded && (w.chats.isNotEmpty() || !w.arriving)), keptList(w.loaded && (w.chats.isNotEmpty() || !w.arriving)), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (!w.loaded || w.chats.isEmpty() && w.arriving) item("bones") { Arriving { Column { Spacer(Modifier.height(8.dp)); BoneList(6, true, 68.dp) } } }
            else if (all.isEmpty()) item("none") { Nothing(if (q.isNotEmpty()) "Nothing found" else if (part == "unread") "All read" else "No chats yet", icon = Icon.Comment) }
            else items(all, { it.id }, { "chat" }) { c -> Box(Modifier.animateItem()) { ChatRow(c, now) } }
        }
    }
    if (pickPerson) PeopleSheet("New chat", null, null, w.people.values.filter { it.canChat && it.id != w.myId }, picked) { p -> picked(); if (p != null) s.go(chatWith(w, p)) }
}
/** Who wrote last, as the list says it: "You: ", "Maya: ", or nothing in a chat of two. */
fun lastLine(c: Chat, w: World): String { val me = c.lastWho == Overlay.ME || c.lastWho.equals("you", true) || c.lastWho.isNotEmpty() && (c.lastWho == w.myId || c.lastWho == w.me?.name)
    return if (me) "You: ${c.last}" else if (c.group && c.lastWho.isNotEmpty()) "${(w.people[c.lastWho]?.name ?: c.lastWho).substringBefore(' ')}: ${c.last}" else c.last }

@Composable private fun ChatRow(c: Chat, now: Long) { val s = shell; val w = s.world; val others = c.personIds.filter { it != w.myId }; val single = !c.group && others.size <= 1; val p = w.people[others.firstOrNull()]
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).tap { s.go(Route("chat", c.id)) }.padding(start = 18.dp, end = 20.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (single) Face(p, 44.dp, look.page, w.asOf == null, c.name) else GroupFace(c, w)
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) { Say(c.name.ifEmpty { p?.name ?: "Chat" }, 16f, weight = if (c.unread) Bold else FontWeight.Medium, lines = 1); Say(lastLine(c, w).replace('\n', ' '), 14f, if (c.unread) look.text else look.quiet, if (c.unread) FontWeight.Medium else FontWeight.Normal, 1, Modifier.padding(top = 3.dp)) }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) { Say(s.times.list(c.at, now), 12.5f, if (c.unread) look.accentText else look.faint); Box(Modifier.size(12.dp).then(if (c.unread) Modifier.clip(CircleShape).background(look.accent) else Modifier)) }
    }
}
@Composable private fun GroupFace(c: Chat, w: World) { val two = c.personIds.filter { it != w.myId }.let { ids -> ids.take(2).map { it to (w.people[it]?.name ?: "?") } }.ifEmpty { listOf(c.id to c.name) }
    Box(Modifier.size(44.dp)) { if (two.size == 1) Face(two[0].second, two[0].first, 44.dp) else { Face(two[0].second, two[0].first, 26.dp, Modifier.padding(start = 2.dp)); Box(Modifier.align(Alignment.BottomEnd).clip(CircleShape).background(look.page).padding(2.dp)) { Face(two[1].second, two[1].first, 26.dp) } } } }

// ---------------- one chat ----------------

@Composable fun ChatScreen(id: String, personId: String) { val s = shell; val w = s.world; val c = w.chats[id]; val now = rememberNow(60_000); val adding = rememberAdding(); val other = c?.personIds?.firstOrNull { it != w.myId } ?: personId; val p = w.people[other]; val group = c?.group == true || (c?.personIds?.count { it != w.myId } ?: 0) > 1
    var text by rememberSaveable { mutableStateOf("") }; var smiles by rememberSaveable { mutableStateOf(false) }; val name = c?.name?.ifEmpty { null } ?: p?.name ?: "Chat"
    val messages = remember(w.messages, id) { if (id.isEmpty()) emptyList() else w.messages.values.filter { it.chatId == id }.sortedBy { it.at } }
    val fetch = if (id.isEmpty()) null else rememberFetch("message", id, messages.isNotEmpty(), w.chats.values.sortedByDescending { it.at }.take(30).any { it.id == id })
    val about = if (id.isNotEmpty()) "chat|$id" else "person|$personId"
    val sent = w.of(about, Act.ChatSend).filter { r -> r.step.open || r.step.bad || r.step == Step.Done && now - r.endedAt < Request.SETTLE && messages.none { it.requestId == r.id } }.filter { r -> messages.none { it.requestId == r.id } }
    // The first message to somebody makes the chat.
    if (id.isEmpty()) LaunchedEffect(w.chats, sent.size) { w.people[personId]?.let { chatWith(w, it) }?.takeIf { it.id.isNotEmpty() }?.let(s.replace) }
    LaunchedEffect(id, c?.unread, w.on) { if (c?.unread == true) s.send(Wishes.read(id)) }
    val reading = rememberReading(); val run = rememberCoroutineScope(); val oldest = messages.firstOrNull()?.at ?: 0
    val top by remember { derivedStateOf { reading.list?.layoutInfo.let { i -> i != null && i.totalItemsCount > 20 && (i.visibleItemsInfo.lastOrNull()?.index ?: 0) >= i.totalItemsCount - 3 } } }
    var asked by remember(id) { mutableLongStateOf(0) }
    LaunchedEffect(top, oldest, w.on) { if (top && w.on && oldest > 0 && asked != oldest) { asked = oldest; s.crew.open("message", id, oldest) } }
    Column(Modifier.fillMaxSize()) {
        ChatBar(name, p.takeIf { !group }, c, group, now)
        // Newest first and upside down: it opens at the end, and stays there when a message comes.
        val rows = remember(messages) { rowsOf(messages, s.times).asReversed() }; val pending = sent.asReversed(); val keys = remember(rows, pending) { listOf(Reading.END) + pending.map { "sent " + it.id } + rows.map { it.key } }
        val newest = messages.lastOrNull()?.id.orEmpty(); val stay = remember { reading.back && newest != reading.seen }; val empty = remember { androidx.compose.foundation.lazy.LazyListState() }; val list = if (w.loaded && (id.isEmpty() || rows.isNotEmpty())) reading.open(keys, stay) else empty
        remember(keys) { reading.now(keys) }; SideEffect { reading.newest = newest }
        LazyColumn(Modifier.weight(1f), list, PaddingValues(top = 10.dp, bottom = 9.dp), reverseLayout = true, verticalArrangement = Arrangement.Top) {
            item(Reading.END, "end") { Spacer(Modifier.height(1.dp)) }
            items(pending, { "sent " + it.id }, { "mine" }) { r -> Column(Modifier.arrives(remember { reading.new("sent " + r.id) }).fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalAlignment = Alignment.End) { if (r.args.has("picture")) Say("A picture", 13f, look.quiet, modifier = Modifier.padding(bottom = 4.dp)); if (r.arg("text").isNotEmpty()) Bubble(r.arg("text"), true); if (slow(r)) WaitLine(r) else Say("Sending", 12f, look.faint, modifier = Modifier.padding(top = 4.dp, end = 4.dp)) } }
            items(rows, { it.key }, { it.kind }) { r -> Box(Modifier.arrives(remember { reading.new(r.key) })) { if (r.message == null) Say(s.times.day(r.day!!, s.times.day(now)), 12.5f, look.faint, FontWeight.Medium, align = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) else MessageRow(r.message, r.first, r.last, group) } }
            if (messages.isEmpty() && sent.isEmpty()) item("none") { if (fetch == null || c != null && c.last.isEmpty()) Nothing("Say hello", icon = Icon.Comment) else Missing(fetch, "message", id) { BubbleBones() } }
        }
        WriteBar(text, { text = it }, "Message ${if (group) name else name.substringBefore(' ')}", (text.isNotBlank() || adding.here) && !adding.busy.value, { IconButton(Icon.Plus, "Add a picture", look.quiet, act = adding.pick) }, { IconButton(Icon.Smile, "Emoji", look.quiet, 21f) { smiles = !smiles } },
            { if (adding.here || adding.busy.value || adding.failed.value) Added(adding, 64.dp, Modifier.padding(start = 20.dp, top = 10.dp)); Soft(Unit.takeIf { smiles }) { Smiles { text += it } } }) {
            if (s.send(Wishes.say(id.ifEmpty { null }, p, name.substringBefore(' '), text.trim(), adding.read())) != null) { text = ""; adding.clear(); smiles = false; run.launch { reading.toEnd(true) } }
        }
    }
}
private class Row2(val key: String, val kind: String, val message: Message?, val day: java.time.LocalDate?, val first: Boolean, val last: Boolean)
/** Messages one after another by the same person are one group: one face, and one time under the last. */
private fun rowsOf(all: List<Message>, times: Times): List<Row2> { val taken = HashSet<String>(); val out = ArrayList<Row2>(); all.forEachIndexed { i, m -> val d = times.day(m.at); val before = all.getOrNull(i - 1); val after = all.getOrNull(i + 1); val newDay = before == null || times.day(before.at) != d
    if (newDay) out += Row2("day $d", "day", null, d, false, false)
    fun same(o: Message?) = o != null && o.mine == m.mine && o.personId == m.personId && times.day(o.at) == d && kotlin.math.abs(o.at - m.at) < 5 * 60_000
    out += Row2(if (m.requestId.isNotEmpty() && taken.add(m.requestId)) "sent " + m.requestId else m.id, if (m.mine) "mine" else "theirs", m, null, !same(before), !same(after)) }; return out }

@Composable private fun ChatBar(name: String, p: Person?, c: Chat?, group: Boolean, now: Long) { val s = shell; val w = s.world; val off = w.asOf
    Column(Modifier.fillMaxWidth().background(look.page).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(Icon.Back, "Back") { s.back() }
            if (p != null || !group) Face(p, 36.dp, look.page, off == null, name) else if (c != null) GroupFace(c, w)
            Column(Modifier.weight(1f).padding(start = 12.dp)) { Say(name, 17f, weight = Semi, lines = 1)
                if (p != null) { val c1 = if (off != null) look.faint else when (p.state) { "in" -> look.ok; "break" -> look.warn; else -> look.quiet }; Say(stateName(p.state) + when { off != null -> " as of ${s.times.since(off, now)}"; p.state == "in" && p.place.isNotEmpty() -> ", ${p.place.lowercase()}"; else -> "" }, 13f, c1, lines = 1) }
                else if (c != null) Say("${c.personIds.size} people", 13f, look.faint, lines = 1) }
            IconButton(Icon.Video, "Call in Teams", look.quiet) { s.link(teamsLink(c?.id)) } }
        Box(Modifier.fillMaxWidth().height(1.dp).background(look.line))
    }
}
/** Teams' own link to a chat, where the call button is. Without a chat it opens Teams. */
fun teamsLink(chat: String?) = if (chat != null && Regex("19:[A-Za-z0-9_.@-]{5,200}").matches(chat)) "https://teams.microsoft.com/l/chat/${chat.replace(":", "%3A").replace("@", "%40")}/0" else "https://teams.microsoft.com"

@Composable private fun Bubble(text: String, mine: Boolean) = Box(Modifier.widthIn(max = 304.dp).clip(RoundedCornerShape(18.dp)).background(if (mine) look.card2 else look.card).padding(horizontal = 16.dp, vertical = 10.dp)) { Rich(text, size = 15.5f) }
@Composable private fun MessageRow(m: Message, first: Boolean, last: Boolean, group: Boolean) { val s = shell
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = if (first) 8.dp else 2.dp, bottom = 2.dp)) {
        if (!m.mine) Box(Modifier.width(36.dp).align(Alignment.Bottom).padding(bottom = if (last) 26.dp else 0.dp)) { if (last) Face(m.who.ifEmpty { s.person(m.personId)?.name ?: "?" }, m.personId.ifEmpty { m.who }, 28.dp) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), if (m.mine) Alignment.End else Alignment.Start) {
            if (group && first && !m.mine) Say(m.who.substringBefore(' '), 12.5f, look.faint, FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
            if (m.text.isNotBlank()) Bubble(m.text, m.mine)
            m.pictures.forEach { p -> key(p.ref) { val k = if (p.w > 0 && p.h > 0) p.h.toFloat() / p.w else .64f; Shot(p, Modifier.size(206.dp, (206 * k).coerceIn(90f, 300f).dp)) } }
            m.files.forEach { f -> Row(Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(14.dp)).background(look.card).padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Sign(Icon.File, 19f, look.quiet); Say(f, 14.5f, weight = FontWeight.Medium, lines = 2) } }
            m.issueKeys.forEach { k -> key(k) { IssueCard(k) } }
            if (last) Say(s.times.clock(m.at), 12f, look.faint, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}
@Composable private fun IssueCard(key: String) { val s = shell; val i = s.world.issues[key] ?: return
    Column(Modifier.width(263.dp).tap(RoundedCornerShape(14.dp)) { s.go(Route("issue", key)) }.background(look.page).border(1.dp, look.line, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 11.dp, top = 11.dp, bottom = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { KeyName(key, i.typeKind); Spacer(Modifier.weight(1f).widthIn(min = 8.dp)); Word(i.status, kindColor(i.statusKind)) }
        Say(i.title, 14.5f, weight = FontWeight.Medium, lines = 3, height = 20f, modifier = Modifier.padding(top = 5.dp))
    }
}
@Composable private fun BubbleBones() = Column(Modifier.fillMaxWidth().late().padding(16.dp), Arrangement.spacedBy(14.dp)) { listOf(.7f to false, .5f to false, .6f to true, .45f to false, .55f to true).forEach { (wide, mine) -> Box(Modifier.fillMaxWidth(), if (mine) Alignment.CenterEnd else Alignment.CenterStart) { Box(Modifier.fillMaxWidth(wide).height(46.dp).shimmer(RoundedCornerShape(18.dp))) } } }

private val smileys = listOf("\uD83D\uDC4D", "\uD83D\uDE42", "\uD83D\uDE04", "\uD83D\uDE02", "\uD83D\uDE4F", "\u2764\uFE0F", "\uD83C\uDF89", "\uD83D\uDC4F", "\uD83D\uDD25", "\u2705", "\uD83D\uDC40", "\uD83E\uDD14", "\uD83D\uDE05", "\uD83D\uDE22", "\uD83D\uDE80", "\uD83D\uDCAA")
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Smiles(add: (String) -> Unit) = FlowRow(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), maxItemsInEachRow = 8) { smileys.forEach { e -> Box(Modifier.weight(1f).height(48.dp).tap(CircleShape) { add(e) }, Alignment.Center) { Say(e, 22f) } } }
