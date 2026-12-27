package com.arafeh.crew.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*
import com.arafeh.crew.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private class Tab(val id: String, val name: String, val icon: Icon)
private val tabs = listOf(Tab("inbox", "Inbox", Icon.Inbox), Tab("board", "Board", Icon.Board), Tab("claude", "Claude", Icon.Claude), Tab("chat", "Chat", Icon.Comment), Tab("more", "More", Icon.Dots))
/** The pages above the tabs, oldest first. */
private val pagesSaver = listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<Route>, String>({ all -> all.map(Route::save) }, { all -> mutableStateListOf<Route>().apply { addAll(all.map(Route::load)) } })

@Composable fun CrewScreens(crew: Crew, start: State<Route?>) {
    val state = crew.world.collectAsState(); val w = state.value; val context = LocalContext.current; val times = rememberTimes(context)
    var tab by rememberSaveable { mutableStateOf("inbox") }; val pages = rememberSaveable(saver = pagesSaver) { mutableStateListOf() }; val kept = rememberSaveableStateHolder(); var person by rememberSaveable { mutableStateOf(false) }
    val s = remember(crew, times) { Shell(crew, state, times, context, { r -> if (pages.lastOrNull() != r) pages.add(r) }, { if (pages.isNotEmpty()) { kept.removeState("${pages.size - 1} ${pages.last().save()}"); pages.removeAt(pages.lastIndex) } }, { r -> if (pages.isEmpty()) pages.add(r) else if (pages.last() != r) { kept.removeState("${pages.size - 1} ${pages.last().save()}"); pages[pages.lastIndex] = r } }) }
    LaunchedEffect(start.value) { start.value?.let { r -> pages.clear(); person = false; if (r.id.isEmpty() && r.more.isEmpty() && tabs.any { it.id == r.name }) tab = r.name else pages.add(r) } }
    CompositionLocalProvider(LocalShell provides s, LocalKnown provides rememberKnown(s)) { val scope = rememberCoroutineScope(); Box(Modifier.fillMaxSize().background(look.page)) {
        if (!w.signedIn) { LaunchedEffect(Unit) { pages.clear(); tab = "inbox" }; return@Box SignInScreen() }
        val top = pages.lastOrNull()
        LaunchedEffect(top, tab, s.talk) { val at = when (top?.name) { "issue" -> "issueText" to top.id; "talk" -> "thread" to s.talk.ifEmpty { top.id }; "chat" -> "chat" to top.id; "output" -> "output" to top.id; "pr" -> "prText" to top.id; else -> null }; if (at == null || at.second.isEmpty() || at.second.startsWith("+")) crew.look(null) else crew.look(at.first, at.second) }
        BackHandler(pages.isEmpty() && tab != "inbox") { tab = "inbox" }
        val here = pages.size to top; val move = remember { SeekableTransitionState(here) }; var pulled by remember { mutableStateOf(false) }
        LaunchedEffect(here) { if (move.currentState != here || move.targetState != here) move.animateTo(here) }
        // The page follows the finger at the edge of the screen, and goes or stays when it lets go.
        PredictiveBackHandler(pages.isNotEmpty()) { finger -> val under = pages.size - 1 to pages.getOrNull(pages.size - 2)
            try { finger.collect { if (move.currentState == here) { pulled = true; move.seekTo(it.progress * .45f, under) } }; s.back() } catch (e: CancellationException) { if (pulled) scope.launch { move.animateTo(here) }; throw e } finally { pulled = false } }
        val bad = w.requests.filter { it.step.bad && !it.seen && !it.act.quiet && !told(it, top) }
        // Above the page and not over it, so that it never covers what is being written.
        val trouble = remember { MutableTransitionState(false) }.apply { targetState = bad.isNotEmpty() }; val told = remember { arrayOf(bad) }; if (bad.isNotEmpty()) told[0] = bad; val over = trouble.currentState || trouble.targetState
        Column(Modifier.fillMaxSize()) { if (over) Box(Modifier.defaultMinSize(minHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())) { androidx.compose.animation.AnimatedVisibility(trouble, enter = fadeIn(Motion.medium()) + expandVertically(Motion.medium()), exit = fadeOut(Motion.leave()) + shrinkVertically(Motion.medium())) { Trouble(told[0]) } }
        rememberTransition(move, "page").AnimatedContent(Modifier.weight(1f).then(if (over) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier), {
            // A page comes over the one before it from the side, and goes back there. The one under it moves a little, so both belong together.
            val deeper = targetState.first > initialState.first; val same = targetState.first == initialState.first
            (if (same) fadeIn(Motion.small()) togetherWith fadeOut(Motion.small()) else slideInHorizontally(Motion.page(!deeper)) { if (deeper) it else -it / 4 } togetherWith slideOutHorizontally(Motion.page(!deeper)) { if (deeper) -it / 4 else it })
                .apply { targetContentZIndex = targetState.first.toFloat() } using null
        }) { (depth, page) ->
            if (page == null) Home(tab, { tab = it }, kept, person, { person = it })
            else kept.SaveableStateProvider("${depth - 1} ${page.save()}") { Column(Modifier.fillMaxSize().background(look.page)) { Page(page) } }
        }
        }
    } }
}
@Composable private fun Page(r: Route) { when (r.name) {
    "issue" -> IssueScreen(r.id, r.more); "new" -> NewIssueScreen(r.more); "talk" -> TalkScreen(r.id, r.more); "chat" -> ChatScreen(r.id, r.more); "team" -> TeamScreen(); "calendar" -> CalendarScreen(r.id)
    "prs" -> PullsScreen(); "pr" -> PullScreen(r.id); "diffs" -> DiffsScreen(r.id, r.more); "projects" -> ProjectsScreen(); "output" -> OutputScreen(r.id); "account" -> AccountScreen(); "picture" -> PictureScreen(r.id, r.more); "file" -> FileScreen(r.id, r.more); "files" -> FilesScreen(r.id); else -> {}
} }

