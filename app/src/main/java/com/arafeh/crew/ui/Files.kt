package com.arafeh.crew.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.math.abs

private fun icon(d: Doc) = if (d.format.isNotEmpty()) Icon.File else when (d.kind) { "design" -> Icon.Aim; "picture" -> Icon.Photo; "markdown" -> Icon.List; "code" -> Icon.Code; else -> Icon.File }
private fun kindName(d: Doc) = when (d.format) { "pdf" -> "PDF"; "word" -> "Word"; "sheet" -> "Excel"; else -> null } ?: when (d.kind) { "design" -> "Design"; "picture" -> "Picture"; "markdown" -> "Text"; "code" -> d.name.substringAfterLast('.', "").uppercase().takeIf { it.length in 1..5 } ?: "Text"; else -> "File" }
@Composable private fun Kind(d: Doc, size: Float = 21f) = Sign(icon(d), size, if (d.format.isEmpty() && (d.kind == "design" || d.kind == "picture")) look.info else look.quiet)
private fun mine(d: Doc) = d.how == "made" || d.how == "changed"

/** The files an answer made or changed. Only what the list says: nothing of a file is on the phone before it is opened. */
@Composable fun FileCards(x: Turn) { val s = shell; val files = remember(x.files) { x.files.filter(::mine) }; if (files.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) { Say(if (files.size == 1) "1 file" else "${files.size} files", 14f, look.quiet, Semi, modifier = Modifier.weight(1f)); TextBtn("See all") { s.go(Route("files", x.threadId)) } }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 10.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) { files.take(20).forEach { d -> key(d.ref) {
        Column(Modifier.width(166.dp).fillMaxHeight().tap(RoundedCornerShape(14.dp), "Open") { s.go(Route("file", d.ref, "cards|${x.id}|0")) }.background(look.card).padding(14.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(look.card2), Alignment.Center) { Kind(d) }
            Say(d.name, 14f, weight = Semi, lines = 2, height = 19f, modifier = Modifier.padding(top = 12.dp)); Spacer(Modifier.weight(1f)); Row(Modifier.padding(top = 3.dp), Arrangement.spacedBy(8.dp)) { Say(kindName(d), 12.5f, look.quiet, lines = 1); Counts(d.added, d.removed) }
        } } } }
}

/** Every file of a chat, each once and the newest first: what the answers here say, and the PC's own list once it came. */
@Composable private fun rememberDocs(id: String): Pair<List<Doc>, Docs?> { val s = shell; val w = s.world; val list by remember(id) { s.crew.heavy("files", id) }.collectAsState(null)
    val here = remember(w.turns, id) { w.turns.values.filter { it.threadId == id }.sortedByDescending { it.n }.flatMap { it.files }.filter(::mine) }; val pc = list as? Docs
    return remember(here, pc) { val all = LinkedHashMap<String, Doc>(); (here + pc?.files.orEmpty().filter(::mine)).forEach { d -> val was = all[d.ref]; if (was == null) all[d.ref] = d else if (d.how == "made" && was.how != "made") all[d.ref] = was.copy(how = "made") }; all.values.toList() } to pc }

@Composable fun FilesScreen(id: String) { val s = shell; val w = s.world; val (all, pc) = rememberDocs(id); val fetch = rememberFetch("files", id, pc != null)
    Column(Modifier.fillMaxSize()) { Bar("Files", w.talks[id]?.title)
        LazyColumn(Modifier.weight(1f).appears(all.isNotEmpty()), keptList(all.isNotEmpty()), contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            if (all.isEmpty()) item("none") { if (pc != null) Nothing("No files yet", icon = Icon.File) else Missing(fetch, "files", id) { Spacer(Modifier.height(8.dp)); BoneList(5, tall = 68.dp) } }
            listOf("Made" to all.filter { it.how == "made" }, "Changed" to all.filter { it.how == "changed" }).forEach { (name, list) -> if (list.isNotEmpty()) {
                item("part $name") { Section(name, Modifier.animateItem()) }
                itemsIndexed(list, { _, d -> d.ref }, { _, _ -> "file" }) { i, d -> Part(i == 0, i == list.lastIndex, 60.dp) { Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).tap { s.go(Route("file", d.ref, "list|$id|0")) }.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(look.card2), Alignment.Center) { Kind(d) }; Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Say(d.name, 15f, weight = FontWeight.Medium, lines = 1); if (d.folder.isNotEmpty()) Say(d.folder, 13f, look.faint, lines = 1) }
                    Counts(d.added, d.removed); Spacer(Modifier.width(9.dp)); Sign(Icon.Next, 16f, look.faint) } } }
            } }
            if (pc?.more == true) item("more") { Say("Older ones are on your PC", 13f, look.faint, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(20.dp)) }
        }
    }
}

