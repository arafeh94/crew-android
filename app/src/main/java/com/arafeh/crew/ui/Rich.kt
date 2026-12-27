package com.arafeh.crew.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.arafeh.crew.*
import kotlin.math.roundToInt

/** The people and projects of the team, for the names and keys inside a text. */
val LocalKnown = staticCompositionLocalOf { Known() }
@Composable fun rememberKnown(s: Shell): Known { val was = remember { arrayOfNulls<Known>(1) }; val names by remember(s) { derivedStateOf { s.world.let { Triple(it.people, it.jira, it.issues) } } }
    // The same one for as long as it says the same: everything on the screen is read with it.
    return remember(names) { val w = s.world; Known(w.workers.flatMap { listOf(it.name, it.short) }.filter { it.length > 1 && it != "?" }.toSet(), w.jira.keys + w.issues.values.map { it.key.substringBeforeLast('-') }).let { n -> was[0]?.takeIf { it == n } ?: n.also { was[0] = it } } } }

/** How a text is written: what its blocks have in common. */
private class Pen(val size: Float, val height: Float, val color: Color, val weight: FontWeight, val open: (FileAt) -> Unit) { fun with(color: Color = this.color, weight: FontWeight = this.weight) = Pen(size, height, color, weight, open) }

/** Every longer text of the app: a ticket, a comment, a chat, an answer. [files] are the names in it that [open] a file. */
@Composable fun Rich(text: String, modifier: Modifier = Modifier, size: Float = 15f, height: Float = 22f, color: Color = look.text, weight: FontWeight = FontWeight.Normal, from: Source = Source.Answer, pictures: List<Pic> = emptyList(), files: Map<String, FileAt> = emptyMap(), selects: Boolean = true, open: (FileAt) -> Unit = {}) {
    val team = LocalKnown.current; val known = remember(team, files) { if (files.isEmpty()) team else team.copy(files = files) }
    val blocks = remember(text, pictures, known, from) { Texts.read(text, pictures, known, from) }; val now by rememberUpdatedState(open); val pen = remember(size, height, color, weight) { Pen(size, height, color, weight) { now(it) } }
    if (selects) SelectionContainer { Blocks(blocks, pen, modifier) } else Blocks(blocks, pen, modifier)
}
/** Reads a long text away from the screen, so that the page it is on opens at once. True when [Rich] can show it. */
@Composable fun isRead(text: String, pictures: List<Pic> = emptyList(), from: Source = Source.Answer): Boolean { val known = LocalKnown.current; if (text.length < 1500) return true
    val was = remember(text, pictures, known, from) { mutableStateOf(Texts.has(text, pictures, known, from)) }; LaunchedEffect(was) { if (!was.value) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Texts.read(text, pictures, known, from) }; was.value = true } }
    return was.value }
/** One part of a text that is read already. What can be selected is up to the page. */
@Composable fun RichPart(b: Block, modifier: Modifier = Modifier, size: Float = 15f, height: Float = 22f, open: (FileAt) -> Unit = {}) {
    val now by rememberUpdatedState(open); val color = look.text; val pen = remember(size, height, color) { Pen(size, height, color, FontWeight.Normal) { now(it) } }
    Box(modifier.fillMaxWidth()) { One(b, pen) }
}
@Composable private fun Blocks(all: List<Block>, pen: Pen, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(10.dp)) { all.forEach { One(it, pen) } }

