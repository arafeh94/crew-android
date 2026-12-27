package com.arafeh.crew.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*
import kotlinx.coroutines.delay

/** One place in the app. [id] is the record it shows; [more] is what it starts with. */
data class Route(val name: String, val id: String = "", val more: String = "") {
    fun save() = listOf(name, id, more).joinToString("\u001f")
    companion object { fun load(s: String) = s.split('\u001f').let { Route(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) } }
}

/** What every screen has at hand. */
class Shell(val crew: Crew, private val state: State<World>, val times: Times, private val context: Context, val go: (Route) -> Unit, val back: () -> Unit, val replace: (Route) -> Unit) {
    val world get() = state.value

    fun link(url: String?) { val safe = Markdown.safe(url.orEmpty()) ?: return; start(Intent(Intent.ACTION_VIEW, Uri.parse(safe))) }
    fun teams() { start(context.packageManager.getLaunchIntentForPackage("com.microsoft.teams") ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://teams.microsoft.com"))) }
    fun start(i: Intent) = try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { }
    fun copy(text: String) { (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Crew", text.take(100_000))) }
    /** Somebody as a record names them: an id, a person's name, of which the first is enough, or something else such as a team. */
    fun short(who: String) = (world.people[who] ?: world.people.values.find { it.name == who })?.short ?: who
    fun person(id: String) = world.people[id]
    fun send(w: Wish) = crew.send(w)
}
val LocalShell = staticCompositionLocalOf<Shell> { error("No shell") }
val shell: Shell @Composable @ReadOnlyComposable get() = LocalShell.current

@Composable fun rememberTimes(context: Context): Times { val h24 = DateFormat.is24HourFormat(context); return remember(h24, java.util.TimeZone.getDefault().id) { Times(h24 = h24) } }

/** The time, looked at again every [every] milliseconds. */
@Composable fun rememberNow(every: Long = 15_000): Long { val now by produceState(System.currentTimeMillis(), every) { while (true) { value = System.currentTimeMillis(); delay(every) } }; return now }

// ---------------- records that come when they are asked for ----------------

sealed interface Fetch { data object Loading : Fetch; data object Away : Fetch; data class Failed(val text: String) : Fetch }

/**
 * Asks the PC for a record when its screen opens, and again when the PC comes back. [fresh] is true when the one here is kept up to date anyway.
 * What comes back says what to show in its place while it isn't here.
 */
@Composable fun rememberFetch(t: String, k: String, here: Boolean, fresh: Boolean = false): Fetch {
    val s = shell; val w = s.world
    LaunchedEffect(t, k, w.on) { if (w.on && !(here && fresh)) s.crew.open(t, k) }
    // What was asked for leaves the phone after a week, maybe while it is looked at.
    var had by remember(t, k) { mutableStateOf(false) }; LaunchedEffect(here) { if (here) had = true else if (had) { had = false; s.crew.open(t, k) } }
    val last = w.opened(t, k)
    var waited by remember(last?.id) { mutableStateOf(false) }
    LaunchedEffect(last?.id, last?.step) { if (last?.step == Step.Done) { delay(20_000); waited = true } }
    return when {
        last != null && last.step.bad -> Fetch.Failed(last.text)
        waited -> Fetch.Failed("Your PC has nothing for it.")
        w.reach == Reach.On || w.reach == Reach.Checking || last?.step?.open == true -> Fetch.Loading
        else -> Fetch.Away
    }
}
/** In place of a record that isn't here. */
@Composable fun Missing(f: Fetch, t: String, k: String, bones: @Composable () -> Unit) { val s = shell; when (f) {
    Fetch.Loading -> bones()
    Fetch.Away -> Nothing(if (s.world.reach == Reach.NoInternet) "No internet" else "Your PC is off", icon = Icon.Pc, sub = "This isn't on your phone yet.")
    is Fetch.Failed -> Nothing("It didn't come", sub = f.text.ifEmpty { null }, button = "Try again") { s.crew.open(t, k, force = true) }
} }

// ---------------- requests on the screen ----------------

@Composable fun waits(r: Request): String { val s = shell; return when (r.step) {
    Step.Waiting -> if (s.world.on) "Sending" else "Waits for your PC, until ${s.times.clock(r.until)}"
    Step.Working -> r.text.ifEmpty { "Your PC is on it" }
    Step.Done -> "Done, ${s.times.since(r.endedAt, System.currentTimeMillis())}"
    else -> r.text.ifEmpty { "It didn't work" }
} }

/** A request that is on its way, as its own card. */
@Composable fun WaitCard(r: Request, modifier: Modifier = Modifier) { val s = shell
    Panel(modifier, 14.dp) { Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(start = 15.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Sign(if (r.step.bad) Icon.Close else Icon.Clock, 22f, if (r.step.bad) look.bad else look.quiet)
        Column(Modifier.weight(1f).padding(start = 13.dp, end = 8.dp)) { Say(r.label, 15f, weight = Semi, lines = 1); Say(waits(r), 13f, if (r.step.bad) look.bad else look.quiet, lines = 3) }
        if (r.step == Step.Waiting) TextBtn("Cancel") { s.crew.cancel(r.id) } else if (r.step.bad) { TextBtn("Try again") { s.crew.again(r) }; IconButton(Icon.Close, "Remove", look.quiet, 18f) { s.crew.remove(r.id) } }
    } }
}
/** The same in one line, under the thing it is about. */
@Composable fun WaitLine(r: Request, modifier: Modifier = Modifier, named: Boolean = false) { val s = shell
    Row(modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Say(if (!named) waits(r) else if (r.step.open) r.label + ": " + waits(r).replaceFirstChar(Char::lowercase) else r.label + "\n" + waits(r), 12.5f, if (r.step.bad) look.bad else look.faint, lines = 4, modifier = Modifier.weight(1f, false))
        if (r.step == Step.Waiting) TextBtn("Cancel") { s.crew.cancel(r.id) } else if (r.step.bad) { TextBtn("Try again") { s.crew.again(r) }; TextBtn("Remove") { s.crew.remove(r.id) } }
    }
}
@Composable fun TextBtn(text: String, color: Color = look.accentText, act: () -> Unit) = Box(Modifier.heightIn(min = 48.dp).tap(RoundedCornerShape(10.dp), act = act).padding(horizontal = 12.dp), Alignment.Center) { Say(text, 14f, color, Semi, 1) }

/** A request takes a moment even when all is well: only one that takes longer is worth a word. */
@Composable fun slow(r: Request): Boolean { if (r.step.bad) return true; if (!r.step.open) return false; if (!shell.world.on) return true
    val since = System.currentTimeMillis() - r.madeAt; var yes by remember(r.id) { mutableStateOf(since > 4000) }; LaunchedEffect(r.id) { if (!yes) { delay((4000 - since).coerceAtLeast(0)); yes = true } }; return yes }

/** The PC isn't there, on pages where that matters. */
@Composable fun OffLine() { val s = shell; val w = s.world; val at = w.asOf ?: return
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Sign(Icon.Pc, 16f, look.warn); Say(offTitle(w) + ", as of ${s.times.since(at, System.currentTimeMillis())}", 13f, look.quiet, lines = 1) }
}
fun offTitle(w: World) = when (w.reach) { Reach.NoInternet -> "No internet"; Reach.Checking -> "Looking for your PC"; Reach.NoPc -> "Waiting for your PC"; else -> "Your PC is off" }

// ---------------- text with Markdown ----------------

@Composable private fun painted(spans: List<Span>): AnnotatedString { val p = look; val s = shell; return remember(spans, p) { buildAnnotatedString { for (x in spans) {
    val st = SpanStyle(fontWeight = if (x.bold) Semi else null, fontStyle = if (x.italic) FontStyle.Italic else null, fontFamily = if (x.code) Mono else null, background = if (x.code) p.card2 else Color.Unspecified, textDecoration = if (x.struck) TextDecoration.LineThrough else null)
    if (x.link != null) withLink(LinkAnnotation.Clickable(x.link, TextLinkStyles(st.copy(color = p.info))) { s.link(x.link) }) { append(x.text) } else withStyle(st) { append(x.text) }
} } } }

@Composable fun Rich(text: String, modifier: Modifier = Modifier, size: Float = 15f, height: Float = 22f, color: Color = look.text, weight: FontWeight = FontWeight.Normal) {
    val blocks = remember(text) { Markdown.parse(text) }
    SelectionContainer { Column(modifier, Arrangement.spacedBy(8.dp)) { blocks.forEach { b -> when (b) {
        is Block.Text -> if (b.heading > 0) Say(painted(b.spans), size + (4 - b.heading).coerceAtLeast(0), color, Semi, height = height + (4 - b.heading).coerceAtLeast(0)) else Say(painted(b.spans), size, color, weight, height = height)
        is Block.Item -> Row(Modifier.padding(start = (b.level * 16).dp)) { Say(if (b.done == null) b.mark else if (b.done) "\u2611" else "\u2610", size, look.quiet, height = height); Say(painted(b.spans), size, color, height = height, modifier = Modifier.padding(start = 9.dp)) }
        is Block.Quote -> { val line = look.line; Say(painted(b.spans), size, look.quiet, height = height, modifier = Modifier.drawBehind { drawRect(line, size = Size(3.dp.toPx(), this.size.height)) }.padding(start = 13.dp)) }
        is Block.Code -> Code(b.text)
        Block.Line -> Rule(0.dp, 0.dp)
    } } } }
}
@Composable private fun Code(text: String) = Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(look.strip).border(1.dp, look.line, RoundedCornerShape(10.dp)).horizontalScroll(rememberScrollState()).padding(12.dp)) { Say(text, 12.5f, family = Mono, height = 18f) }