// ---------------- one file ----------------

/** What the phone has of a file. Null as long as the phone itself is still looking. */
private class Got(val content: Content?)

/** [more] says where it was opened: "link" shows this file alone, "cards" and "list" also go to the next one. Then the answer or the chat, and a line. */
@Composable fun FileScreen(ref: String, more: String) { val s = shell; val w = s.world; val (way, of, at) = more.split('|').let { Triple(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }.toIntOrNull() ?: 0) }
    val thread = if (way == "list") of else of.substringBeforeLast('/'); val docs = rememberDocs(thread).first; val turn = w.turns[of]
    val all = remember(docs, turn, ref) { when (way) { "list" -> listOf("made", "changed").flatMap { h -> docs.filter { it.how == h } }; "cards" -> turn?.files.orEmpty().filter(::mine); else -> listOfNotNull(turn?.files?.find { it.ref == ref }) } }
    // By its name and not by its place: a new file must not change the one that is read.
    var now by rememberSaveable { mutableStateOf(ref) }; val n = all.indexOfFirst { it.ref == now }; val d = all.getOrNull(n); var page by rememberSaveable { mutableIntStateOf(1) }
    if (d == null) return Column(Modifier.fillMaxSize()) { Bar("File"); if (w.loaded) Nothing("It isn't here any more", icon = Icon.File) else Bones(Modifier.padding(20.dp)) }
    fun to(k: Int) { all.getOrNull(k)?.let { now = it.ref; page = 1 } }
    val key = if (page > 1) "${d.ref}/$page" else d.ref; val got by remember(key) { s.crew.heavy("file", key).map { Got(it as? Content) }.flowOn(Dispatchers.Default) }.collectAsState(null); val c = got?.content?.takeIf { it.key == key }
    val first by remember(d.ref) { s.crew.heavy("file", d.ref).map { (it as? Content)?.pages.orEmpty() } }.collectAsState(emptyList()); val line = if (now == ref) at else 0
    val fetch = if (d.kind == "other") Fetch.Failed("") else if (got == null) Fetch.Loading else key(key) { rememberFetch("file", key, c != null, false, line, if (c != null && (line == 0 || !c.cut || line in c.from until c.from + c.text.count { it == '\n' } + 1)) c.changed else 0) }
    val seen = d.kind == "design" || d.kind == "picture"
    Column(Modifier.fillMaxSize()) {
        Bar(d.name, d.folder, listOfNotNull(if (c != null && c.text.isNotEmpty()) "Copy the text" to { s.copy(c.text) } else null, "Copy the name" to { s.copy(listOf(d.folder, d.name).filter { it.isNotEmpty() }.joinToString("/")) }, if (seen && d.diff.isNotEmpty()) "Changes" to { s.go(Route("diffs", of, "=" + d.diff)) } else null,
            if (seen) "Ask about it" to { s.go(Route("talk", thread, ABOUT + d.ref)) } else null, if (d.kind != "other") "Get it again" to { s.crew.open("file", key, force = true, line = line) } else null))
        Box(Modifier.weight(1f).fillMaxWidth().then(key(key) { Modifier.appears(c != null) })) { key(key) { when {
            d.kind == "other" -> Nothing("It can't be shown here", icon = Icon.File, sub = "This kind of file opens on your PC.")
            seen -> Seen(d, c, first, page, { page = it }, fetch, key, if (all.size > 1) ({ to(n + it) }) else null)
            c == null -> Missing(fetch, "file", key) { Bones(Modifier.padding(20.dp), listOf(.5f, .8f, .7f, .9f, .4f, .75f, .6f, .85f)) }
            c.text.isBlank() -> Nothing("It is empty", icon = Icon.File)
            // A line, or a very long text, is found better in the lines themselves.
            d.kind == "markdown" && line == 0 && c.from == 1 && c.text.length <= Markdown.MOST -> if (!isRead(c.text)) Bones(Modifier.padding(20.dp), listOf(.5f, .8f, .7f, .9f, .4f, .75f, .6f, .85f)) else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) { Rich(c.text, size = 15.5f, height = 23f); if (c.cut) Say("The rest is on your PC", 13f, look.faint, modifier = Modifier.padding(top = 20.dp)) }
            else -> Lines(c, line)
        } } }
        val buttons = !seen && c != null
        if (buttons || all.size > 1) Column(Modifier.fillMaxWidth().background(look.strip).navigationBarsPadding()) { Rule(0.dp, 0.dp)
            if (buttons) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = if (all.size > 1) 0.dp else 10.dp), Arrangement.spacedBy(10.dp)) { if (d.diff.isNotEmpty()) Btn("Changes", modifier = Modifier.weight(1f), tall = 48.dp) { s.go(Route("diffs", of, "=" + d.diff)) }; Btn("Ask about it", modifier = Modifier.weight(1f), tall = 48.dp) { s.go(Route("talk", thread, ABOUT + d.ref)) } }
            if (all.size > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(Icon.Back, "The file before", size = 22f, on = n > 0) { to(n - 1) }; Say("File ${n + 1} of ${all.size}", 15f, weight = Semi, lines = 1, modifier = Modifier.weight(1f), align = TextAlign.Center); IconButton(Icon.Next, "The next file", size = 22f, on = n < all.lastIndex) { to(n + 1) } }
        } else Spacer(Modifier.navigationBarsPadding())
    }
}

