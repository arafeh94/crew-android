package com.arafeh.crew.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arafeh.crew.Person

val Semi = FontWeight.SemiBold
val Bold = FontWeight.Bold

/** All text goes through here. [height] is the line height, for text of more than one line. */
@Composable fun Say(text: String, size: Float = 15f, color: Color = look.text, weight: FontWeight = FontWeight.Normal, lines: Int = Int.MAX_VALUE, modifier: Modifier = Modifier, align: TextAlign? = null, height: Float = 0f, family: FontFamily = Inter) =
    androidx.compose.foundation.text.BasicText(text, modifier, style(size, color, weight, height, family, align), maxLines = lines, overflow = TextOverflow.Ellipsis)
@Composable fun Say(text: AnnotatedString, size: Float = 15f, color: Color = look.text, weight: FontWeight = FontWeight.Normal, lines: Int = Int.MAX_VALUE, modifier: Modifier = Modifier, height: Float = 0f, family: FontFamily = Inter) =
    androidx.compose.foundation.text.BasicText(text, modifier, style(size, color, weight, height, family), maxLines = lines, overflow = TextOverflow.Ellipsis)

fun style(size: Float, color: Color, weight: FontWeight = FontWeight.Normal, height: Float = 0f, family: FontFamily = Inter, align: TextAlign? = null) =
    TextStyle(color = color, fontSize = size.sp, fontWeight = weight, fontFamily = family, lineHeight = (if (height > 0) height else size * 1.36f).sp, textAlign = align ?: TextAlign.Unspecified,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

@Composable fun Sign(icon: Icon, size: Float = 22f, tint: Color = look.text, says: String? = null, modifier: Modifier = Modifier, filled: Boolean = false) =
    MaterialIcon(icon.at(size, filled), says, modifier.size(size.dp), tint)

/** Something to touch: it answers with a ripple, and is a button for whoever listens to the screen. */
@Composable fun Modifier.tap(shape: Shape? = null, says: String? = null, role: Role = Role.Button, on: Boolean = true, act: () -> Unit) =
    remember { MutableInteractionSource() }.let { touch -> (if (shape != null) gives(touch).clip(shape) else this).clickable(touch, ripple(color = look.text), on, says, role, act) }

@Composable fun IconButton(icon: Icon, says: String, tint: Color = look.text, size: Float = 24f, modifier: Modifier = Modifier, on: Boolean = true, filled: Boolean = false, act: () -> Unit) =
    Box(modifier.size(48.dp).tap(CircleShape, on = on, act = act), Alignment.Center) { Sign(icon, size, if (on) tint else look.faint.copy(alpha = .5f), says, filled = filled) }

@Composable fun Btn(text: String, main: Boolean = false, modifier: Modifier = Modifier, tall: Dp = 42.dp, color: Color? = null, on: Boolean = true, icon: Icon? = null, busy: Boolean = false, act: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val ink = when { !on -> look.faint; color != null -> color; main -> look.onAccent; else -> look.text }
    val touch = remember { MutableInteractionSource() }
    // Touched a little outside of what is seen, when that is lower than a finger needs.
    Layout({
        Row(Modifier.heightIn(min = tall).gives(touch).clip(shape).fill(if (main && on) look.accent else look.card2).clickable(touch, ripple(color = ink), on, onClick = act).clearAndSetSemantics { }.padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.Center, Alignment.CenterVertically) {
            if (busy) { LiveDot(look.accentText); Spacer(Modifier.width(10.dp)) } else if (icon != null) { Sign(icon, 18f, if (on) look.accentText else ink); Spacer(Modifier.width(10.dp)) }
            Say(text, 15f, ink, Semi, 1, Modifier.changes(text))
        }
    }, modifier.clickable(touch, null, on, null, Role.Button, act).semantics { contentDescription = text }) { all, c ->
        val seen = all[0].measure(c.copy(minHeight = 0)); val high = maxOf(seen.height, 48.dp.roundToPx(), c.minHeight).coerceAtMost(maxOf(c.maxHeight, seen.height))
        layout(seen.width, high) { seen.place(0, (high - seen.height) / 2) }
    }
}

/** A coloured word: a status. */
@Composable fun Word(text: String, color: Color, modifier: Modifier = Modifier) =
    Box(modifier.heightIn(min = 24.dp).clip(CircleShape).fill(look.soft(color)).padding(horizontal = 9.dp, vertical = 3.dp), Alignment.Center) { Say(text, 12f, color, Semi, 1, Modifier.changes(text)) }

@Composable fun Chip(text: String, on: Boolean, mark: String? = null, icon: Icon? = null, act: () -> Unit) =
    remember { MutableInteractionSource() }.let { touch -> Box(Modifier.heightIn(min = 48.dp).clickable(touch, null, onClick = act, role = Role.Tab).semantics { selected = on }, Alignment.Center) {
        val fill = animateColorAsState(if (on) look.card2 else look.page, Motion.medium(), label = "chip"); val line = animateColorAsState(if (on) look.card2 else look.line, Motion.medium(), label = "chip")
        Row(Modifier.heightIn(min = 34.dp).gives(touch).clip(CircleShape).drawBehind { drawRect(fill.value); val w = 1.dp.toPx(); drawRoundRect(line.value, Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), androidx.compose.ui.geometry.CornerRadius(size.height / 2), androidx.compose.ui.graphics.drawscope.Stroke(w)) }.padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            if (mark != null) { Mark(mark, 9.dp, null); Spacer(Modifier.width(7.dp)) }
            if (icon != null) { Sign(icon, 15f, if (on) look.accentText else look.quiet); Spacer(Modifier.width(7.dp)) }
            Say(text, 13f, if (on) look.text else look.quiet, if (on) Semi else FontWeight.Medium, 1)
        }
    } }