@Composable private fun One(b: Block, pen: Pen) { when (b) {
    is Block.Text -> if (b.heading > 0) { val more = (4 - b.heading).coerceAtLeast(0) * 1.5f; Words(b.spans, Pen(pen.size + .5f + more, pen.height + more, pen.color, Semi, pen.open), Modifier.padding(top = 4.dp).semantics { heading() }) } else Words(b.spans, pen)
    is Block.Item -> Row(Modifier.padding(start = (b.level * 18).dp)) { if (b.done != null) Ticked(b.done, Modifier.inLine(pen, 18f)) else Say(b.mark, pen.size, look.quiet, height = pen.height, modifier = Modifier.widthIn(min = 10.dp)); Words(b.spans, if (b.done == true) pen.with(look.quiet) else pen, Modifier.padding(start = 8.dp)) }
    is Block.Quote -> { val line = look.line; Blocks(b.blocks, pen.with(look.quiet), Modifier.drawBehind { drawRect(line, size = Size(3.dp.toPx(), size.height)) }.padding(start = 13.dp)) }
    is Block.Code -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(look.strip).border(1.dp, look.line, RoundedCornerShape(10.dp)).horizontalScroll(rememberScrollState()).padding(12.dp)) { Say(b.text, 12.5f, family = Mono, height = 18f) }
    is Block.Table -> Grid(b, pen)
    is Block.Panel -> { val (c, icon) = when (b.type) { "note" -> look.review to Icon.File; "warning" -> look.warn to Icon.Warn; "success" -> look.ok to Icon.Check; "error" -> look.bad to Icon.Close; else -> look.info to Icon.Info }; val shape = RoundedCornerShape(12.dp)
        Row(Modifier.fillMaxWidth().clip(shape).background(look.soft(c)).border(1.dp, c.copy(alpha = .33f), shape).padding(12.dp)) { Sign(icon, 17f, c, modifier = Modifier.inLine(pen, 17f)); Blocks(b.blocks, pen, Modifier.weight(1f).padding(start = 10.dp)) } }
    is Block.Expand -> { var on by rememberSaveable(b.title) { mutableStateOf(false) }; val shape = RoundedCornerShape(12.dp)
        Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, look.line, shape)) { Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { stateDescription = if (on) "Open" else "Closed" }.tap { on = !on }.padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Sign(if (on) Icon.Down else Icon.Next, 16f, look.quiet); Say(b.title.ifEmpty { "Details" }, pen.size, weight = Semi, height = pen.height) }
            if (on) Blocks(b.blocks, pen, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp, top = 2.dp)) } }
    is Block.Media -> Attachments(b)
    Block.Line -> Rule(0.dp, 0.dp)
    is Block.Parts -> Frame("Parts", Icon.Board, "${b.items.size}") { b.items.forEach { val c = look.accentText; Entry(it, pen, Modifier.drawBehind { drawRoundRect(c, size = Size(3.dp.toPx(), size.height), cornerRadius = CornerRadius(1.5.dp.toPx())) }.padding(start = 13.dp)) } }
    is Block.Steps -> Frame("Steps", Icon.List, "${b.items.size}") { Numbered(b.items, pen) }
    is Block.Checklist -> Frame(b.title.ifEmpty { "Checklist" }, Icon.Task, "${b.items.count { it.done }} of ${b.items.size} done") { b.items.forEach { Row { Ticked(it.done, Modifier.inLine(pen, 18f)); Words(it.text, if (it.done) pen.with(look.quiet) else pen, Modifier.padding(start = 10.dp)) } } }
    is Block.Callout -> { val (c, icon, name) = when (b.tone) { "warn" -> Triple(look.warn, Icon.Warn, "Heads up"); "decision" -> Triple(look.review, Icon.Flag, "Decision"); "risk" -> Triple(look.bad, Icon.Warn, "Risk"); else -> Triple(look.info, Icon.Info, "Note") }
        Frame(name, icon, tint = c) { if (b.title.isNotEmpty()) Say(b.title, pen.size, weight = Semi, height = pen.height); if (b.blocks.isNotEmpty()) Blocks(b.blocks, pen) } }
    is Block.Scope -> Frame("Scope", Icon.Aim) { Sides({ Side("In scope", look.ok) { Marked(b.inside, Icon.Check, look.ok, pen) } }, { Side("Out of scope", look.quiet) { Marked(b.outside, Icon.Close, look.quiet, pen) } }); b.extra.forEach { Words(it, pen) } }
    is Block.Files -> Frame("Files", Icon.Folder, "${b.items.size}") { b.items.forEach { f -> Row { Sign(Icon.File, 16f, look.quiet, modifier = Modifier.padding(top = 3.dp)); Column(Modifier.padding(start = 10.dp)) { if (f.repo.isNotEmpty()) Say(f.repo, 12.5f, look.quiet, Semi); Say(f.path, 13f, family = Mono, height = 19f); f.note?.let { Words(it, pen.with(look.quiet)) } } } } }
    is Block.Api -> Frame("API", Icon.Code, "${b.items.size}") { b.items.forEach { e -> val c = when (e.method) { "GET" -> look.ok; "POST" -> look.info; "PUT", "PATCH" -> look.warn; "DELETE" -> look.bad; else -> look.quiet }
        Row { Box(Modifier.widthIn(min = 58.dp).clip(RoundedCornerShape(6.dp)).background(look.soft(c)).padding(horizontal = 6.dp, vertical = 3.dp), Alignment.Center) { Say(e.method.ifEmpty { "API" }, 11.5f, c, Semi, family = Mono) }; Column(Modifier.padding(start = 10.dp)) { Say(e.path, 13f, family = Mono, height = 20f); e.note?.let { Words(it, pen.with(look.quiet)) } } } } }
    is Block.Repro -> Frame("Reproduce", Icon.Bug) { if (b.env.isNotEmpty()) Row { Say("Where", pen.size, look.quiet, Semi, height = pen.height); Say(b.env, pen.size, height = pen.height, modifier = Modifier.padding(start = 10.dp)) }; Numbered(b.steps.map { Named(it, null) }, pen, false)
        if (b.expected != null || b.actual != null) Sides({ Outcome("Expected", look.ok, b.expected, pen) }, { Outcome("Actual", look.bad, b.actual, pen) }); b.extra.forEach { Words(it, pen) } }
    is Block.Compare -> Frame("Compare", Icon.Split) { Sides({ Side(b.leftName, look.quiet) { Marked(b.left, null, look.quiet, pen) } }, { Side(b.rightName, look.accentText) { Marked(b.right, null, look.accentText, pen) } }); b.extra.forEach { Words(it, pen) } }
    is Block.Links -> { val s = shell; Frame("Linked issues", Icon.Link, "${b.items.size}", 2.dp) { b.items.forEach { l -> val i = s.world.issues[l.key]
        if (l.key.isEmpty()) Words(l.relation, pen, Modifier.padding(vertical = 6.dp)) else Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap(RoundedCornerShape(8.dp), "Open ${l.key}") { s.go(Route("issue", l.key)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) { Say(l.key, 13.5f, look.accentText, Semi, 1); if (l.relation.isNotEmpty()) Say(l.relation.words(), pen.size, look.quiet, height = pen.height) }; if (i != null) Word(i.status, kindColor(i.statusKind)) } } } }
    is Block.Unknown -> { val line = look.line; Column(Modifier.fillMaxWidth().drawBehind { drawRoundRect(line, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))), cornerRadius = CornerRadius(12.dp.toPx())) }.padding(14.dp), Arrangement.spacedBy(8.dp)) { if (b.type.isNotEmpty()) Say(b.type.replaceFirstChar(Char::uppercase), 13f, look.quiet, Semi); Blocks(b.blocks, pen) } }
} }