/** A picture, or a design's page: two fingers make it bigger, a swipe goes to the next file. */
@Composable private fun Seen(d: Doc, c: Content?, first: List<Page>, page: Int, pick: (Int) -> Unit, fetch: Fetch, key: String, move: ((Int) -> Unit)?) {
    val picture by produceState<Pair<Content, android.graphics.Bitmap?>?>(null, c) { value = if (c == null) null else c to withContext(Dispatchers.Default) { c.picture?.let(Pictures::read) } }; var zoom by remember { mutableFloatStateOf(1f) }; var pan by remember { mutableStateOf(Offset.Zero) }
    val hand = rememberTransformableState { z, by, _ -> zoom = (zoom * z).coerceIn(1f, 8f); pan = if (zoom == 1f) Offset.Zero else pan + by }; val pages = c?.pages?.ifEmpty { null } ?: first; val p = pages.getOrNull(page - 1); val go by rememberUpdatedState(move)
    Column(Modifier.fillMaxSize().background(look.strip)) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(0.dp)).pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (zoom > 1f) { zoom = 1f; pan = Offset.Zero } else zoom = 2.5f }) }.pointerInput(Unit) { awaitEachGesture {
            val from = awaitFirstDown(false); var to = from.position; var fingers = 1; do { val e = awaitPointerEvent(); fingers = maxOf(fingers, e.changes.size); e.changes.firstOrNull { it.id == from.id }?.let { to = it.position } } while (e.changes.any { it.pressed })
            val x = to.x - from.position.x; if (fingers == 1 && zoom == 1f && abs(x) > 72.dp.toPx() && abs(x) > 2 * abs(to.y - from.position.y)) go?.invoke(if (x < 0) 1 else -1) } }.transformable(hand, { zoom > 1f }), Alignment.Center) {
            val b = picture?.second; when {
                b != null -> Image(b.asImageBitmap(), d.name, Modifier.fillMaxSize().padding(16.dp).graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y })
                c == null || picture?.first !== c -> Missing(fetch, "file", key) { val wide = if (p != null && p.w > 0 && p.h > 0) (p.w.toFloat() / p.h).coerceIn(.5f, 3f) else 1.4f; Box(Modifier.padding(24.dp).fillMaxWidth(if (wide < 1) wide else 1f).aspectRatio(wide).late().shimmer(RoundedCornerShape(12.dp)).semantics { contentDescription = "Loading" }) }
                else -> Nothing("It can't be shown", icon = Icon.Photo) }
        }
        if (p != null && (pages.size > 1 || p.name.isNotEmpty() || c?.morePages == true)) Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            if (p.name.isNotEmpty()) Say(p.name, 15f, weight = Semi, lines = 1, modifier = Modifier.padding(horizontal = 20.dp)); listOf(if (p.w > 0 && d.format.isEmpty()) "${p.w} \u00d7 ${p.h}" else "", if (pages.size > 1) "page $page of ${pages.size}" else "").filter { it.isNotEmpty() }.joinToString(", ").let { if (it.isNotEmpty()) Say(it, 13f, look.quiet) }
            if (c?.morePages == true) Say("The rest is on your PC", 13f, look.faint)
            if (pages.size > 1) { val strip = rememberLazyListState((page - 1).coerceAtLeast(0)); LazyRow(Modifier.padding(top = 8.dp), strip, PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(pages, { i, _ -> i }) { i, x -> val on = i + 1 == page; Box(Modifier.size(56.dp, 48.dp).semantics { selected = on; contentDescription = "Page ${i + 1}" + if (x.name.isEmpty()) "" else ", ${x.name}" }.tap(RoundedCornerShape(10.dp), role = Role.Tab) { pick(i + 1) }.background(if (on) look.card2 else look.card).border(1.dp, if (on) look.accentText else look.line, RoundedCornerShape(10.dp)), Alignment.Center) { Say("${i + 1}", 14f, if (on) look.text else look.quiet, Semi) } } } }
        }
    }
}