@Composable fun Chips(of: List<Pair<String, String>>, now: String, marks: Map<String, String> = emptyMap(), icons: Map<String, Icon> = emptyMap(), pick: (String) -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { of.forEach { (id, name) -> key(id) { Chip(name, id == now, marks[id], icons[id]) { pick(id) } } } }

@Composable fun Panel(modifier: Modifier = Modifier, round: Dp = 16.dp, border: Boolean = false, act: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(round)
    Column(modifier.fillMaxWidth().clip(shape).background(look.card).then(if (border) Modifier.border(1.dp, look.line, shape) else Modifier).then(if (act != null) Modifier.tap(act = act) else Modifier), content = content)
}
@Composable fun Rule(start: Dp = 16.dp, end: Dp = 16.dp) = Box(Modifier.fillMaxWidth().padding(start = start, end = end).height(1.dp).background(look.line))
@Composable fun Section(text: String, modifier: Modifier = Modifier, end: String? = null) = Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp)) {
    Say(text, 14f, look.quiet, Semi, 1, Modifier.weight(1f).semantics { heading() }); if (end != null) Say(end, 14f, look.quiet)
}

// ---------------- people ----------------

@Composable fun faceColor(id: String) = look.faces[(id.hashCode() and 0x7fffffff) % look.faces.size]

@Composable fun Face(name: String, id: String, size: Dp = 30.dp, modifier: Modifier = Modifier) {
    val letter = with(LocalDensity.current) { (size * .49f).toSp() }
    Box(modifier.size(size).clip(CircleShape).background(faceColor(id)), Alignment.Center) {
        androidx.compose.foundation.text.BasicText(name.trim().take(1).uppercase().ifEmpty { "?" }, Modifier.clearAndSetSemantics { }, TextStyle(color = look.onFace, fontSize = letter, fontWeight = Semi, fontFamily = Inter))
    }
}
/** Online, on a break or offline: the clock of Teams, as on the PC. */
@Composable fun Mark(state: String, size: Dp = 10.dp, around: Color?, modifier: Modifier = Modifier) {
    val c = when (state) { "in" -> look.ok; "break" -> look.warn; else -> look.quiet }
    Box(modifier.then(if (around != null) Modifier.clip(CircleShape).background(around).padding(2.5.dp) else Modifier).size(size).then(animateColorAsState(c, Motion.medium(), label = "mark").let { now -> val full = animateFloatAsState(if (state == "in" || state == "break") 1f else 0f, Motion.medium(), label = "mark"); Modifier.drawBehind { val r = this.size.minDimension / 2; val w = 2.dp.toPx() + (r - 2.dp.toPx()) * full.value; drawCircle(now.value, r - w / 2, style = androidx.compose.ui.graphics.drawscope.Stroke(w)) } }))
}
/** A face with its mark; without one while the PC isn't there to say. */
@Composable fun Face(p: Person?, size: Dp, around: Color = look.page, marked: Boolean = true, name: String = p?.name ?: "?") = Box {
    Face(name, p?.id ?: name, size)
    if (marked && p != null && p.state.isNotEmpty()) Mark(p.state, (size.value * .3f).coerceIn(9f, 12f).dp, around, Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp))
}
fun stateName(state: String) = when (state) { "in" -> "Online"; "break" -> "On break"; "" -> ""; else -> "Offline" }

