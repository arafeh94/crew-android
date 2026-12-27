package com.arafeh.crew.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/** A list that is filled later: until then the place it was at waits, and isn't lost to a list that is still empty. */
@Composable fun keptList(ready: Boolean = true): LazyListState { val real = rememberLazyListState(); val empty = remember { LazyListState() }; return if (ready) real else empty }
@Composable fun keptScroll(ready: Boolean = true): ScrollState { val real = rememberScrollState(); val empty = remember { ScrollState(0) }; return if (ready) real else empty }

/**
 * Where somebody reads in a chat, which is a list that is upside down with [END] as its first row. At the end it follows what is new;
 * further up it stays with the row that is on the screen, also when the page was covered, the phone was turned or the app was gone meanwhile.
 */
class Reading(private var saved: List<String>?, private val high: Int, private val dp: Float) {
    var list by mutableStateOf<LazyListState?>(null); private set
    /** What is new is shown: the end was in sight, or the person asked for it. */
    var follow by mutableStateOf(saved?.get(0) != "0")
    /** The newest thing that was there, as its page writes it. */
    val seen: String? = saved?.get(1); var newest = seen.orEmpty()
    val back get() = saved != null
    internal var own = false
    private val known = HashSet<String>(); private val coming = HashMap<String, Long>()

    /** Really at the end, but for its empty edge. */
    val atEnd by derivedStateOf { list?.layoutInfo?.visibleItemsInfo?.firstOrNull()?.let { it.index == 0 && it.offset >= -24 * dp } ?: true }
    /** Far enough up that the way back is worth a button. Between the two nothing changes, so that it never flickers. */
    var far by mutableStateOf(false); internal set
    internal val away by derivedStateOf { list?.layoutInfo?.visibleItemsInfo?.firstOrNull()?.let { it.index > 1 || -it.offset > (if (it.index == 0) 96 else 72) * dp } ?: false }

    /** The rows are here. [stay]: too much is new to go to its end. */
    fun open(keys: List<String>, stay: Boolean): LazyListState { list?.let { return it }
        val at = if (follow && !stay) null else saved?.drop(3)?.chunked(2)?.firstNotNullOfOrNull { (k, o) -> val i = keys.indexOf(k); if (i > 0) i to o.toInt() else null }
        if (at != null) follow = false else follow = true
        val was = saved?.get(2)?.toIntOrNull() ?: high; known += keys
        return LazyListState().also { if (at != null) it.requestScrollToItem(at.first, -(at.second + if (was != high) high - was else 0)); list = it } }

    /** The rows changed. Those that came at the end while the page is there may move in. */
    fun now(keys: List<String>) { val l = list ?: return; if (known.isEmpty()) { known += keys; return }
        val t = System.currentTimeMillis(); val old = keys.indexOfLast { it in known }; keys.forEachIndexed { i, k -> if (known.add(k) && i < old) coming[k] = t }
        if (follow && !l.isScrollInProgress) l.requestScrollToItem(0) }
    fun new(key: String) = coming[key]?.let { System.currentTimeMillis() - it < 400 } == true

    suspend fun toEnd(still: Boolean) { val l = list ?: return; follow = true; own = true
        try { if (!still && l.firstVisibleItemIndex <= 8) l.animateScrollToItem(0); l.scrollToItem(0) } finally { own = false } }

    internal fun save(): List<String> { val i = list?.layoutInfo; val all = i?.visibleItemsInfo.orEmpty().filter { it.key != END }
        if (i == null || all.isEmpty()) return saved ?: listOf(if (follow) "1" else "0", newest, "$high")
        // From the top, those that aren't cut off below first: they stay as they are when more is written.
        val whole = all.filter { it.offset >= 0 }.asReversed(); val rest = all.filter { it.offset < 0 }
        return listOf(if (follow) "1" else "0", newest, "$high") + (whole + rest).flatMap { listOf(it.key.toString(), "${it.offset}") } }
    companion object { const val END = "end" }
}
@Composable fun rememberReading(): Reading { val high = LocalWindowInfo.current.containerSize.height; val dp = androidx.compose.ui.platform.LocalDensity.current.density
    val r = rememberSaveable(saver = listSaver<Reading, String>({ it.save() }, { Reading(it, high, dp) })) { Reading(null, high, dp) }
    LaunchedEffect(r.list) { val l = r.list ?: return@LaunchedEffect; snapshotFlow { l.isScrollInProgress to r.atEnd }.collect { (moves, end) -> if (moves && !r.own) r.follow = end } }
    LaunchedEffect(r) { snapshotFlow { if (r.atEnd) false else if (r.away) true else null }.collect { if (it != null) r.far = it } }
    return r }

/** Back to the newest message, over the list just above the message box. */
@Composable fun ToNewest(show: Boolean, works: Boolean, modifier: Modifier = Modifier, act: () -> Unit) =
    AnimatedVisibility(show, modifier, fadeIn(Motion.medium()), fadeOut(Motion.leave())) {
        Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).tap(CircleShape, act = act).semantics { contentDescription = "Go to the newest message"; if (works) stateDescription = "Claude is working" }, Alignment.Center) {
            if (works) Row(Modifier.widthIn(min = 132.dp).heightIn(min = 40.dp).clip(CircleShape).background(look.card2).border(1.dp, look.line, CircleShape).padding(start = 18.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                LiveDot(look.accentText); Say("Working", 14f, weight = Semi, lines = 1, modifier = Modifier.padding(start = 9.dp, end = 12.dp).clearAndSetSemantics { }); Sign(Icon.Down, 18f, look.quiet)
            } else Box(Modifier.size(40.dp).clip(CircleShape).background(look.card2).border(1.dp, look.line, CircleShape), Alignment.Center) { Sign(Icon.Down, 20f) }
        }
    }