// ---------------- pieces of the cards ----------------

/** The card around a Crew block: its name on top, and how many there are. */
@Composable private fun Frame(name: String, icon: Icon, extra: String? = null, gap: Dp = 10.dp, tint: Color? = null, content: @Composable ColumnScope.() -> Unit) { val shape = RoundedCornerShape(14.dp); val ink = tint ?: look.quiet
    Column(Modifier.fillMaxWidth().clip(shape).background(if (tint == null) look.card else look.soft(tint)).border(1.dp, tint?.copy(alpha = .33f) ?: look.line, shape).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Sign(icon, 16f, ink); Say(name, 13f, ink, Semi, modifier = Modifier.weight(1f, false)); if (extra != null) Say(extra, 13f, look.faint, lines = 1) }
        Column(verticalArrangement = Arrangement.spacedBy(gap), content = content)
    }
}
@Composable private fun Entry(e: Named, pen: Pen, modifier: Modifier = Modifier) = Column(modifier) { Words(e.title, pen.with(weight = Semi)); e.note?.let { Words(it, pen.with(look.quiet)) } }
@Composable private fun ColumnScope.Numbered(all: List<Named>, pen: Pen, strong: Boolean = true) = all.forEachIndexed { i, e -> Row { Box(Modifier.defaultMinSize(24.dp, 24.dp).clip(CircleShape).background(look.soft(look.accentText)).padding(horizontal = 5.dp), Alignment.Center) { Say("${i + 1}", 12f, look.accentText, Semi, 1) }; (if (strong) Entry(e, pen, Modifier.padding(start = 10.dp, top = 1.dp)) else Words(e.title, pen, Modifier.padding(start = 10.dp, top = 1.dp))) } }
@Composable private fun Side(name: String, color: Color, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Say(name, 13f, color, Semi); content() }
@Composable private fun Marked(all: List<List<Span>>, icon: Icon?, color: Color, pen: Pen) { if (all.isEmpty()) Say("None listed", pen.size, look.faint); all.forEach { Row { if (icon != null) Sign(icon, 16f, color, modifier = Modifier.inLine(pen, 16f)) else Say("\u2022", pen.size, look.quiet, height = pen.height); Words(it, pen, Modifier.padding(start = 8.dp)) } } }
@Composable private fun Outcome(name: String, color: Color, text: List<Span>?, pen: Pen) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(look.soft(color)).padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(4.dp)) { Say(name, 13f, color, Semi); if (text == null) Say("Not given", pen.size, look.quiet) else Words(text, pen) }
/** Beside each other where there is room, as on a tablet; under each other on a phone. */
@Composable private fun Sides(left: @Composable () -> Unit, right: @Composable () -> Unit) = if (LocalConfiguration.current.screenWidthDp >= 600) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Box(Modifier.weight(1f)) { left() }; Box(Modifier.weight(1f)) { right() } } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { left(); right() }
/** In the middle of the first line, however big the letters are. */
@Composable private fun Modifier.inLine(pen: Pen, size: Float) = padding(top = ((with(LocalDensity.current) { pen.height.sp.toDp() } - size.dp) / 2).coerceAtLeast(0.dp))
@Composable private fun Ticked(done: Boolean, modifier: Modifier = Modifier) = Box(modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).then(if (done) Modifier.background(look.soft(look.ok)) else Modifier.border(1.5.dp, look.faint, RoundedCornerShape(5.dp))).semantics { contentDescription = if (done) "Done" else "Not done" }, Alignment.Center) { if (done) Sign(Icon.Check, 14f, look.ok) }

