package com.arafeh.crew

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import com.arafeh.myapps.sdk.CloudChange
import com.arafeh.myapps.sdk.CloudListener
import com.arafeh.myapps.sdk.CloudStatus
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Everything the screens show, with this phone's own changes already over the PC's records. A map that didn't change is the same object. */
data class World(
    val loaded: Boolean = false, val signedIn: Boolean = false, val account: String = "", val email: String = "", val hasStore: Boolean = true, val oldStore: Boolean = false,
    val cloud: CloudStatus = CloudStatus.Connecting, val arriving: Boolean = false, val reach: Reach = Reach.NoPc, val pc: Pc? = null, val me: Me? = null,
    val people: Map<String, Person> = emptyMap(), val jira: Map<String, Jira> = emptyMap(), val cards: Map<String, Card> = emptyMap(), val activity: Map<String, Activity> = emptyMap(),
    val issues: Map<String, Issue> = emptyMap(), val texts: Map<String, IssueText> = emptyMap(), val comments: Map<String, Comment> = emptyMap(), val drafts: Map<String, Draft> = emptyMap(),
    val projects: Map<String, Project> = emptyMap(), val talks: Map<String, Talk> = emptyMap(), val turns: Map<String, Turn> = emptyMap(), val pulls: Map<String, Pull> = emptyMap(),
    val pullTexts: Map<String, PullText> = emptyMap(), val chats: Map<String, Chat> = emptyMap(), val messages: Map<String, Message> = emptyMap(), val meetings: Map<String, Meeting> = emptyMap(),
    val board: Board? = null, val found: Map<String, Found> = emptyMap(), val links: Map<String, Linked> = emptyMap(), val pullBoard: PullBoard? = null,
    val requests: List<Request> = emptyList(), val going: Map<String, Request> = emptyMap(),
) {
    val on get() = reach == Reach.On
    /** People's marks count only while the PC is there; otherwise they are shown "as of" this time, which is null while they count. */
    val asOf: Long? get() = pc?.seenAt?.takeIf { reach == Reach.Off || reach == Reach.NoInternet || reach == Reach.Checking && System.currentTimeMillis() - it > 5 * 60_000 }
    val myId get() = me?.personId.orEmpty()
    /** Everybody but those who are only somebody's name in a Teams chat. */
    val team by lazy(LazyThreadSafetyMode.PUBLICATION) { people.values.filter { it.state.isNotEmpty() || !it.outside } }
    /** Who can have an issue, or be named in one. */
    val workers by lazy(LazyThreadSafetyMode.PUBLICATION) { people.values.filter { !it.outside } }
    fun of(about: String, vararg acts: Act) = requests.filter { it.about == about && it.act in acts }
    /** The last time this phone asked for a record that isn't always there. */
    fun opened(t: String, k: String) = requests.lastOrNull { it.act == Act.Open && it.about == "$t|$k" }
}