@Composable private fun Home(tab: String, set: (String) -> Unit, kept: androidx.compose.runtime.saveable.SaveableStateHolder, person: Boolean, setPerson: (Boolean) -> Unit) { val s = shell; val w = s.world
    Column(Modifier.fillMaxSize().background(look.page)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(tab, transitionSpec = { fadeIn(Motion.medium()) togetherWith fadeOut(Motion.leave()) using null }, label = "tab") { tab -> kept.SaveableStateProvider("tab $tab") { when (tab) { "board" -> BoardScreen(); "claude" -> TalksScreen(); "chat" -> ChatsScreen(person) { setPerson(false) }; "more" -> MoreScreen(); else -> InboxScreen() } } }
            if (tab != "more") Fab(when (tab) { "claude" -> "New chat with Claude"; "chat" -> "New chat"; else -> "New issue" }, Modifier.align(Alignment.BottomEnd)) { when (tab) { "claude" -> s.go(Route("talk")); "chat" -> setPerson(true); else -> s.go(Route("new")) } }
        }
        Column(Modifier.fillMaxWidth().background(look.strip).navigationBarsPadding()) { Rule(0.dp, 0.dp); Row(Modifier.fillMaxWidth()) { tabs.forEach { t -> val on = t.id == tab; val n = when (t.id) { "inbox" -> w.cards.size; "chat" -> w.chats.values.count { it.unread }; else -> 0 }
            Column(Modifier.weight(1f).heightIn(min = 65.dp).clickable(remember { MutableInteractionSource() }, null) { set(t.id) }.clearAndSetSemantics { role = Role.Tab; selected = on; contentDescription = t.name + if (n > 0) ", $n new" else "" }.padding(top = 8.dp, bottom = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box { Box(Modifier.size(56.dp, 30.dp).clip(RoundedCornerShape(15.dp)).pill(on), Alignment.Center) { Sign(t.icon, 22f, if (on) look.accentText else look.quiet) }
                    Badge(n, Modifier.align(Alignment.TopCenter).offset(13.dp, (-2).dp)) }
                Say(t.name, 11.5f, if (on) look.text else look.quiet, if (on) Semi else FontWeight.Medium, 1, Modifier.padding(top = 4.dp))
            } } } }
    }
}
/** The fill behind the chosen tab grows from its middle. */
@Composable private fun Modifier.pill(on: Boolean): Modifier { val far = animateFloatAsState(if (on) 1f else 0f, Motion.medium(), label = "tab"); val c = look.soft(look.accentText); return drawBehind { val f = far.value; if (f > 0f) { val w = size.width * (.4f + .6f * f); drawRect(c.copy(alpha = c.alpha * f), androidx.compose.ui.geometry.Offset((size.width - w) / 2, 0f), androidx.compose.ui.geometry.Size(w, size.height)) } } }
@Composable private fun Badge(n: Int, modifier: Modifier) { val last = remember { intArrayOf(n) }; if (n > 0) last[0] = n
    AnimatedVisibility(n > 0, modifier, fadeIn(Motion.small()) + scaleIn(Motion.medium(), .5f), fadeOut(Motion.leave()) + scaleOut(Motion.small(), .5f)) { Box(Modifier.defaultMinSize(16.dp, 16.dp).clip(CircleShape).background(look.accent).padding(horizontal = 4.dp), Alignment.Center) { val m = last[0]; Say(if (m > 99) "99+" else "$m", 10.5f, look.onAccent, Semi, 1, Modifier.changes(m)) } } }