// ---------------- tops ----------------

@Composable private fun Top(line: Boolean = false, content: @Composable RowScope.() -> Unit) = Column(Modifier.fillMaxWidth().background(look.page).statusBarsPadding()) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    if (line) Box(Modifier.fillMaxWidth().height(1.dp).background(look.line))
}
/** The search of a screen: null when it is closed. */
@Composable fun rememberFind(): MutableState<String?> = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(null) }

@Composable private fun Finder(find: MutableState<String?>) = Top {
    val focus = remember { FocusRequester() }; LaunchedEffect(Unit) { focus.requestFocus() }
    androidx.activity.compose.BackHandler(find.value != null) { find.value = null }
    IconButton(Icon.Back, "Close search") { find.value = null }
    Field(find.value.orEmpty(), { find.value = it }, "Search", Modifier.weight(1f).focusRequester(focus), size = 17f, one = true, go = ImeAction.Search)
    if (!find.value.isNullOrEmpty()) IconButton(Icon.Close, "Clear", look.quiet, 20f) { find.value = "" }
    Spacer(Modifier.width(4.dp))
}
/** A top that gives way to the search field, and comes back. */
@Composable private fun Finding(find: MutableState<String?>?, top: @Composable () -> Unit) = if (find == null) top() else AnimatedContent(find.value != null, transitionSpec = { fadeIn(Motion.medium()) togetherWith fadeOut(Motion.leave()) }, label = "search") { if (it) Finder(find) else top() }
/** The top of a tab. */
@Composable fun Head(title: String, find: MutableState<String?>? = null, end: @Composable () -> Unit = {}) {
    Finding(find) { val s = shell; val w = s.world
    Top {
        Say(title, 26f, weight = Bold, lines = 1, modifier = Modifier.weight(1f).padding(start = 20.dp).semantics { heading() })
        end(); if (find != null) IconButton(Icon.Find, "Search", look.quiet, 23f) { find.value = "" }
        Box(Modifier.padding(end = 10.dp).size(56.dp, 48.dp).tap(CircleShape, "Account") { s.go(Route("account")) }, Alignment.Center) {
            Box { Face(w.me?.name ?: w.account, w.myId, 34.dp)
                Box(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).clip(CircleShape).background(look.page).padding(2.dp).size(10.dp).clip(CircleShape).fill(if (w.asOf == null && w.pc != null) look.ok else look.faint)) }
        }
    } }
}
/** The top of a page with a name of its own. */
@Composable fun SubHead(title: String, find: MutableState<String?>? = null, end: @Composable () -> Unit = {}) {
    Finding(find) { val s = shell
    Top { IconButton(Icon.Back, "Back", modifier = Modifier.padding(start = 4.dp)) { s.back() }; Say(title, 22f, weight = Bold, lines = 1, modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }); end()
        if (find != null) IconButton(Icon.Find, "Search", look.quiet, 23f, Modifier.padding(end = 10.dp)) { find.value = "" } } }
}
/** The top of one record. */
@Composable fun Bar(title: String, sub: String? = null, menu: List<Pair<String, () -> Unit>> = emptyList(), close: Boolean = false, end: @Composable RowScope.() -> Unit = {}) {
    val s = shell; var open by remember { mutableStateOf(false) }
    Top(!close) {
        IconButton(if (close) Icon.Close else Icon.Back, if (close) "Close" else "Back", modifier = Modifier.padding(start = 4.dp)) { s.back() }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Say(title, if (sub == null) 18f else 17f, weight = Semi, lines = 1, modifier = Modifier.semantics { heading() })
            if (!sub.isNullOrEmpty()) Say(sub, 13f, look.faint, lines = 1)
        }
        end()
        if (menu.isNotEmpty()) IconButton(Icon.More, "More", look.quiet, modifier = Modifier.padding(end = 4.dp)) { open = true }
    }
    if (open) Sheet(title, { open = false }) { menu.forEach { (name, act) -> Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).tap { open = false; act() }.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) { Say(name, 16f, weight = Semi) } } }
}