/** Pictures in a row that scrolls, files and pictures that aren't there as chips with their names. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Attachments(b: Block.Media) = Column(Modifier.padding(start = if (b.level < 0) 0.dp else (b.level * 18 + 18).dp), Arrangement.spacedBy(8.dp)) {
    val (here, named) = b.all.partition { it.pic != null }; PictureRow(here.mapNotNull { it.pic }.distinctBy { it.ref }, side = 0.dp)
    if (named.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { named.forEach { a -> Row(Modifier.clip(RoundedCornerShape(10.dp)).background(look.card2).padding(horizontal = 11.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Sign(if (a.image) Icon.Camera else Icon.File, 16f, look.quiet); Say(a.label(), 13.5f, weight = FontWeight.Medium, lines = 2) } } }
}

/** A table that keeps its columns in line, and scrolls sideways when it is wider than the screen. */
@Composable private fun Grid(b: Block.Table, pen: Pen) { val shape = RoundedCornerShape(10.dp); val line = look.line; val columns = b.rows.maxOf { it.size }; val rows = b.rows.take(MOST_ROWS)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().clip(shape).border(1.dp, line, shape).horizontalScroll(rememberScrollState()), propagateMinConstraints = true) {
            Layout({ rows.forEachIndexed { r, row -> repeat(columns) { c -> Box(Modifier.then(if (b.header && r == 0) Modifier.background(look.card2) else Modifier).drawBehind { if (r > 0) drawLine(line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()); if (c > 0) drawLine(line, Offset.Zero, Offset(0f, size.height), 1.dp.toPx()) }.padding(horizontal = 11.dp, vertical = 8.dp)) { Words(row.getOrNull(c).orEmpty(), if (b.header && r == 0) pen.with(weight = Semi) else pen, small = true) } } } }) { cells, room ->
                val wide = IntArray(columns) { c -> rows.indices.maxOf { r -> cells[r * columns + c].maxIntrinsicWidth(Int.MAX_VALUE) }.coerceIn(44.dp.roundToPx(), 230.dp.roundToPx()) }
                val spare = room.minWidth - wide.sum(); if (spare > 0) for (c in wide.indices) wide[c] += spare / columns + if (c < spare % columns) 1 else 0
                val high = IntArray(rows.size) { r -> (0 until columns).maxOf { c -> cells[r * columns + c].minIntrinsicHeight(wide[c]) } }
                val put = cells.mapIndexed { i, m -> m.measure(androidx.compose.ui.unit.Constraints.fixed(wide[i % columns], high[i / columns])) }
                layout(wide.sum(), high.sum()) { var y = 0; for (r in rows.indices) { var x = 0; for (c in 0 until columns) { put[r * columns + c].place(x, y); x += wide[c] }; y += high[r] } }
            }
        }
        if (b.rows.size > MOST_ROWS) Say("${b.rows.size - MOST_ROWS} more rows are on your PC", 13f, look.faint)
    }
}
private const val MOST_ROWS = 150

// ---------------- words ----------------

private class Place(val from: Int, val to: Int, val name: String, val file: FileAt)

