package com.arafeh.crew.ui

import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** How long things take and how they move, in one place. What leaves is quicker than what comes. */
object Motion {
    /** A press, a colour, one icon for another. */
    const val SMALL = 120
    /** Something that comes into a page or changes its size there. */
    const val MEDIUM = 180
    /** What leaves a page. */
    const val LEAVE = 120
    const val PAGE = 280
    const val PAGE_BACK = 230
    private val soft = CubicBezierEasing(.2f, 0f, 0f, 1f)
    fun <T> small() = tween<T>(SMALL, easing = LinearOutSlowInEasing)
    fun <T> medium() = tween<T>(MEDIUM, easing = soft)
    fun <T> leave() = tween<T>(LEAVE, easing = FastOutLinearInEasing)
    fun <T> page(back: Boolean = false) = tween<T>(if (back) PAGE_BACK else PAGE, easing = soft)
    /** Nothing moves by itself while the person wants it so: Android's "Remove animations". */
    fun off(context: android.content.Context) = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}
/** Looked at when the page opens and when the person comes back to it. */
@Composable fun rememberStill(): Boolean { val c = LocalContext.current; return remember(androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused) { Motion.off(c) } }

/** Comes and goes softly, with its room. While it goes it still shows what it was. */
@Composable fun <T : Any> Soft(value: T?, modifier: Modifier = Modifier, from: Alignment.Vertical = Alignment.Top, content: @Composable (T) -> Unit) { val last = remember { arrayOfNulls<Any>(1) }; if (value != null) last[0] = value
    AnimatedVisibility(value != null, modifier, fadeIn(Motion.medium()) + expandVertically(Motion.medium(), from), fadeOut(Motion.leave()) + shrinkVertically(Motion.medium(), from)) { @Suppress("UNCHECKED_CAST") (last[0] as T?)?.let { content(it) } } }

/** A new row makes its room and fades in, once. It is laid out at its full size from the start, so nothing in it moves. */
@Composable fun Modifier.arrives(new: Boolean): Modifier { val far = remember { Animatable(if (new) 0f else 1f) }; if (new) LaunchedEffect(Unit) { far.animateTo(1f, Motion.medium()) }
    return if (!new) this else clipToBounds().layout { m, c -> val p = m.measure(c); val f = far.value; layout(p.width, (p.height * f).toInt()) { p.placeWithLayer(0, 0) { alpha = f } } } }
/** A text that gets another line makes room for it smoothly. */
fun Modifier.grows(on: Boolean) = if (on) animateContentSize(Motion.small(), Alignment.TopStart) else this

/** What is on the screen changes: it fades to the new, once for each change. */
fun Modifier.changes(to: Any?) = this then ChangeElement(to)
private data class ChangeElement(val to: Any?) : ModifierNodeElement<ChangeNode>() { override fun create() = ChangeNode(to); override fun update(node: ChangeNode) = node.now(to); override fun InspectorInfo.inspectableProperties() {} }
private class ChangeNode(private var was: Any?) : Modifier.Node(), LayoutModifierNode { private val far = Animatable(1f)
    fun now(to: Any?) { if (to != was) { was = to; coroutineScope.launch { far.snapTo(.15f); far.animateTo(1f, Motion.medium()) } } }
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult { val p = measurable.measure(constraints); return layout(p.width, p.height) { if (far.value == 1f) p.place(0, 0) else p.placeWithLayer(0, 0) { alpha = far.value } } } }

/** Gives a little under the finger. */
fun Modifier.gives(touch: InteractionSource) = this then GiveElement(touch)
private data class GiveElement(val touch: InteractionSource) : ModifierNodeElement<GiveNode>() { override fun create() = GiveNode(touch); override fun update(node: GiveNode) = node.on(touch); override fun InspectorInfo.inspectableProperties() {} }
private class GiveNode(private var touch: InteractionSource) : Modifier.Node(), LayoutModifierNode { private val far = Animatable(1f); private var job: Job? = null
    override fun onAttach() = follow()
    fun on(t: InteractionSource) { if (t !== touch) { touch = t; follow() } }
    private fun follow() { job?.cancel(); job = coroutineScope.launch { touch.interactions.collectLatest { when (it) { is PressInteraction.Press -> far.animateTo(.97f, Motion.small()); is PressInteraction.Release, is PressInteraction.Cancel -> { if (far.value > .985f) far.animateTo(.98f, tween(50)); far.animateTo(1f, Motion.medium()) } } } } }
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult { val p = measurable.measure(constraints); return layout(p.width, p.height) { val f = far.value; if (f == 1f) p.place(0, 0) else p.placeWithLayer(0, 0) { scaleX = f; scaleY = f } } } }