@Composable private fun Fab(says: String, modifier: Modifier, act: () -> Unit) = Box(modifier.padding(end = 20.dp, bottom = 16.dp).size(56.dp).tap(RoundedCornerShape(18.dp), act = act).background(look.accent), Alignment.Center) { Sign(Icon.Plus, 26f, look.onAccent, says) }

/** A request that didn't work, when the page on screen doesn't say so itself. */
@Composable private fun Trouble(bad: List<Request>) { val s = shell; val x = bad.last()
    Row(Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(look.card2).border(1.dp, look.line, RoundedCornerShape(14.dp)).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Say(x.label, 14.5f, weight = Semi, lines = 1); Say(x.text.ifEmpty { "It didn't work" }, 13f, look.bad, lines = 3) }; TextBtn("OK") { bad.forEach { s.crew.seen(it.id) } }
    }
}
private fun told(r: Request, top: Route?): Boolean { val (t, k) = r.about.split('|', limit = 2).let { it[0] to it.getOrElse(1) { "" } }; return when (top?.name) { "issue" -> t == "issue" && k == top.id; "talk" -> t == "thread" && k == top.id || r.act == Act.AskSend && t.isEmpty(); "chat" -> r.act == Act.ChatSend; "pr" -> t == "pr" && k == top.id
    "projects" -> t == "project"; "output" -> t == "project" && k == top.id; "new" -> r.act == Act.IssueDraft || r.act == Act.IssueCreate; "calendar" -> t == "meeting"; "account" -> true; else -> false } }

// ---------------- signing in ----------------

@Composable private fun SignInScreen() { val s = shell; val w = s.world; val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == Activity.RESULT_OK) s.crew.signedIn(it.data) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Image(painterResource(R.drawable.crew), null, Modifier.padding(top = 102.dp).size(76.dp)); Say("Crew", 34f, weight = Bold, modifier = Modifier.padding(top = 21.dp)); Say("Your team and Claude, from your PC. Sign in on both and they find each other.", 16f, look.quiet, height = 24f, modifier = Modifier.padding(top = 9.dp, end = 14.dp, bottom = 52.dp))
            Good(Icon.Pc, "Your PC does the work", "Jira, GitHub and Claude stay signed in there"); Spacer(Modifier.height(32.dp)); Good(Icon.Comment, "Read it anywhere", "Also when the PC is off")
        }
        Btn(if (!w.hasStore) "Get My Apps" else if (w.oldStore) "Update My Apps" else "Sign in with My Apps", true, Modifier.fillMaxWidth().padding(bottom = 32.dp, top = 12.dp), 54.dp) { if (!w.hasStore || w.oldStore) s.crew.link.openStore()?.let(s::start) else s.crew.signIn { try { ask.launch(it) } catch (_: android.content.ActivityNotFoundException) { } } }
    }
}
@Composable private fun Good(icon: Icon, a: String, b: String) = Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(look.card2), Alignment.Center) { Sign(icon, 22f, look.accentText) }; Column(Modifier.padding(start = 16.dp)) { Say(a, 16f, weight = Semi); Say(b, 13.5f, look.quiet) } }