/** The lines of a text, with their numbers. [at] is the one it opens at. */
@Composable private fun Lines(c: Content, at: Int) { val lines by produceState<List<String>?>(null, c) { value = withContext(Dispatchers.Default) { c.text.replace("\r\n", "\n").removeSuffix("\n").split('\n') } }; val all = lines ?: return; val list = rememberLazyListState(); val k = at - c.from; var went by rememberSaveable(c.key) { mutableStateOf(false) }
    val before = if (c.from > 1) 1 else 0; LaunchedEffect(all) { if (!went && k in all.indices) { list.scrollToItem((k + before - 4).coerceAtLeast(0)); went = true } }
    val wide = ("${c.from + all.size}".length * 9 + 16).coerceAtLeast(44); val p = look
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(vertical = 10.dp)) {
        if (before > 0) item("before") { Say("What comes before is on your PC", 13f, look.faint, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(16.dp)) }
        itemsIndexed(all, { i, _ -> i }, { _, _ -> "line" }) { i, l -> Row(Modifier.fillMaxWidth().then(if (i == k) Modifier.background(look.soft(look.accentText)) else Modifier).padding(vertical = 2.dp)) {
            Say("${c.from + i}", 12f, if (i == k) look.accentText else look.faint, align = TextAlign.End, family = Mono, height = 20f, lines = 1, modifier = Modifier.widthIn(min = wide.dp).padding(end = 12.dp))
            val text = l.take(LONGEST).replace("\t", "    "); val lead = text.takeWhile { it == ' ' }.length.coerceAtMost(24); Say(remember(text, p) { painted(text.drop(lead), p) }, 13f, height = 20f, family = Mono, modifier = Modifier.weight(1f).padding(start = (lead * 7.8f).dp, end = 12.dp)) } }
        if (c.cut) item("cut") { Say("The rest is on your PC", 13f, look.faint, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(20.dp)) }
    }
}
private const val LONGEST = 5000
private val pieces = Regex("(\"(?:[^\"\\\\]|\\\\.){0,1000}\"|'(?:[^'\\\\]|\\\\.){0,1000}'|`[^`]{0,1000}`)|((?<![:\\w])//.*$|(?<!\\S)#(?![\\da-fA-F]{3,8}\\b).*$|/\\*.*?\\*/|<!--.*?-->)|\\b(\\d[\\d_.]*)\\b|\\b(abstract|and|as|async|await|break|case|catch|class|const|continue|data|def|default|del|do|elif|else|enum|except|export|extends|false|final|finally|fn|for|from|fun|func|function|if|implements|import|in|interface|is|lambda|let|match|namespace|new|nil|None|not|null|object|or|override|package|pass|private|protected|public|raise|readonly|record|return|sealed|self|static|struct|super|switch|this|throw|true|True|False|try|type|undefined|using|val|var|void|when|where|while|with|yield)\\b")
/** Enough colour to read code by: words of the language, texts, numbers and remarks. */
private fun painted(l: String, p: Palette): AnnotatedString = AnnotatedString(l, if (l.length > 1500) emptyList() else pieces.findAll(l).map { m -> AnnotatedString.Range(SpanStyle(color = when { m.groups[1] != null -> p.ok; m.groups[2] != null -> p.faint; m.groups[3] != null -> p.info; else -> p.review }), m.range.first, m.range.last + 1) }.toList())