/** A fill that goes from one colour to the next. */
@Composable fun Modifier.fill(color: Color): Modifier { val c = animateColorAsState(color, Motion.medium(), label = "fill"); return drawBehind { drawRect(c.value) } }
/** What was waited for fades in where the skeleton was; what is there from the start is simply there. */
@Composable fun Modifier.appears(ready: Boolean): Modifier { val far = remember { Animatable(1f) }; val waited = remember { booleanArrayOf(false) }; if (!ready) waited[0] = true
    LaunchedEffect(ready) { if (ready && waited[0]) { waited[0] = false; far.snapTo(.2f); far.animateTo(1f, Motion.medium()) } }
    return graphicsLayer { alpha = far.value } }

// ---------------- waiting ----------------

/** How long a wait may be before it is worth showing, and before it is worth a word. */
private const val NOTICED = 200L
private const val LONG = 4000L

/** The light that goes over what isn't here yet. One light for the whole page: it is at the same place everywhere at the same time. */
fun Modifier.sweep(base: Color, light: Color, still: Boolean) = this then SweepElement(base, light, still)
private data class SweepElement(val base: Color, val light: Color, val still: Boolean) : ModifierNodeElement<SweepNode>() { override fun create() = SweepNode(base, light, still); override fun update(node: SweepNode) = node.now(base, light, still); override fun InspectorInfo.inspectableProperties() {} }
private class SweepNode(var base: Color, var light: Color, var still: Boolean) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    private var at = 0L; private var x = 0f; private var wide = 1f; private var seen = false; private var job: Job? = null; private var here: LayoutCoordinates? = null
    override fun onAttach() = run()
    fun now(b: Color, l: Color, s: Boolean) { base = b; light = l; if (s != still) { still = s; run() }; invalidateDraw() }
    private fun run() { job?.cancel(); if (!still) job = coroutineScope.launch { while (true) { look(); if (seen) { withFrameMillis { at = it }; invalidateDraw() } else delay(250) } } }
    private fun look() { val c = here?.takeIf { it.isAttached } ?: return; val root = c.findRootCoordinates(); x = root.localPositionOf(c, Offset.Zero).x; wide = root.size.width.toFloat().coerceAtLeast(1f); seen = !c.boundsInRoot().isEmpty }
    override fun onPlaced(coordinates: LayoutCoordinates) { here = coordinates }
    override fun ContentDrawScope.draw() { if (still) drawRect(base) else { val band = wide * .6f; val m = (at % 1400L) / 1400f * (wide + 2 * band) - band - x; drawRect(Brush.linearGradient(listOf(base, light, base), Offset(m - band / 2, 0f), Offset(m + band / 2, 0f))) }; drawContent() }
}
/** A wait that is over in a moment shows nothing at all. */
@Composable fun Modifier.late(): Modifier { val far = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(NOTICED); far.animateTo(1f, Motion.medium()) }; return graphicsLayer { alpha = far.value } }

/** What stands in for something, and after a while a word about it. */
@Composable fun Waiting(says: String, modifier: Modifier = Modifier, bones: @Composable () -> Unit) { var long by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { delay(LONG); long = true }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { bones(); Soft(says.takeIf { long }) { Say(it, 14f, look.quiet, modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }) } } }
/** The first time everything comes, a list at a time. */
@Composable fun Arriving(bones: @Composable () -> Unit) = Waiting(if (shell.world.on) "Your PC is still sending it" else "Still waiting for your PC", bones = bones)
