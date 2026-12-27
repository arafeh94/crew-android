package com.arafeh.crew.ui

import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext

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