/** Spans as one text. A name that opens a file has a place of its own to touch, bigger than its letters. */
@Composable private fun Words(spans: List<Span>, pen: Pen, modifier: Modifier = Modifier, small: Boolean = false) { if (spans.isEmpty()) return
    val p = look; val s = shell; val places = remember(spans) { ArrayList<Place>() }
    val text = remember(spans, p) { places.clear(); buildAnnotatedString { for (x in spans) painted(x, p, s, places) } }; val size = if (small) pen.size - 1 else pen.size; val height = if (small) pen.height - 2 else pen.height; val style = style(size, pen.color, pen.weight, height)
    val signs = if (spans.none { it.at != null }) emptyMap() else mapOf("file" to InlineTextContent(Placeholder(1.35.em, 1.05.em, PlaceholderVerticalAlign.TextCenter)) { Sign(Icon.File, size, p.quiet) }, "picture" to InlineTextContent(Placeholder(1.35.em, 1.05.em, PlaceholderVerticalAlign.TextCenter)) { Sign(Icon.Camera, size, p.quiet) })
    if (places.isEmpty()) return BasicText(text, modifier, style, inlineContent = signs)
    var at by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    Box(modifier) { BasicText(text, Modifier, style, onTextLayout = { at = it }, inlineContent = signs)
        // On the PC's word the name is a file. Its place grows to a finger's height, but never over the next one's.
        val done = at; if (done != null) Layout({ places.forEach { f -> Box(Modifier.tap(RoundedCornerShape(6.dp), "Open") { pen.open(f.file) }.semantics { contentDescription = "Open ${f.name}" }) } }, Modifier.matchParentSize()) { all, room ->
            val tall = 44.dp.toPx(); val end = done.layoutInput.text.length; val boxes = places.map { f -> val a = f.from.coerceAtMost(end - 1); val z = (f.to - 1).coerceIn(a, end - 1); val first = done.getLineForOffset(a); val last = done.getLineForOffset(z); val one = first == last
                floatArrayOf(if (one) done.getBoundingBox(a).left else 0f, done.getLineTop(first), if (one) done.getBoundingBox(z).right else done.size.width.toFloat(), done.getLineBottom(last)) }
            val put = all.mapIndexed { i, m -> val b = boxes[i]; val grow = ((tall - (b[3] - b[1])) / 2).coerceAtLeast(0f); fun beside(o: FloatArray) = o[0] < b[2] && o[2] > b[0]
                val up = boxes.filterIndexed { k, o -> k != i && beside(o) && o[3] <= b[1] + 1 }.maxOfOrNull { (b[1] - it[3]) / 2 }?.coerceIn(0f, grow) ?: grow; val down = boxes.filterIndexed { k, o -> k != i && beside(o) && o[1] >= b[3] - 1 }.minOfOrNull { (it[1] - b[3]) / 2 }?.coerceIn(0f, grow) ?: grow
                m.measure(androidx.compose.ui.unit.Constraints.fixed((b[2] - b[0]).roundToInt().coerceAtLeast(1), (b[3] - b[1] + up + down).roundToInt().coerceAtLeast(1))) to IntOffset(b[0].roundToInt(), (b[1] - up).roundToInt()) }
            layout(room.minWidth, room.minHeight) { put.forEach { (m, to) -> m.place(to) } }
        }
    }
}
private fun AnnotatedString.Builder.painted(x: Span, p: Palette, s: Shell, places: ArrayList<Place>) {
    val struck = if (x.struck) TextDecoration.LineThrough else null; val under = if (x.under) TextDecoration.Underline else null; val line = if (struck != null && under != null) TextDecoration.combine(listOf(struck, under)) else struck ?: under
    val st = SpanStyle(fontWeight = if (x.bold) Semi else null, fontStyle = if (x.italic) FontStyle.Italic else null, fontFamily = if (x.code) Mono else null, background = if (x.code) p.card2 else Color.Unspecified, textDecoration = line)
    val pic = x.at?.pic; val issue = x.issue
    if (x.at != null && length > 0 && !toAnnotatedString().text.last().isWhitespace()) append(" ")
    when {
        x.file != null -> { val from = length; withStyle(SpanStyle(color = p.info, fontWeight = FontWeight.Medium, textDecoration = line)) { append(x.text) }; places += Place(from, length, x.text, x.file) }
        pic != null -> withLink(LinkAnnotation.Clickable("picture", TextLinkStyles(st.copy(color = p.info))) { s.go(Route("picture", pic.ref, pic.name)) }) { appendInlineContent("picture", " "); append(x.text) }
        x.at != null -> { appendInlineContent(if (x.at.image) "picture" else "file", " "); withStyle(st.copy(fontWeight = FontWeight.Medium)) { append(x.text) } }
        issue != null -> withLink(LinkAnnotation.Clickable(issue, TextLinkStyles(st.copy(color = p.accentText, fontWeight = FontWeight.Medium))) { s.go(Route("issue", issue)) }) { append(x.text) }
        x.link != null -> withLink(LinkAnnotation.Clickable(x.link, TextLinkStyles(st.copy(color = p.info))) { s.link(x.link) }) { append(x.text) }
        x.person -> withStyle(st.copy(color = p.accentText, fontWeight = FontWeight.Medium)) { append(x.text) }
        else -> withStyle(st) { append(x.text) }
    }
}