/** The one place that knows the records, the requests and the PC. Work runs on one background thread; [world] is what came out. */
class Crew(internal val app: Context, makeLink: (Context, CloudListener) -> Link) : CloudListener {
    private val book = Book(app)
    private val prefs = app.getSharedPreferences("crew", Context.MODE_PRIVATE)
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "Crew records") }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + worker + CoroutineExceptionHandler { _, e -> Log.e("Crew", "Records", e) })
    private val main = Handler(Looper.getMainLooper())
    val link = makeLink(app, this)

    private val out = MutableStateFlow(World(signedIn = link.signedIn, account = link.name.orEmpty(), email = link.email.orEmpty()))
    val world: StateFlow<World> = out
    private val touched = MutableSharedFlow<String>(extraBufferCapacity = 256)

    // Only the worker uses these.
    private val base = HashMap<String, LinkedHashMap<String, Any>>()
    private val received = ConcurrentHashMap<String, Long>()
    private var requests = LinkedHashMap<String, Request>()
    private val watch = PcWatch()
    private var loaded = false

    private val phoneId = prefs.getString("phone", null) ?: newId().also { prefs.edit().putString("phone", it).apply() }
    private var looking: Pair<String, String>? = null
    private var visit: Job? = null

    init {
        scope.launch {
            for (t in ALWAYS) { base[t] = LinkedHashMap(); book.each(t) { e, at -> e.record()?.let { base[t]!![e.k] = it; received["$t|${e.k}"] = at } } }
            book.requests().forEach { requests[it.id] = it }
            loaded = true; publish(); read()
        }
        link.start()
    }

    // ---------------- from My Apps, on the main thread ----------------

    override fun changed(changes: List<CloudChange>) { book.arrive(changes.map { it.id to it.text }); scope.launch { read() } }
    override fun sendEverything() {
        scope.launch { book.startRound(); requests.values.filter { it.step == Step.Waiting }.forEach(::put) }
        ping()
    }
    override fun signedOut() { scope.launch { book.wipe(); base.values.forEach { it.clear() }; received.clear(); requests.clear(); publish(); touched.tryEmit("") }; main.post { Pictures.forget(); Texts.forget(); Answers.forget() } }
    override fun status(status: CloudStatus) { scope.launch {
        if (status == CloudStatus.UpToDate && !link.firstTime) { val old = book.endRound(); old.forEach { (t, k) -> gone(t, k) } }
        publish()
    } }

    private suspend fun read() {
        if (!loaded) return
        do {
            val now = System.currentTimeMillis(); val taken = book.take(now); val before = pc()
            for (e in taken.changed) {
                if (e.t == "result") { (e.record() as? Result)?.let { r -> requests[r.id]?.let { keep(it.answered(r, now)) } }; continue }
                val r = e.record()
                if (r is Pc && (before == null || r.since >= before.since)) watch.heard(r, before, now)
                received["${e.t}|${e.k}"] = now
                if (e.t in ALWAYS) { val all = base[e.t]!!; if (r == null) all.remove(e.k) else all[e.k] = r } else touched.emit("${e.t}|${e.k}")
            }
            taken.gone.forEach { (t, k) -> gone(t, k) }
            if (taken.changed.isNotEmpty() || taken.gone.isNotEmpty()) publish()
        } while (taken.more)
    }
    private fun gone(t: String, k: String) { base[t]?.remove(k); received.remove("$t|$k"); if (t !in ALWAYS) touched.tryEmit("$t|$k") }
    private fun pc() = base["pc"]?.values?.maxByOrNull { (it as Pc).since } as Pc?

    // ---------------- the visit of a person ----------------

    /** The person sees the app, or not any more. */
    fun visible(on: Boolean) {
        link.live = on
        visit?.cancel()
        if (!on) { if (looking != null) { looking = null; ping() }; return }
        visit = scope.launch {
            watch.again(); var next = 0L
            while (isActive) {
                val now = System.currentTimeMillis()
                if (link.signedIn && now >= next) { sendPhone(); watch.ping(now); next = now + 60_000 }
                requests.values.toList().forEach { r -> r.expired(now)?.let { keep(it); link.delete(item(r.id)) } }
                publish(); delay(1000)
            }
        }
    }
    private var soon: Job? = null
    /** The record on the screen, so the PC sends its live parts. */
    fun look(t: String?, k: String = "") {
        val now = t?.let { it to k }; if (now == looking) return
        looking = now; soon?.cancel(); soon = scope.launch { delay(300); if (link.signedIn) { sendPhone(); watch.ping(System.currentTimeMillis()) } }
    }
    private fun ping() { scope.launch { if (link.signedIn) { sendPhone(); watch.ping(System.currentTimeMillis()) } } }
    private fun sendPhone() {
        val d = JSONObject().put("name", phoneName).put("version", BuildConfig.VERSION_NAME).put("seenAt", System.currentTimeMillis())
        looking?.let { (t, k) -> d.put("looking", JSONObject().put("t", t).put("k", k)) }
        link.save(item(phoneId), Envelope("phone", phoneId, d).text())
    }
    private val phoneName = (Settings.Global.getString(app.contentResolver, "device_name") ?: "${Build.MANUFACTURER} ${Build.MODEL}").take(100)

    // ---------------- requests ----------------

    /** Sends a request and says its id at once. Null when it may not be sent now: the PC is off, or nobody is signed in. */
    fun send(w: Wish): String? {
        val now = out.value; if (!now.signedIn || w.act.needsPc && !now.on) return null
        val id = newId(); val at = System.currentTimeMillis()
        val r = Request(id, w.act, w.args, w.label, w.about, w.show, at, at + w.act.lasts)
        // Shown in this very frame; the background thread keeps it and works out the rest.
        out.value = now.copy(requests = now.requests + r)
        scope.launch { requests[id] = r; book.save(r); publish(); put(r) }
        return id
    }
    private fun put(r: Request) {
        try { link.save(item(r.id), r.envelope(phoneId).text()) }
        catch (_: IllegalArgumentException) { keep(r.copy(step = Step.Failed, text = "It is too big to send.", endedAt = System.currentTimeMillis())); publish() }
    }
    private fun keep(r: Request) {
        val was = requests[r.id]; if (r == was) return
        // What was sent isn't needed after it worked, and a picture is big.
        val lean = if (r.step == Step.Done && r.args.has("picture")) r.copy(args = JSONObject(r.args.toString()).apply { remove("picture") }) else r
        requests[r.id] = lean; book.save(lean)
        val ended = requests.values.filter { !it.step.open }.sortedByDescending { it.endedAt }; val now = System.currentTimeMillis()
        (ended.filter { it.act.quiet && now - it.endedAt > 5 * 60_000 } + ended.filter { !it.act.quiet }.drop(50)).forEach { requests.remove(it.id); book.forget(it.id) }
    }
    /** Takes a request back while the PC hasn't begun. */
    fun cancel(id: String) { scope.launch { if (requests[id]?.step == Step.Waiting) { link.delete(item(id)); requests.remove(id); book.forget(id); publish() } } }
    /** Out of the lists; it is over. */
    fun remove(id: String) { scope.launch { if (requests[id]?.step?.open == false) { requests.remove(id); book.forget(id); publish() } } }
    fun seen(id: String) { scope.launch { requests[id]?.let { keep(it.copy(seen = true)); publish() } } }
    /** The same request once more, as a new one. */
    fun again(r: Request): String? = send(Wish(r.act, r.label, r.about, r.args, r.show))?.also { remove(r.id) }

    /** Asks for a record that isn't always there, unless that is already on its way or was just done. */
    fun open(t: String, k: String, before: Long = 0, force: Boolean = false, line: Int = 0, have: Long = 0) {
        val w = out.value; if (!w.on || k.isEmpty()) return
        val last = w.opened(t, k)
        if (last != null && (last.step.open || !force && before == 0L && System.currentTimeMillis() - last.endedAt < 5_000)) return
        send(Wishes.open(t, k, before, line, have))
    }

    /** Lets the PC look for the issues of these filters, unless it is doing that already or just did. */
    fun find(v: View) { val w = out.value; if (!w.on) return; val last = w.opened("board", Views.id(v)); if (last != null && (last.step.open || System.currentTimeMillis() - last.endedAt < 60_000 && last.step == Step.Done)) return; send(Wishes.board(v)) }

    /** The board as this phone shows it: the PC's view it began with, and the filters when they were changed here. They never go to the PC. */
    val boardView = MutableStateFlow(prefs.getString("board", null)?.let { try { view(JSONObject(it)) } catch (_: org.json.JSONException) { null } }); val boardPick = MutableStateFlow(prefs.getString("boardPick", "").orEmpty())
    fun board(pick: String, changed: View?) { boardPick.value = pick; boardView.value = changed; prefs.edit().putString("boardPick", pick).putString("board", changed?.json()?.toString()).apply() }

    // ---------------- records that are read one by one ----------------

    /** A picture, an output or a diff: too big to hold all of them. Null while it isn't here. */
    fun heavy(t: String, k: String): Flow<Any?> = touched.filter { it == "$t|$k" || it.isEmpty() }.onStart { emit("") }.map { book.one(t, k)?.record() }.flowOn(worker)
    fun receivedAt(t: String, k: String) = received["$t|$k"] ?: 0
    fun size() = book.size()

    // ---------------- what comes out ----------------

    @Suppress("UNCHECKED_CAST")
    private fun publish() {
        val now = System.currentTimeMillis(); val was = out.value; val over = Overlay(requests.values, now) { received[it] ?: 0 }
        fun <T : Any> all(t: String, old: Map<String, T>, over: (T) -> T? = { it }): Map<String, T> {
            val new = LinkedHashMap<String, T>(); (base[t] as Map<String, T>?)?.forEach { (k, v) -> over(v)?.let { new[k] = it } }
            return if (new == old) old else new
        }
        val pc = pc(); val status = link.status; val list = requests.values.toList()
        val next = was.copy(
            loaded = loaded, signedIn = link.signedIn, account = link.name.orEmpty(), email = link.email.orEmpty(), hasStore = link.hasStore, oldStore = link.oldStore, cloud = status, arriving = link.firstTime,
            reach = watch.reach(pc, status, now), pc = pc, me = (base["me"]?.values?.firstOrNull() as Me?)?.let(over::me),
            people = all("person", was.people), jira = all("jira", was.jira), cards = all("card", was.cards, over::card), activity = all("activity", was.activity), issues = all("issue", was.issues, over::issue),
            texts = all("issueText", was.texts), comments = all("comment", was.comments), drafts = all("draft", was.drafts), projects = all("project", was.projects), talks = all("thread", was.talks, over::talk),
            turns = all("turn", was.turns, over::turn), pulls = all("pr", was.pulls, over::pull), board = base["board"]?.values?.firstOrNull() as Board?, found = all("boardFound", was.found), links = all("link", was.links), pullBoard = base["prBoard"]?.values?.firstOrNull() as PullBoard?, pullTexts = all("prText", was.pullTexts), chats = all("chat", was.chats, over::chat), messages = all("message", was.messages),
            meetings = all("meeting", was.meetings), requests = if (list == was.requests) was.requests else list,
            going = list.filter { it.act.needsPc }.mapNotNull { over.going(it.about) }.associateBy { it.about },
        )
        out.value = next
    }

    // ---------------- signing in ----------------

    fun signIn(ask: (Intent) -> Unit) = link.signIn(ask)
    fun signedIn(answer: Intent?) { link.signedIn(answer); scope.launch { publish() }; ping() }
    fun signOut() = link.signOut()

    /** "dark", "light" or "phone". */
    val theme = MutableStateFlow(prefs.getString("theme", null) ?: "phone")
    fun theme(v: String) { theme.value = v; prefs.edit().putString("theme", v).apply() }

    private fun item(id: String) = "r_$id"
    private fun newId() = UUID.randomUUID().toString().replace("-", "")

    companion object {
        /** Held in memory, so every screen opens at once. The other types are read when they are looked at. */
        private val ALWAYS = listOf("pc", "me", "person", "card", "activity", "issue", "meeting", "chat", "thread", "project", "pr", "jira", "issueText", "comment", "turn", "message", "prText", "draft", "board", "boardFound", "link", "prBoard")
    }
}