// ---------------- writing ----------------

@Composable fun Field(text: String, set: (String) -> Unit, hint: String, modifier: Modifier = Modifier, size: Float = 16f, one: Boolean = false, most: Int = 8, go: ImeAction = ImeAction.Default, weight: FontWeight = FontWeight.Normal, color: Color = look.text, height: Float = 22f, paint: ((String) -> AnnotatedString)? = null) =
    BasicTextField(text, { set(it.take(20_000)) }, modifier.heightIn(min = 24.dp), textStyle = style(size, color, weight, height), singleLine = one, maxLines = if (one) 1 else most, cursorBrush = SolidColor(look.accentText),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = go), keyboardActions = KeyboardActions.Default,
        visualTransformation = if (paint == null) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.VisualTransformation { androidx.compose.ui.text.input.TransformedText(paint(it.text), androidx.compose.ui.text.input.OffsetMapping.Identity) },
        decorationBox = { inner -> Box(contentAlignment = if (paint == null) Alignment.CenterStart else Alignment.TopStart) { if (text.isEmpty()) Say(hint, size, look.faint, lines = 1); inner() } })

/** The bar for writing at the bottom of an issue or a chat. */
@Composable fun WriteBar(text: String, set: (String) -> Unit, hint: String, ready: Boolean, before: (@Composable () -> Unit)? = null, inside: (@Composable () -> Unit)? = null, above: (@Composable ColumnScope.() -> Unit)? = null, send: () -> Unit) =
    Column(Modifier.fillMaxWidth().background(look.strip).drawBehind { }.navigationBarsPadding().imePadding()) {
        Rule(0.dp, 0.dp); above?.invoke(this)
        Row(Modifier.fillMaxWidth().padding(start = if (before != null) 8.dp else 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
            before?.invoke()
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(23.dp)).background(look.card2).padding(start = 20.dp, end = if (inside != null) 2.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(text, set, hint, Modifier.weight(1f).padding(vertical = 11.dp), most = 6); inside?.invoke()
            }
            SendButton(ready, send)
        }
    }
@Composable fun SendButton(ready: Boolean, send: () -> Unit) = Box(Modifier.size(48.dp).tap(CircleShape, on = ready, act = send).fill(if (ready) look.accent else look.card2), Alignment.Center) { Sign(Icon.Up, 20f, if (ready) look.onAccent else look.faint, "Send") }

// ---------------- sheets ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Sheet(title: String?, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), containerColor = look.card, contentColor = look.text, tonalElevation = 0.dp, scrimColor = look.scrim,
    dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 12.dp).size(36.dp, 4.dp).clip(CircleShape).background(look.faint)) }) {
    if (title != null) Say(title, 19f, weight = Bold, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 14.dp).semantics { heading() })
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), content = content)
}
/** One row of a sheet where one of several is chosen. */
@Composable fun PickRow(name: String, on: Boolean, dot: Color? = null, sub: String? = null, lead: (@Composable () -> Unit)? = null, act: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics { selected = on }.tap(role = Role.RadioButton, act = act).padding(horizontal = 24.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) { Box(Modifier.padding(horizontal = 4.dp).size(12.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(12.dp)) }
        if (lead != null) { lead(); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) { Say(name, 16f, weight = if (on) Semi else FontWeight.Medium, lines = 1); if (!sub.isNullOrEmpty()) Say(sub, 13f, look.quiet, lines = 2) }
        if (on) Sign(Icon.Check, 22f, look.accentText)
    }
/** One row of a sheet where several can be chosen. */
@Composable fun TickRow(name: String, on: Boolean, dot: Color? = null, sub: String? = null, lead: (@Composable () -> Unit)? = null, act: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).tap(role = Role.Checkbox, act = act).semantics { toggleableState = if (on) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off }.padding(horizontal = 24.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) { Box(Modifier.padding(horizontal = 4.dp).size(12.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(12.dp)) }
        if (lead != null) { lead(); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f).padding(end = 12.dp)) { Say(name, 16f, weight = if (on) Semi else FontWeight.Medium, lines = 2); if (!sub.isNullOrEmpty()) Say(sub, 13f, look.quiet, lines = 1) }
        Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).fill(if (on) look.accent else look.accent.copy(alpha = 0f)).then(if (on) Modifier else Modifier.border(1.5.dp, look.faint, RoundedCornerShape(7.dp))), Alignment.Center) { androidx.compose.animation.AnimatedVisibility(on, enter = fadeIn(Motion.small()) + scaleIn(Motion.small(), .6f), exit = fadeOut(Motion.leave())) { Sign(Icon.Check, 16f, look.onAccent) } }
    }
/** Before a step that can't be taken back: asked once. */
@Composable fun Sure(title: String, text: String?, yes: String, close: () -> Unit, act: () -> Unit) = Sheet(title, close) {
    if (text != null) Say(text, 15f, look.quiet, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp), height = 22f)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { Btn("Cancel", modifier = Modifier.weight(1f), tall = 52.dp, act = close); Btn(yes, true, Modifier.weight(1f), 52.dp) { close(); act() } }
}

// ---------------- empty, loading, failed ----------------

@Composable fun Modifier.shimmer(shape: Shape = RoundedCornerShape(6.dp)): Modifier {
    // Clearly lighter in the dark and darker in the light, not only a shade of grey next to it.
    return clip(shape).sweep(lerp(look.card2, look.text, if (look.dark) .02f else .06f), lerp(look.card2, look.text, if (look.dark) .18f else .2f), rememberStill())
}
@Composable fun Bone(width: Float, tall: Dp = 12.dp, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth(width).height(tall).shimmer())
/** Where text will be. */
@Composable fun Bones(modifier: Modifier = Modifier, lines: List<Float> = listOf(1f, .92f, .6f)) = Column(modifier.fillMaxWidth().late().semantics { contentDescription = "Loading" }, Arrangement.spacedBy(10.dp)) { lines.forEach { Bone(it) } }
/** Where a list will be. */
@Composable fun BoneList(rows: Int = 5, face: Boolean = false, tall: Dp = 76.dp) = Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).late().semantics { contentDescription = "Loading" }, Arrangement.spacedBy(10.dp)) {
    repeat(rows) { Panel(Modifier.height(tall)) { Row(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (face) Box(Modifier.size(36.dp).shimmer(CircleShape)); Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Bone(.4f, 10.dp); Bone(.8f) } } } }
}
/** Nothing here, or it didn't come: one line, and what can be done about it. */
@Composable fun Nothing(text: String, modifier: Modifier = Modifier, icon: Icon? = null, sub: String? = null, button: String? = null, act: () -> Unit = {}) =
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        if (icon != null) Box(Modifier.padding(bottom = 6.dp).size(52.dp).clip(RoundedCornerShape(14.dp)).background(look.card2), Alignment.Center) { Sign(icon, 24f, look.quiet) }
        Say(text, 16f, weight = Semi, align = TextAlign.Center); if (sub != null) Say(sub, 14f, look.quiet, align = TextAlign.Center, height = 20f)
        if (button != null) Btn(button, modifier = Modifier.padding(top = 8.dp).widthIn(min = 112.dp), act = act)
    }

/** A dot that breathes while something is going on. */
@Composable fun LiveDot(color: Color, size: Dp = 8.dp) {
    if (rememberStill()) return Box(Modifier.size(size).clip(CircleShape).background(color))
    val turn = rememberInfiniteTransition(label = "live"); val a = turn.animateFloat(1f, .35f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(size).graphicsLayer { alpha = a.value }.clip(CircleShape).background(color))
}
@Composable fun Modifier.finger() = minimumInteractiveComponentSize()
fun Modifier.onFocus(say: (Boolean) -> Unit) = onFocusChanged { say(it.isFocused) }
