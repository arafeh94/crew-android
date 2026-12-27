package com.arafeh.crew

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Base64
import com.arafeh.myapps.sdk.Cloud
import com.arafeh.myapps.sdk.CloudChange
import com.arafeh.myapps.sdk.CloudListener
import com.arafeh.myapps.sdk.CloudStatus
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * A made-up PC and account, only in debug builds: invented people and records, and an answer to every request. It speaks only the
 * contract's own envelopes, through the same door as My Apps, so everything above it runs as it does with a real PC.
 */
class FakeLink(val context: Context, private val listener: CloudListener) : Link {
    private val prefs = context.getSharedPreferences("fake", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val pc = Handler(HandlerThread("Made-up PC").apply { start() }.looper)
    private val records = LinkedHashMap<Pair<String, String>, JSONObject>()
    @Volatile private var way = prefs.getString("pc", "on")!!
    private var looking: String? = null
    /** Requests that came while it was off. Kept over a restart, as My Apps does. */
    private val waiting = LinkedHashMap<String, JSONObject>().apply { val o = JSONObject(prefs.getString("waiting", "{}")!!); o.keys().forEach { put(it, o.getJSONObject(it)) } }
    private fun keep() = prefs.edit().putString("waiting", JSONObject().apply { waiting.forEach { (k, d) -> put(k, d) } }.toString()).apply()
    private val taken = HashSet<String>()
    private var next = 222

    override var signedIn = prefs.getBoolean("in", false); private set
    override val name get() = if (signedIn) "Sam Lee" else null
    override val email get() = if (signedIn) "sam@example.com" else null
    override var status = CloudStatus.Connecting; private set
    override var firstTime = false; private set
    override val maxItem get() = Cloud.MAX_ITEM
    override val hasStore get() = true
    override val oldStore get() = false
    override var live = false

    override fun start() { pc.post { seed(); if (signedIn) { say(CloudStatus.UpToDate) } } }
    override fun signIn(ask: (Intent) -> Unit) = signedIn(null)
    override fun signedIn(answer: Intent?) {
        signedIn = true; prefs.edit().putBoolean("in", true).apply(); firstTime = true; status = CloudStatus.Connecting
        main.post { listener.status(status); listener.sendEverything() }
        pc.postDelayed({ everything() }, 1600)
    }
    private fun everything() { if (way != "empty") send(records.map { (tk, d) -> Triple(tk.first, tk.second, d) }) else tell("me", "me", records["me" to "me"]!!); firstTime = false; say(CloudStatus.UpToDate); answer() }
    override fun signOut() { signedIn = false; prefs.edit().putBoolean("in", false).apply(); status = CloudStatus.SignedOut; main.post { listener.status(status); listener.signedOut() } }
    override fun openStore(): Intent? = null

    fun set(v: String) { if (v == "grow") { pc.post { grow("t10") }; return }; way = if (v == "reset") "on" else v; prefs.edit().putString("pc", way).apply()
        pc.post { if (v == "reset") { records.clear(); seed(); if (signedIn) everything() }
            if (way == "nonet") say(CloudStatus.Offline) else if (signedIn) say(CloudStatus.UpToDate)
            if (way == "off") tellPc(false) else if (here()) { answer(); waiting.toMap().forEach { (id, d) -> waiting.remove(id); request(id, d) }; keep() } } }
    /** "asleep" is off without having said so, "silent" answers the phone but never a request. */
    private fun here() = way !in listOf("off", "asleep", "nonet")

    override fun save(id: String, text: String) { val e = Envelope.parse(text) ?: return
        pc.postDelayed({ when (e.t) { "phone" -> { looking = e.d.optJSONObject("looking")?.let { it.optString("t") + "|" + it.optString("k") }; if (here()) answer() }; "request" -> if (e.k !in taken) { if (here()) request(e.k, e.d) else { waiting[e.k] = e.d; keep() } } } }, 350) }
    override fun delete(id: String) { pc.post { waiting.remove(id.removePrefix("r_")); keep() } }

    // ---------------- telling the phone ----------------

    private fun say(s: CloudStatus) { status = s; main.post { listener.status(s) } }
    private fun item(t: String, k: String) = "p_" + "%08x".format((t + k).hashCode()) + "%08x".format("$k|$t".hashCode())
    private fun send(all: List<Triple<String, String, JSONObject?>>) { val list = all.filter { way != "old" || it.first !in listOf("board", "link", "prBoard") }.map { (t, k, full) -> val d = if (way == "old" && t == "turn" && full != null) JSONObject(full.toString()).apply { remove("files") } else if (way == "old" && t == "pr" && full != null) JSONObject(full.toString()).apply { listOf("hidden", "methods", "method", "run").forEach(::remove) } else full; CloudChange(item(t, k), d?.let { Envelope(t, k, it).text() }, System.currentTimeMillis()) }; list.chunked(200).forEach { c -> main.post { listener.changed(c) } } }
    private fun tell(t: String, k: String, d: JSONObject) { records[t to k] = d; send(listOf(Triple(t, k, d))) }
    private fun gone(t: String, k: String) { records.remove(t to k); send(listOf(Triple(t, k, null))) }
    private fun change(t: String, k: String, vararg of: Pair<String, Any?>) { val d = JSONObject((records[t to k] ?: return).toString()); of.forEach { (n, v) -> if (v == null) d.remove(n) else d.put(n, v) }; tell(t, k, d) }
    private fun tellPc(on: Boolean) = tell("pc", "pc1", o("name" to "SAM-DESKTOP", "version" to "3.4", "since" to begun, "seenAt" to System.currentTimeMillis(), "on" to on))
    private fun answer() = tellPc(true)
    private val begun = System.currentTimeMillis() - 86_400_000

    // ---------------- requests ----------------

    private fun request(id: String, d: JSONObject) {
        if (!taken.add(id)) return
        fun result(state: String, text: String = "", ref: String = "") = send(listOf(Triple("result", id, o("state" to state, "at" to System.currentTimeMillis()).apply { if (text.isNotEmpty()) put("text", text); if (ref.isNotEmpty()) put("ref", ref) })))
        val word = d.optString("do"); val quick = word == "open" || word == "chat.read" || word == "refresh"
        if (System.currentTimeMillis() > d.optLong("until")) return result("late")
        if (way == "silent") return
        if (!quick) when (way) { "fail" -> { pc.postDelayed({ result("failed", when (word) { "pr.merge" -> "It has conflicts with dev"; "issue.move" -> "Jira didn't allow it"; else -> "Your PC couldn't reach it" }) }, 900); return }; "late" -> { result("late"); return }; "unsure" -> { result("unsure", "Crew was closed in the middle. Look in Jira if it was done."); return } }
        val wait = when { way == "slow" -> 8000L; quick -> 700L; word == "issue.draft" -> 2600L; else -> 900L }
        if (wait > 2000) pc.postDelayed({ result("working") }, 800)
        pc.postDelayed({ try { val done = act(id, word, d.optJSONObject("args") ?: JSONObject()); result(if (done.first) "done" else "failed", if (done.first) "" else done.second, if (done.first) done.second else "") } catch (e: Exception) { result("failed", "Your PC couldn't do it") } }, wait)
    }
    private fun now() = System.currentTimeMillis()
    private fun act(id: String, word: String, a: JSONObject): Pair<Boolean, String> { val k = a.optString("key")
        when (word) {
            "open" -> { val t = a.optString("t"); val of = a.optString("k"); if (of.endsWith(":env") || of == "f-env") return false to "This file may hold secrets, so it stays on your PC."; if (a.has("before")) return older(of, a.optLong("before")) to ""
                if (t == "message" || t == "turn") { val list = records.filter { it.key.first == t && it.key.second.startsWith("$of/") }; if (list.isEmpty()) return false to "There is nothing in it"; send(list.map { Triple(t, it.key.second, it.value) }); return true to "" }
                if (t == "file") { val f = fileOf(of) ?: return false to "It isn't on your PC any more"; if (a.optLong("have") != f.optLong("changed")) send(listOf(Triple(t, of, f))); return true to "" }
                if (t == "files" && way == "old") return false to "Your PC doesn't know this yet"
                if (t == "board") { val v = a.getJSONObject("view"); val s = v.getJSONArray("statuses").let { l -> (0 until l.length()).map { l.getString(it).lowercase() } }; val hits = later.filter { (_, d) -> s.isEmpty() || d.optString("status").lowercase() in s }
                    send(hits.map { (k, d) -> records["issue" to k] = d; Triple("issue", k, d) } + Triple("boardFound", of, o("keys" to JSONArray(hits.keys.toList()), "more" to s.isEmpty(), "at" to now()))); return true to "" }
                val r = records[t to of] ?: made(t, of) ?: return false to "It isn't on your PC any more"; tell(t, of, r) }
            "refresh" -> everything()
            "card.done" -> gone("card", a.optString("id"))
            "issue.comment" -> { tell("comment", "$k/$id", o("issueKey" to k, "personId" to "sam", "who" to "Sam Lee", "at" to now(), "text" to a.optString("text"))); did("commented on $k", k) }
            "issue.move" -> { val m = moves.first { it.first == a.optString("move") }; change("issue", k, "status" to m.second, "statusKind" to m.third, "updated" to now()); did("moved $k to ${m.second}", k) }
            "issue.assign" -> change("issue", k, "personId" to a.optString("personId").ifEmpty { null }, "updated" to now())
            "issue.draft" -> { val text = a.optString("text"); val said = text.replace(Regex("@\\w+\\s*"), "").trim(); if (said.isEmpty()) return false to "Write a few words about it too."
                tell("draft", id, if (said.contains("arrive twice")) o("title" to "Password reset email is sent twice", "text" to "After a password reset, the customer gets the same email two times, a few seconds apart.", "type" to "Bug", "project" to "SHOP", "personId" to "omar", "priority" to "High")
                    else o("title" to said.replaceFirstChar(Char::uppercase).take(80), "text" to "$said.", "type" to if (text.contains("@story")) "Story" else if (text.contains("@bug")) "Bug" else "Task", "project" to "SHOP", "personId" to people.firstOrNull { text.contains("@" + it.first, true) }?.first.orEmpty(), "priority" to "Medium")) }
            "issue.create" -> { val key = "SHOP-${next++}"; val type = types.find { it.second.equals(a.optString("type"), true) }?.second ?: return false to "This project doesn't have this type of issue."
                tell("issue", key, o("title" to a.optString("title"), "type" to type, "typeKind" to type.lowercase(), "status" to "To do", "statusKind" to "todo", "personId" to a.optString("personId"), "priority" to a.optString("priority"), "updated" to now(), "project" to a.optString("project")))
                tell("issueText", key, o("text" to a.optString("text"), "moves" to moveList(), "pictures" to JSONArray())); did("created $key", key); return true to key }
            "ask.send" -> { if (a.optString("threadId").let { it.isNotEmpty() && it == "t7" && records["thread" to it]!!.optString("state") == "asks" }) return false to "Claude waits for an answer on your PC first."; return true to ask(a) }
            "ask.answer" -> { val t = a.optString("threadId"); val (key, turn) = turns(t).last(); val q = turn.getJSONObject("ask"); val said = a.optString("text").ifEmpty { q.getJSONArray("options").let { l -> (0 until l.length()).map { l.getJSONObject(it) }.first { it.getString("id") == a.optString("option") }.getString("title") } }
                change("turn", key, "ask" to JSONObject(q.toString()).put("answered", true).apply { remove("options") }, "done" to true); work(t, "I built the page with that answer: $said.", null) }
            "ask.stop" -> { val t = a.optString("threadId"); stopped += t; change("thread", t, "state" to "done", "status" to "Stopped", "updated" to now()); turns(t).lastOrNull()?.let { change("turn", it.first, "done" to true) } }
            "ask.undo" -> turns(a.optString("threadId")).forEach { (key, t) -> val c = t.optJSONArray("changes") ?: return@forEach; val list = JSONArray(); var hit = false; for (i in 0 until c.length()) { val x = JSONObject(c.getJSONObject(i).toString()); if (x.optString("id") == a.optString("change")) { x.put("undone", true); hit = true }; list.put(x) }; if (hit) change("turn", key, "changes" to list) }
            "pr.hide" -> { change("pr", k, "hidden" to a.optBoolean("hidden").takeIf { it }); pullViews() }
            "pr.close" -> { if (records["pr" to k]!!.optString("head") != a.optString("head")) return false to "The pull request has changed. Look at it again."; change("pr", k, "state" to "closed", "updated" to now()); pullViews() }
            "pr.stop" -> { stopped += k; records["pr" to k]!!.optJSONObject("run")?.let { change("pr", k, "run" to JSONObject(it.toString()).put("state", "stopped")) } }
            "pr.merge" -> { if (a.optString("method") == "m-claude" || a.optString("method") == "m-deploy") { runCommand(k, a); return true to "" }; if (records["pr" to k]!!.optString("head") != a.optString("head")) return false to "The pull request has changed. Look at it again."; if (records["pr" to k]!!.optBoolean("conflicts")) return false to "It has conflicts with dev"; change("pr", k, "state" to "merged", "updated" to now()); pullViews() }
            "project.start", "project.stop" -> { val p = a.optString("id"); val on = word == "project.start"; change("project", p, "state" to if (on) "running" else "stopped", "since" to now(), "error" to null); if (on) output(p) }
            "clock.in" -> clock("in", a.optString("place")); "clock.back" -> clock("in", null); "clock.break" -> clock("break", null); "clock.out" -> clock("out", null)
            "chat.send" -> { val chat = a.optString("chatId").ifEmpty { "dm-" + a.getString("personId") }; if (("chat" to chat) !in records) tell("chat", chat, o("name" to records["person" to a.getString("personId")]!!.getString("name"), "group" to false, "personIds" to JSONArray(listOf("sam", a.getString("personId"))), "last" to "", "at" to now(), "unread" to false))
                val pics = JSONArray(); if (a.has("picture")) { val ref = "sent-$id"; records["picture" to ref] = o("mime" to "image/jpeg", "data" to a.optString("picture")); pics.put(o("ref" to ref, "name" to "Photo", "w" to 400, "h" to 300)) }
                tell("message", "$chat/$id", o("chatId" to chat, "personId" to "sam", "who" to "Sam Lee", "mine" to true, "at" to now(), "text" to a.optString("text"), "pictures" to pics, "files" to JSONArray(), "issueKeys" to JSONArray(Regex("SHOP-\\d+").findAll(a.optString("text")).map { it.value }.toList()), "requestId" to id))
                change("chat", chat, "last" to a.optString("text").ifEmpty { "Sent a picture" }, "lastWho" to "Sam Lee", "at" to now(), "unread" to false)
                val other = records["chat" to chat]!!.getJSONArray("personIds").let { l -> (0 until l.length()).map { l.getString(it) }.firstOrNull { it != "sam" } }
                if (other != null) pc.postDelayed({ if (here()) { say(chat, other, listOf("Thanks, that helps.", "Good, I'll look at it.", "Let's do that.").random()) } }, 5000); return true to chat }
            "chat.read" -> change("chat", a.optString("chatId"), "unread" to false)
            "meeting.answer" -> change("meeting", a.optString("id"), "answer" to when (a.optString("answer")) { "accept" -> "accepted"; "maybe" -> "maybe"; else -> "declined" })
            else -> return false to "Update Crew on your PC."
        }
        return true to ""
    }
    private val later = LinkedHashMap<String, JSONObject>()
    private fun runCommand(k: String, a: JSONObject) { stopped -= k; val claude = a.optString("method") == "m-claude"; val since = now(); val steps = if (claude) listOf("Read the pull request", "Checks passed on dev", "Merging into dev") else listOf("Building ${a.optJSONObject("inputs")?.optString("tag")} for ${a.optJSONObject("inputs")?.optString("into")}", "Pushing")
        fun step(i: Int) { if (k in stopped) return; val over = i == steps.size; val good = claude; change("pr", k, "run" to o("id" to "run$since", "name" to if (claude) "Claude Merge" else "Merge and tag", "state" to if (!over) "running" else if (good) "done" else "failed", "since" to since, "steps" to JSONArray(steps.take(i + 1)), "text" to if (over && !good) "The tag is there already." else null, "threadId" to if (claude) "t8" else null))
            if (!over) pc.postDelayed({ step(i + 1) }, 5000) else if (good) { change("pr", k, "state" to "merged", "updated" to now()); pullViews() } }
        step(0) }
    /** The lists as Crew makes them, hidden ones only in Hidden. */
    private fun pullViews() { val all = records.filter { it.key.first == "pr" }.map { it.key.second to it.value }.sortedByDescending { it.second.optLong("updated") }; fun v(id: String, name: String, kind: String, test: (JSONObject) -> Boolean) = o("id" to id, "name" to name, "kind" to kind, "keys" to JSONArray(all.filter { (_, d) -> d.optBoolean("hidden") == (kind == "hidden") && test(d) }.map { it.first }))
        fun open(d: JSONObject): Boolean = d.optString("state") == "open"
        tell("prBoard", "prs", o("views" to JSONArray(listOf(v("open", "All open", "open") { open(it) }, v("review", "Needs my review", "review") { open(it) && it.optBoolean("forMe") }, v("mine", "My PRs", "mine") { open(it) && it.optBoolean("mine") }, v("drafts", "Drafts", "drafts") { open(it) && it.optBoolean("draft") }, v("merged", "Merged", "merged") { it.optString("state") == "merged" }, v("hidden", "Hidden", "hidden") { true }, v("s1", "Backend", "saved") { open(it) })))) }
    private fun say(chat: String, who: String, text: String) { val name = records["person" to who]?.optString("name") ?: who; tell("message", "$chat/${now()}", o("chatId" to chat, "personId" to who, "who" to name, "mine" to false, "at" to now(), "text" to text)); change("chat", chat, "last" to text, "lastWho" to name, "at" to now(), "unread" to (looking != "chat|$chat")) }
    private fun did(text: String, key: String) = tell("activity", "a${now()}", o("issueKey" to key, "title" to records["issue" to key]?.optString("title"), "personId" to "sam", "who" to "Sam Lee", "text" to text, "at" to now()))
    private fun clock(state: String, place: String?) { val me = JSONObject(records["me" to "me"]!!.toString()); val c = me.getJSONObject("clock").put("state", state).put("since", now()); if (place != null) c.put("place", place); tell("me", "me", me); change("person", "sam", "state" to state, "since" to now(), "place" to c.optString("place")) }

    // ---------------- Claude ----------------

    private val stopped = HashSet<String>()
    private fun turns(t: String) = records.filter { it.key.first == "turn" && it.key.second.startsWith("$t/") }.map { it.key.second to it.value }.sortedBy { it.second.optInt("n") }
    private fun ask(a: JSONObject): String { val new = !a.has("threadId"); val t = a.optString("threadId").ifEmpty { "t${now()}" }; val text = a.optString("text")
        if (new) { val p = records["project" to a.optString("projectId")]!!; tell("thread", t, o("projectId" to a.optString("projectId"), "project" to p.optString("name"), "branch" to p.optString("branch"), "title" to text.lineSequence().first().take(60).ifEmpty { "A picture" }, "state" to "working", "status" to "Reading", "since" to now(), "updated" to now(), "mode" to a.optString("mode"), "model" to a.optString("model").ifEmpty { "claude:claude-opus-5-6" })) }
        val n = (turns(t).lastOrNull()?.second?.optInt("n") ?: 0) + 1; tell("turn", "$t/$n", o("threadId" to t, "n" to n, "by" to "me", "text" to text, "at" to now(), "done" to true)); val about = a.optString("file").takeIf { it.isNotEmpty() }?.let { ref -> DOCS.find { it.ref == ref }?.name }; work(t, (if (about != null) "About `$about`: " else "") + "I looked at it. The **setting** is read once when the app starts, so a change only counts after a restart.\n\n1. `settings.py` keeps the value\n2. `cart.py` now asks for it each time\n\nThe tests pass.", "Read the setting each time"); return t }
    /** Writes an answer piece by piece, as the PC sends it while a phone looks. */
    private fun work(t: String, text: String, title: String?) { stopped -= t; val n = (turns(t).lastOrNull()?.second?.optInt("n") ?: 0) + 1; val key = "$t/$n"; val at = now(); change("thread", t, "state" to "working", "status" to "Reading the project", "since" to at, "updated" to at)
        val words = text.split(Regex("(?<=\\s)")); val steps = JSONArray()
        fun write(i: Int) { if (t in stopped) return
            if (i == 1) steps.put("Read 3 files"); if (i == 3) steps.put("Searched for get_setting")
            val done = i * 8 >= words.size + 24; val said = words.take(((i - 2) * 8).coerceAtLeast(0)).joinToString("")
            tell("turn", key, o("threadId" to t, "n" to n, "by" to "claude", "text" to said, "at" to at, "steps" to JSONArray(steps.toString()), "seconds" to (now() - at) / 1000, "done" to done, "changes" to JSONArray().apply { if (done && title != null) put(o("id" to "c$at", "title" to title, "files" to 2, "added" to 14, "removed" to 5, "undone" to false)) }).apply { if (done && title != null) put("files", JSONArray(listOf(doc("f-set", "changed", "settings.py"), doc("f-cart", "changed", "cart.py")))) })
            if (done) change("thread", t, "state" to "done", "status" to if (title != null) "Done. 1 commit on ${records["thread" to t]!!.optString("branch")}." else "Done.", "updated" to now())
            else { if (i > 2) change("thread", t, "status" to "Running the tests, ${(i * 9).coerceAtMost(63)} of 63 passed"); pc.postDelayed({ write(i + 1) }, 1000) } }
        write(0) }

    /** A piece of a long answer: everything a real one has. */
    private fun piece(i: Int) = when (i % 7) {
        0 -> "## Part ${i + 1}\n\nThe discount is taken from the **price of the items**, and shipping is added after. Orders with one coupon don't change; orders with two were *wrong by up to 10%*. See SHOP-214 and `cart.py`, which asks for the setting each time instead of keeping it."
        1 -> "```python\ndef total(cart, coupons):\n    price = sum(i.price * i.count for i in cart.items)  # part $i\n    for c in coupons:\n        price -= c.off(price)\n    return max(price, 0) + shipping(cart)\n```"
        2 -> "1. Read the cart and its coupons in one go\n2. Take off what each coupon gives, **biggest first**\n3. Add shipping, unless the order is above the free limit\n   - this limit counts *before* the coupons\n   - it is kept in `settings.py`"
        3 -> "| Case | Before | After |\n| --- | ---: | ---: |\n| No coupon | 40.00 | 40.00 |\n| One coupon | 36.40 | 36.40 |\n| Two coupons | 33.10 | 32.76 |\n| Gift card, part $i | 12.00 | 10.00 |"
        4 -> "> The rounding happens once, at the end. Doing it for each item gave a cent too much in about one order of thirty.\n\nThat is also why the export didn't agree with the invoice: it added up numbers that were rounded already, [as the notes say](https://example.com/notes)."
        5 -> "- Orders with one gift card\n- Orders with a card and a coupon\n- A card that is worth more than the order\n- An order that is changed after it was paid"
        else -> "I looked at `src/api.ts:142` as well. The call there sends the mail address without cleaning it, so a space at the end made a second account. It is trimmed now, and a test covers it. Nothing else calls it, so the change is small and safe to take in with the rest of this work." }
    private fun long(from: Int, pieces: Int) = (from until from + pieces).joinToString("\n\n", transform = ::piece)
    private fun files() = JSONArray(listOf(doc("f-set", "changed", "settings.py"), doc("f-cart", "changed", "cart.py"), doc("f-api", "named", "src/api.ts:142"), doc("f-shot", "made", "login-shot.png"), doc("f-tsx", "made", "login.tsx")))
    /** The chat to measure with: 60 turns, half of them long answers. */
    private fun seedLong() { val now = now(); records["thread" to "t10"] = o("projectId" to "backend", "project" to "shop_backend", "branch" to "dev", "title" to "A long chat about totals", "state" to "done", "status" to "Done. 3 commits on dev.", "since" to now - 9_000_000, "updated" to now - 60_000, "mode" to "auto", "model" to "claude:claude-opus-5-6")
        for (n in 1..60) records["turn" to "t10/$n"] = if (n % 2 == 1) o("threadId" to "t10", "n" to n, "by" to "me", "text" to "Question ${(n + 1) / 2}: why is the total wrong with two coupons, and does it touch the export?", "at" to now - (61 - n) * 120_000L, "done" to true)
            else o("threadId" to "t10", "n" to n, "by" to "claude", "text" to "Answer ${n / 2}. " + long(n, 9 + n % 5), "at" to now - (61 - n) * 120_000L, "seconds" to 71, "steps" to JSONArray(listOf("Read 3 files", "Searched for get_setting", "Ran the tests")), "done" to true).apply { if (n % 4 == 0) put("files", files()).put("changes", JSONArray().put(o("id" to "c$n", "title" to "Coupons before shipping, part $n", "files" to 2, "added" to 14, "removed" to 5, "undone" to false))) } }
    /** An answer that grows for a minute, once a second as the real one does. */
    private fun grow(t: String) { val n = (turns(t).lastOrNull()?.second?.optInt("n") ?: 0) + 1; val key = "$t/$n"; val at = now(); val all = long(0, 40); stopped -= t; change("thread", t, "state" to "working", "status" to "Working", "since" to at, "updated" to at)
        fun write(i: Int) { if (t in stopped) return; val done = i >= 60; tell("turn", key, o("threadId" to t, "n" to n, "by" to "claude", "text" to all.take(all.length * i / 60), "at" to at, "steps" to JSONArray(listOf("Read 3 files")), "seconds" to i, "done" to done).apply { if (done) put("files", files()) })
            if (done) change("thread", t, "state" to "done", "status" to "Done.", "updated" to now()) else { change("thread", t, "status" to "Running the tests, $i of 63 passed"); pc.postDelayed({ write(i + 1) }, 1000) } }
        write(1) }

    // ---------------- what comes when it is asked for ----------------

    private fun older(chat: String, before: Long): Boolean { val day = 86_400_000L; if (before < now() - 9 * day) return true
        send((1..30).map { i -> val at = before - i * 3_600_000; val mine = i % 3 == 0; Triple("message", "$chat/old$at", o("chatId" to chat, "personId" to if (mine) "sam" else "omar", "who" to if (mine) "Sam Lee" else "Omar Haddad", "mine" to mine, "at" to at, "text" to listOf("Did the export finish?", "Yes, all 412 orders.", "The staging shop is up again.", "Can you look at the cart test?")[i % 4])) }); return true }
    private fun made(t: String, k: String): JSONObject? = when (t) {
        "picture" -> picture(k.removeSuffix("/full"), k.endsWith("/full")); "output" -> { output(k); records["output" to k] }
        "issueText" -> records["issue" to k]?.let { o("text" to "Nobody wrote more than the title yet.", "moves" to moveList(), "pictures" to JSONArray()) }
        "prText" -> records["pr" to k]?.let { o("summary" to "Small and clear. It touches **two files** and comes with a test.", "files" to JSONArray().put(file("$k:a", "search.py", "shop/search", it.optInt("added") - 12, it.optInt("removed"))).put(file("$k:b", "test_search.py", "tests/search", 12, 0))) }
        "files" -> { val refs = LinkedHashMap<String, JSONObject>(); turns(k).reversed().forEach { (_, d) -> val l = d.optJSONArray("files"); for (i in 0 until (l?.length() ?: 0)) { val f = JSONObject(l!!.getJSONObject(i).toString()); f.remove("says"); if (f.optString("how") != "named") refs.putIfAbsent(f.optString("ref"), f) } }; o("files" to JSONArray(refs.values.toList()), "more" to false, "at" to now()) }
        "diff" -> diff(k); else -> null }
    private class D(val ref: String, val name: String, val folder: String, val kind: String, val added: Int? = null, val removed: Int? = null)
    private fun format(n: String) = when (n.substringAfterLast('.')) { "pdf" -> "pdf"; "docx" -> "word"; "xlsx" -> "sheet"; else -> null }
    private val DOCS = listOf(D("f-pdf", "price-list.pdf", "docs", "design"), D("f-word", "gift-cards.docx", "docs", "design"), D("f-xlsx", "fees.xlsx", "docs", "design"), D("f-split", "login-split.figcraft", "tests", "design"), D("f-glass", "login-glass-dark.figcraft", "tests", "design"), D("f-mobile", "login-mobile.figcraft", "tests", "design"), D("f-shot", "login-shot.png", "tests", "picture"), D("f-gone", "login-old.figcraft", "tests", "design"),
        D("f-tsx", "login.tsx", "src/pages", "code", 24, 2), D("f-readme", "README.md", "", "markdown", 6, 0), D("f-csv", "a_very_long_file_name_for_all_orders_of_the_year.csv", "exports/2026/a/folder/that/goes/deep", "code", 90000, 0), D("f-zip", "fonts.zip", "assets", "other"), D("f-env", "settings.local", "config", "code"), D("f-empty", "empty.txt", "tests", "code"), D("f-api", "api.ts", "src", "code"), D("f-set", "settings.py", "shop", "code", 8, 3), D("f-cart", "cart.py", "shop", "code", 6, 2))
    private fun doc(ref: String, how: String, vararg says: Any): JSONObject { val d = DOCS.first { it.ref == ref }; return o("ref" to ref, "name" to d.name, "folder" to d.folder, "kind" to d.kind, "size" to 4200, "format" to format(d.name), "how" to how, "added" to d.added, "removed" to d.removed, "diff" to if (d.added != null) "g-$ref" else null, "says" to JSONArray(says.map { val m = Regex("[:#]L?(\\d+)").find(it.toString()); o("text" to it, "line" to m?.groupValues?.get(1)?.toInt()) })) }
    private val written = 1_700_000_000_000L
    private fun fileOf(k: String): JSONObject? { val ref = k.substringBefore('/'); val page = k.substringAfter('/', "1").toInt(); val d = DOCS.find { it.ref == ref && ref != "f-gone" } ?: return null; val f = o("name" to d.name, "folder" to d.folder, "kind" to d.kind, "size" to 4200, "format" to format(d.name), "changed" to written)
        when { format(d.name) != null -> { val pages = (1..if (ref == "f-pdf") 200 else 5).map { o("name" to if (ref == "f-xlsx") "Sheet $it" else "", "w" to 400, "h" to 620) }; drawn(f, 400, 620, 0xFFF8F8F4.toInt(), "Page $page"); f.put("page", page).put("pages", JSONArray(pages)).put("morePages", ref == "f-pdf") }
            d.kind == "design" -> { val pages = if (ref == "f-split") listOf(o("name" to "Sign in", "w" to 1440, "h" to 1024), o("name" to "Forgotten password", "w" to 1440, "h" to 1024)) else listOf(o("name" to "Sign in", "w" to if (ref == "f-mobile") 390 else 1440, "h" to if (ref == "f-mobile") 844 else 1024)); drawn(f, if (ref == "f-mobile") 390 else 1440, if (ref == "f-mobile") 844 else 1024, if (ref == "f-glass") 0xFF17120E.toInt() else 0xFFF8F8F4.toInt(), pages[page - 1].optString("name")); f.put("page", page).put("pages", JSONArray(pages)) }
            d.kind == "picture" -> drawn(f, 800, 600, 0xFFE9ECF1.toInt(), "A picture"); ref == "f-csv" -> f.put("text", (1..6000).joinToString("\n") { "${it + 40000},\"Order ${it + 40000}\",${it * 7 % 90}.00,2026-0${it % 9 + 1}-14" }).put("from", 40001).put("cut", true)
            ref == "f-readme" -> f.put("text", "# Shop\n\nThe **web shop**. Start it with `npm run dev`.\n\n- Pages are in `src/pages`\n- The API is in [the notes](https://example.com/notes)\n\n| Page | File |\n| --- | --- |\n| Sign in | login.tsx |\n\n```sh\nnpm install\nnpm run dev\n```\n"); ref == "f-empty" -> f.put("text", "")
            ref == "f-api" -> f.put("text", (1..400).joinToString("\n") { if (it == 142) "export const signIn = (mail: string) => post(\"/sign-in\", { mail })" else "export const call$it = () => get(\"/call/$it\") // number $it" })
            ref == "f-tsx" -> f.put("text", TSX); else -> f.put("text", "\"\"\"Settings of the shop.\"\"\"\nfrom functools import cache\n\n\n@cache\ndef get_setting(name, default=None):\n    # Read once, kept until the end\n    return STORE.get(name, default) or 10\n") }
        return f }
    private fun drawn(f: JSONObject, w: Int, h: Int, back: Int, name: String) { val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); c.drawColor(back); p.color = 0xFF33424F.toInt(); p.textSize = w / 18f; if (back == 0xFF17120E.toInt()) p.color = 0xFFF1E6D0.toInt(); c.drawText(name, w * .08f, h * .2f, p)
        fun r(y: Float, color: Int) { p.color = color; c.drawRoundRect(w * .08f, h * y, w * .6f, h * (y + .09f), 14f, 14f, p) }; r(.3f, 0xFFD5D7D8.toInt()); r(.44f, 0xFFD5D7D8.toInt()); r(.62f, 0xFF1F6F8B.toInt()); p.color = 0xFF1F6F8B.toInt(); c.drawCircle(w * .8f, h * .45f, w * .12f, p)
        val out = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, out); f.put("mime", "image/png").put("w", w).put("h", h).put("data", Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)) }
    private fun output(p: String) { val name = records["project" to p]?.optString("name"); val lines = if (p == "demo") listOf("$ python manage.py runserver", "Performing system checks...", "System check identified no issues.", "Starting server at 127.0.0.1:8000", "GET /  200", "GET /cart  200", "POST /cart/coupon  200", "GET /checkout  500", "", "Traceback (most recent call last):", "  views.py, line 88, in checkout", "  rate = RATES[zone]", "KeyError: 'EU-2'", "", "Process ended with code 1") else listOf("$ start $name", "Ready in 412 ms") + (1..60).map { "GET /products?page=$it  200" }
        tell("output", p, o("lines" to JSONArray(lines), "at" to now())) }
    private fun diff(k: String): JSONObject { fun l(kind: String, old: Int, new: Int, text: String) = JSONArray(listOf(kind, old, new, text))
        if (k.contains("cut")) return o("name" to "orders.csv", "cut" to true, "hunks" to JSONArray().put(o("head" to "", "lines" to JSONArray((1..300).map { l("+", 0, it, "$it,\"Order $it\",${it * 7 % 90}.00") }))))
        return o("name" to (DOCS.find { "g-" + it.ref == k }?.name ?: if (k.endsWith("b")) "test_totals.py" else "totals.py"), "cut" to false, "hunks" to JSONArray().put(o("head" to "def order_total(order):", "lines" to JSONArray(listOf(l(" ", 41, 41, "items = sum(i.price for i in order.items)"), l("-", 42, 0, "total = items + shipping(order)"), l("-", 43, 0, "for c in order.coupons:"), l("-", 44, 0, "  total -= total * c.percent"), l("+", 0, 42, "total = items"), l("+", 0, 43, "for c in order.coupons:"), l("+", 0, 44, "  total -= items * c.percent"), l("+", 0, 45, ""), l("+", 0, 46, "if not order.free_shipping:"), l("+", 0, 47, "  total += shipping(order)"), l(" ", 45, 48, "return max(total, 0)")))))
            .put(o("head" to "def shipping(order):", "lines" to JSONArray(listOf(l(" ", 58, 61, "if not order.items:"), l("-", 59, 0, "  return None"), l("+", 0, 62, "  return 0"), l(" ", 60, 63, "zone = zone_of(order.address)"), l(" ", 61, 64, "return RATES[zone]")))))) }
    /** A drawing of a page with something wrong on it. */
    private fun picture(ref: String, full: Boolean): JSONObject { val tall = ref.endsWith("2"); val k = if (full) 4f else 1f; val w = if (tall) 220 else 320; val h = if (tall) 220 else 205; val b = Bitmap.createBitmap((w * k).toInt(), (h * k).toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(b); c.scale(k, k); val p = Paint(Paint.ANTI_ALIAS_FLAG); c.drawColor(0xFFE9ECF1.toInt())
        fun r(x: Float, y: Float, x2: Float, y2: Float, color: Int) { p.color = color; c.drawRoundRect(x, y, x2, y2, 8f, 8f, p) }
        if (tall) { r(55f, 14f, 165f, 206f, 0xFFFFFFFF.toInt()); r(68f, 30f, 150f, 42f, 0xFFC4CAD4.toInt()); r(68f, 54f, 130f, 62f, 0xFFD9DEE6.toInt()) } else { r(24f, 20f, 210f, 40f, 0xFFC4CAD4.toInt()); r(24f, 60f, 296f, 74f, 0xFFD5DAE2.toInt()); r(24f, 90f, 260f, 104f, 0xFFD5DAE2.toInt()); r(24f, 134f, 296f, 180f, 0xFFD98A8A.toInt()); p.color = 0xFFFFFFFF.toInt(); p.textSize = 20f; c.drawText("Total 118.00", 40f, 164f, p) }
        val out = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 85, out); return o("mime" to "image/jpeg", "w" to b.width, "h" to b.height, "data" to Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)) }

    // ---------------- what there is ----------------

    private fun o(vararg of: Pair<String, Any?>) = JSONObject().apply { of.forEach { (k, v) -> if (v != null) put(k, v) } }
    private fun file(ref: String, name: String, folder: String, added: Int, removed: Int) = o("ref" to ref, "name" to name, "folder" to folder, "added" to added, "removed" to removed)
    private val moves = listOf(Triple("11", "To do", "todo"), Triple("21", "In progress", "doing"), Triple("31", "Review", "review"), Triple("41", "Blocked", "blocked"), Triple("51", "Done", "done"))
    private fun moveList() = JSONArray(moves.map { (id, to, kind) -> o("id" to id, "name" to "Move to $to", "to" to to, "kind" to kind) })
    private val types = listOf("10" to "Bug", "11" to "Story", "12" to "Task")
    private val people = listOf("sam" to "Sam Lee", "omar" to "Omar Haddad", "maya" to "Maya Stone", "nour" to "Nour Aziz", "karim" to "Karim Said", "lina" to "Lina Berg", "yara" to "Yara Cole", "rami" to "Rami Fox")

    private fun seedViews() { val stages = listOf(0.0, 2.0, 3.0, 3.5, 9.0); val cat = listOf("new", "indeterminate", "indeterminate", "indeterminate", "done"); val epics = listOf("SHOP-100" to "New checkout", "SHOP-120" to "Faster shop"); fun arr(vararg x: Any) = JSONArray(x.toList())
        records.filter { it.key.first == "issue" && it.key.second.startsWith("SHOP-2") || it.key.second.startsWith("SHOP-1") && it.key.first == "issue" }.forEach { (k, d) -> val n = moves.indexOfFirst { it.second == d.optString("status") }; if (n < 0) return@forEach; val num = k.second.substringAfter('-').toIntOrNull() ?: 0; d.put("category", cat[n]).put("stage", stages[n]).put("statusSince", d.optLong("updated") - num * 100_000L); if (num % 3 > 0) epics[num % 3 - 1].let { (e, name) -> d.put("epic", o("key" to e, "name" to name)) } }
        for (n in 150..165) later["SHOP-$n"] = o("title" to listOf("Old banner", "Smaller pictures", "Sign in with a code", "Prices in two currencies")[n % 4] + " $n", "type" to "Task", "typeKind" to "task", "status" to "Done", "statusKind" to "done", "category" to "done", "stage" to 9, "personId" to people[n % 6].first, "priority" to "Low", "updated" to now() - (170 - n) * 86_400_000L, "project" to "SHOP")
        fun v(id: String, name: String, group: String, statuses: JSONArray, people: JSONArray = arr(), types: JSONArray = arr(), filters: JSONObject = JSONObject()) = o("id" to id, "name" to name, "types" to types, "statuses" to statuses, "people" to people, "filters" to filters, "groupBy" to group, "sort" to "updated")
        records["board" to "board"] = o("views" to arr(v("in-progress", "In progress", "users", arr("In progress")), v("team", "My team", "status", arr("In progress", "Review", "Blocked"), arr("group:Shop")), v("all", "All", "none", arr()), v("bugs", "Bugs this week", "epic", arr(), types = arr("Bug"), filters = o("updated" to "7"))), "view" to "team", "team" to JSONArray(people.map { it.first }), "groups" to arr(o("name" to "Shop", "people" to arr("sam", "maya", "omar", "lina")), o("name" to "Design", "people" to arr("nour", "yara"))),
            "statuses" to JSONArray(moves.mapIndexed { i, m -> o("name" to m.second, "kind" to m.third, "category" to cat[i], "stage" to stages[i]) }), "here" to JSONArray(moves.map { it.second }), "statusFilters" to arr(o("name" to "Active", "statuses" to arr("In progress", "Review"))), "types" to JSONArray(types.map { it.second }), "priorities" to arr("Highest", "High", "Medium", "Low"), "epics" to JSONArray(epics.map { o("key" to it.first, "name" to it.second) }))
        records["link" to "l1"] = o("name" to "Shop", "projects" to arr("backend", "web")); records["thread" to "t9"] = o("projectId" to "l1", "project" to "Shop", "link" to "l1", "title" to "Why does the cart reload twice?", "state" to "done", "status" to "Changed 3 files in 2 repos", "since" to now() - 9_000_000, "updated" to now() - 8_000_000, "mode" to "auto", "model" to "claude:claude-opus-5-6"); records["turn" to "t9/1"] = o("threadId" to "t9", "n" to 1, "by" to "me", "text" to "Why does the cart reload twice?", "at" to now() - 9_000_000, "done" to true); records["turn" to "t9/2"] = o("threadId" to "t9", "n" to 2, "by" to "claude", "text" to "Both repos asked for it. Now only `shop_web` does.", "at" to now() - 8_900_000, "seconds" to 71, "done" to true)
        fun input(id: String, label: String, vararg of: String) = o("id" to id, "label" to label, "options" to if (of.isEmpty()) null else JSONArray(of.toList()))
        records.filter { it.key.first == "pr" }.forEach { (_, d) -> d.put("methods", arr(o("id" to "m-claude", "name" to "Claude Merge", "kind" to "command"), o("id" to "m-deploy", "name" to "Merge and tag", "kind" to "command", "inputs" to arr(input("into", "Target", "dev", "uat"), input("tag", "Tag"))), o("id" to "merge", "name" to "Merge", "kind" to "github"), o("id" to "squash", "name" to "Squash and merge", "kind" to "github"), o("id" to "rebase", "name" to "Rebase and merge", "kind" to "github"))).put("method", "m-claude") }
        pullViews() }

    private fun seed() { val now = now(); val min = 60_000L; val hour = 60 * min; val day = 24 * hour; val zone = ZoneId.systemDefault(); val today = LocalDate.now(zone)
        fun put(t: String, k: String, vararg of: Pair<String, Any?>) { records[t to k] = o(*of) }
        fun at(d: Long, h: Int, m: Int) = today.plusDays(d).atTime(LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()
        put("pc", "pc1", "name" to "SAM-DESKTOP", "version" to "3.4", "since" to begun, "seenAt" to now - 32 * min, "on" to true)
        put("me", "me", "personId" to "sam", "name" to "Sam Lee", "email" to "sam@example.com", "models" to JSONArray(listOf(o("id" to "claude:claude-opus-5-6", "name" to "claude-opus-5-6 \u00b7 claude"), o("id" to "claude:claude-sonnet-5-6", "name" to "claude-sonnet-5-6 \u00b7 claude"))), "model" to "claude:claude-opus-5-6", "mode" to "auto", "places" to JSONArray(listOf("Office", "Remote")), "place" to "Office", "clock" to o("state" to "in", "since" to now - 84 * min, "place" to "Office"), "clockReady" to true)
        listOf(Triple("in", 84L, "Office"), Triple("in", 139L, "Office"), Triple("in", 114L, "Remote"), Triple("in", 69L, "Remote"), Triple("in", 44L, "Office"), Triple("break", 12L, "Office"), Triple("out", 34L, ""), Triple("out", 2000L, "")).forEachIndexed { i, (state, ago, place) -> put("person", people[i].first, "name" to people[i].second, "state" to state, "since" to now - ago * min, "place" to place, "canChat" to (i > 0)) }
        put("person", "ines", "name" to "Ines Roy", "canChat" to false); put("person", "teams:guest", "name" to "Paul Guest", "canChat" to true)
        put("jira", "SHOP", "name" to "Shop", "types" to JSONArray(types.map { o("id" to it.first, "name" to it.second) })); put("jira", "OPS", "name" to "Operations", "types" to JSONArray(listOf(o("id" to "12", "name" to "Task"))))
        put("card", "c1", "title" to "Checkout total is wrong with two coupons", "why" to "Omar asked you a question 2 hours ago.", "issueKey" to "SHOP-214", "personId" to "omar", "reply" to "The bigger discount should win, and free shipping stays on top of it.")
        put("card", "c2", "title" to "Gift cards at checkout", "why" to "In review for 3 days. Nobody has looked yet.", "issueKey" to "SHOP-198", "personId" to "omar")
        put("card", "c3", "title" to "Search is slow on phones", "why" to "Maya waits for your review.", "issueKey" to "SHOP-207", "personId" to "maya"); put("card", "c4", "title" to "Export orders to CSV", "why" to "Nobody has it yet.", "issueKey" to "SHOP-221", "personId" to "lina")
        listOf(Triple("maya", "moved SHOP-207 to Review", 12L), Triple("omar", "commented on SHOP-214", 44L), Triple("lina", "created SHOP-221", 79L), Triple("omar", "moved SHOP-203 to Blocked", 1500L), Triple("maya", "merged #405", 1620L), Triple("lina", "commented on SHOP-198", 1800L)).forEachIndexed { i, (who, text, ago) -> val key = Regex("SHOP-\\d+").find(text)?.value; put("activity", "a$i", "issueKey" to key, "title" to when (key) { "SHOP-207" -> "Search is slow on phones"; "SHOP-214" -> "Which coupon should win?"; "SHOP-221" -> "Export orders to CSV"; "SHOP-203" -> "Emails arrive twice"; "SHOP-198" -> "Gift cards at checkout"; else -> "Faster product pages" }, "personId" to who, "who" to people.first { it.first == who }.second, "text" to text, "at" to now - ago * min) }
        fun issue(n: Int, title: String, kind: String, state: Int, who: String?, due: Any? = null, priority: String = "Medium") = put("issue", "SHOP-$n", "title" to title, "type" to kind.replaceFirstChar(Char::uppercase), "typeKind" to kind, "status" to moves[state].second, "statusKind" to moves[state].third, "personId" to who, "priority" to priority, "due" to due, "updated" to now - n * min, "project" to "SHOP")
        issue(214, "Checkout total is wrong with two coupons", "bug", 1, "sam", today.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), "High"); issue(219, "Update the payment library", "task", 1, "sam"); issue(207, "Search is slow on phones", "story", 2, "maya"); issue(203, "Emails arrive twice", "bug", 3, "omar", at(-2, 0, 0)); issue(198, "Gift cards at checkout", "story", 2, "omar")
        issue(221, "Export orders to CSV", "story", 0, null); issue(188, "Show the delivery day in the cart", "story", 0, "karim", today.plusDays(3).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()); issue(190, "Clean up old images", "task", 0, "nour"); issue(171, "Faster product pages", "task", 4, "maya")
        put("issueText", "SHOP-214", "text" to "With SAVE10 and FREESHIP together, the total goes up instead of down. It happens on the web shop:\n\n[image: Checkout]\n\nAnd in the app.\n\n[image]", "moves" to moveList(), "pictures" to JSONArray(listOf(o("ref" to "pic1", "name" to "Checkout", "w" to 320, "h" to 205), o("ref" to "pic2", "name" to "In the app", "w" to 220, "h" to 220))))
        put("issueText", "SHOP-219", "text" to "## Why\n\nThe old version stops working in March.\n\n## What\n\n- Read the [upgrade notes](https://example.com/notes)\n- Change `charge()` to the new call\n- [x] Ask Karim about refunds\n- [ ] Try it on staging\n\n```python\nclient = Payments(key)\nclient.charge(order.total, order.currency, retry=3, idempotency_key=order.id)\n```\n\n> Refunds keep the old id.\n\n| Case | Before | After |\n|---|---|---|\n| Refund | 200 | 201 |", "moves" to moveList(), "pictures" to JSONArray())
        put("comment", "SHOP-214/1", "issueKey" to "SHOP-214", "personId" to "lina", "who" to "Lina Berg", "at" to now - 26 * hour, "text" to "It started after the last release."); put("comment", "SHOP-214/2", "issueKey" to "SHOP-214", "personId" to "omar", "who" to "Omar Haddad", "at" to now - 2 * hour, "text" to "@Sam which coupon should win when both can be used?")
        put("project", "backend", "name" to "shop_backend", "branch" to "dev", "state" to "running", "since" to now - 72 * min, "canRun" to true); put("project", "web", "name" to "shop_web", "branch" to "gift-cards", "state" to "running", "since" to now - 24 * min, "canRun" to true); put("project", "modules", "name" to "shop_modules", "branch" to "main", "state" to "stopped", "canRun" to true); put("project", "demo", "name" to "demo_shop", "branch" to "dev", "state" to "failed", "since" to now - 36 * min, "canRun" to true)
        fun talk(id: String, title: String, p: String, state: String, status: String, ago: Long) = put("thread", id, "projectId" to p, "project" to if (p == "web") "shop_web" else "shop_backend", "branch" to if (p == "web") "gift-cards" else "dev", "title" to title, "state" to state, "status" to status, "since" to now - 134_000, "updated" to now - ago, "mode" to if (id == "t6") "readonly" else "auto", "model" to if (id == "t5") "claude:claude-sonnet-5-6" else "claude:claude-opus-5-6")
        talk("t1", "Fix the coupon order", "backend", "working", "Running the tests, 41 of 63 passed", 1000); talk("t2", "Gift card page", "web", "asks", "Asks you a question", 60_000); talk("t7", "Update the packages", "web", "asks", "Claude wants to run a command. Answer it in Crew on your PC.", 120_000); put("turn", "t7/0", "threadId" to "t7", "n" to 0, "by" to "me", "text" to "Update the packages", "at" to now - 130_000, "done" to true); talk("t3", "Why are emails sent twice?", "backend", "done", "Two workers read the same queue.", 53 * min); talk("t4", "Make search faster on phones", "web", "done", "Done. 3 commits on search-speed.", day); talk("t5", "Clean up old settings", "backend", "done", "Done. 1 commit on dev.", 4 * day); talk("t6", "What does the export do?", "backend", "failed", "It stopped with an error", 5 * day)
        put("turn", "t1/1", "threadId" to "t1", "n" to 1, "by" to "me", "text" to "SHOP-214: the total goes up with two coupons. Find out why and fix it.", "at" to now - 134_000, "done" to true)
        put("turn", "t1/2", "threadId" to "t1", "n" to 2, "by" to "claude", "text" to "Free shipping was added before the discount, so 10% was taken from the wrong amount. I put the discount first and wrote a test for both orders.", "at" to now - 134_000, "steps" to JSONArray(listOf("Read 4 files", "Searched for apply_coupon")), "seconds" to 134, "done" to false, "changes" to JSONArray(listOf(o("id" to "ch1", "title" to "Apply discounts before shipping", "files" to 2, "added" to 18, "removed" to 6, "undone" to false))))
        put("turn", "t2/1", "threadId" to "t2", "n" to 1, "by" to "me", "text" to "Add a page where people can check what is left on a gift card", "at" to now - 110_000, "done" to true)
        put("turn", "t2/4", "threadId" to "t2", "n" to 4, "by" to "claude", "text" to "The page is ready to build. I need one answer first.\n\nShould people need to sign in to see the balance?", "at" to now - 100_000, "steps" to JSONArray(listOf("Read 6 files")), "seconds" to 48, "done" to false, "ask" to o("id" to "q1", "text" to "Should people need to sign in to see the balance?", "answered" to false, "options" to JSONArray(listOf(o("id" to "a", "title" to "No, only the card number", "why" to "Quick, and works for gifts"), o("id" to "b", "title" to "Yes, sign in first", "why" to "Safer, but one more step")))))
        put("turn", "t3/1", "threadId" to "t3", "n" to 1, "by" to "me", "text" to "Why are emails sent twice?", "at" to now - 55 * min, "done" to true); put("turn", "t3/2", "threadId" to "t3", "n" to 2, "by" to "claude", "text" to "Two workers read the same queue, and nothing marks a message as taken.\n\n- `worker.py` starts twice on the server\n- the queue has no lock\n\nOne worker for each queue is enough. **SHOP-203** is about the same thing.", "at" to now - 54 * min, "steps" to JSONArray(listOf("Read 9 files", "Looked at the server's settings")), "seconds" to 71, "done" to true)
        put("turn", "t6/1", "threadId" to "t6", "n" to 1, "by" to "me", "text" to "What does the export do?", "at" to now - 5 * day, "done" to true); put("turn", "t6/2", "threadId" to "t6", "n" to 2, "by" to "claude", "text" to "", "at" to now - 5 * day, "error" to "Claude is busy. Try again later.", "done" to true)
        talk("t8", "Login page designs", "web", "done", "Done. 1 commit on gift-cards.", 20 * min); put("turn", "t8/1", "threadId" to "t8", "n" to 1, "by" to "me", "text" to "Give 5 designs for the login page", "at" to now - 25 * min, "done" to true)
        put("turn", "t8/2", "threadId" to "t8", "n" to 2, "by" to "claude", "text" to "I made the login designs in tests/, next to your existing ones:\n\n- `tests/login-split.figcraft`\n- [the glass one](tests/login-glass-dark.figcraft)\n- tests/login-mobile.figcraft\n\nThe page is `src/pages/login.tsx:12`, it calls `src/api.ts:142`. What isn't one stays text: `npm run dev`, `tests/nothing.py`. See [the notes](https://example.com/notes) and `config/settings.local`.", "at" to now - 24 * min, "steps" to JSONArray(listOf("Read 4 files")), "seconds" to 74, "done" to true, "files" to JSONArray(listOf(doc("f-pdf", "made"), doc("f-word", "made"), doc("f-xlsx", "made"), doc("f-split", "made", "tests/login-split.figcraft"), doc("f-glass", "made", "tests/login-glass-dark.figcraft"), doc("f-mobile", "made", "tests/login-mobile.figcraft"), doc("f-shot", "made"), doc("f-gone", "made"), doc("f-zip", "made"), doc("f-empty", "made"), doc("f-csv", "made"), doc("f-tsx", "changed", "src/pages/login.tsx:12"), doc("f-readme", "changed"), doc("f-api", "named", "src/api.ts:142"), doc("f-env", "named", "config/settings.local"))))
        fun pr(n: Int, title: String, from: String, who: String, a: Int, r: Int, vararg more: Pair<String, Any?>) = put("pr", "demo/shop_backend#$n", "repo" to "demo/shop_backend", "number" to n, "title" to title, "from" to from, "into" to "dev", "personId" to who, "who" to people.first { it.first == who }.second, "head" to "9f2c11a0".repeat(5), "draft" to false, "state" to "open", "checks" to "passed", "conflicts" to false, "reviews" to JSONArray(), "added" to a, "removed" to r, "updated" to now - (420 - n) * hour, "forMe" to false, "mine" to (who == "sam"), "merges" to JSONArray(listOf("squash", "merge", "rebase"))).also { more.forEach { (k, v) -> records["pr" to "demo/shop_backend#$n"]!!.put(k, v) } }
        pr(412, "Apply discounts before shipping", "coupon-order", "sam", 18, 6, "reviews" to JSONArray(listOf(o("who" to "Maya Stone", "state" to "approved"))), "checks" to "passed"); pr(409, "Search answers in 200 ms", "search-speed", "maya", 214, 88, "forMe" to true); pr(407, "Gift card page", "gift-cards", "lina", 530, 12, "draft" to true); pr(401, "One worker per queue", "email-queue", "omar", 42, 19, "conflicts" to true); pr(398, "Export orders to CSV", "csv-export", "lina", 167, 3, "checks" to "failed"); pr(405, "Faster product pages", "product-speed", "maya", 90, 41, "state" to "merged")
        put("prText", "demo/shop_backend#412", "summary" to "The discount is now taken from the price of the items, and shipping is added after. Orders with one coupon don't change. Low risk: one function, with tests for both orders.", "files" to JSONArray(listOf(file("f:a", "totals.py", "shop/checkout", 9, 6), file("f:b", "test_totals.py", "tests/checkout", 9, 0), file("f:cut", "CHANGELOG.md", "", 1, 1), file("f:env", ".env", "", 1, 0))))
        fun chat(id: String, name: String, group: Boolean, ids: List<String>, last: String, who: String, ago: Long, unread: Boolean = false) = put("chat", id, "name" to name, "group" to group, "personIds" to JSONArray(listOf("sam") + ids), "last" to last, "lastWho" to who, "at" to now - ago, "unread" to unread)
        chat("omar", "Omar Haddad", false, listOf("omar"), "Which coupon should win?", "Omar Haddad", 3 * min, true); chat("team", "Shop team", true, listOf("maya", "lina", "omar"), "The build is green again", "Maya Stone", 20 * min, true); chat("maya", "Maya Stone", false, listOf("maya"), "I'll look after the meeting", "Sam Lee", 37 * min); chat("lina", "Lina Berg", false, listOf("lina"), "Sent a picture", "Lina Berg", 72 * min); chat("rel", "Release 4.2", true, listOf("lina", "maya"), "Notes are in the file", "Lina Berg", 25 * hour); chat("yara", "Yara Cole", false, listOf("yara"), "Thanks!", "Yara Cole", 27 * hour); chat("sup", "Support", true, listOf("omar", "nour"), "Fixed for that customer", "Omar Haddad", 4 * day)
        fun msg(c: String, n: Int, who: String, text: String, ago: Long, vararg more: Pair<String, Any?>) { put("message", "$c/$n", "chatId" to c, "personId" to who, "who" to people.first { it.first == who }.second, "mine" to (who == "sam"), "at" to now - ago, "text" to text); more.forEach { (k, v) -> records["message" to "$c/$n"]!!.put(k, v) } }
        msg("omar", 1, "omar", "Morning! A customer sent this from checkout.", 10 * min, "pictures" to JSONArray(listOf(o("ref" to "pic1", "name" to "Checkout", "w" to 320, "h" to 205)))); msg("omar", 2, "sam", "I see it. The discount is taken after shipping.", 6 * min); msg("omar", 3, "omar", "Which coupon should win when both can be used?", 3 * min, "issueKeys" to JSONArray(listOf("SHOP-214")))
        repeat(40) { i -> val who = listOf("maya", "omar", "sam", "lina")[i % 4]; msg("team", i, who, listOf("The build is green again", "I'll take the cart test.", "Release notes are ready.", "Can somebody look at #409?")[i % 4], (20 + (39 - i) * 25) * min) }; msg("maya", 1, "maya", "Can you review the search change?", 50 * min); msg("maya", 2, "sam", "I'll look after the meeting", 37 * min); msg("rel", 1, "lina", "Notes are in the file", 25 * hour, "files" to JSONArray(listOf(o("name" to "Release 4.2 notes.docx"))))
        fun meet(id: String, title: String, from: Long, long: Long, by: String, answer: String, vararg more: Pair<String, Any?>) = put("meeting", id, "title" to title, "from" to from, "to" to from + long * min, "allDay" to false, "by" to by, "people" to 4, "place" to "Teams meeting", "join" to "https://teams.microsoft.com/l/meetup-join/19%3ameeting_made_up", "answer" to answer).also { more.forEach { (k, v) -> records["meeting" to id]!!.put(k, v) } }
        meet("m1", "Daily standup", at(0, 9, 0), 30, "Shop team", "accepted"); meet("m2", "Release planning", now + 12 * min, 45, "Maya Stone", "accepted"); meet("m3", "Design review", at(0, 14, 0), 60, "Lina Berg", "accepted"); meet("m4", "Interview", at(0, 14, 30), 60, "Yara Cole", "none", "people" to 3, "text" to "Second round with a backend developer. Notes from the first round are in the file."); meet("m5", "One to one with Omar", at(0, 15, 45), 45, "", "organizer")
        meet("m6", "Daily standup", at(1, 9, 0), 30, "Shop team", "accepted"); meet("m7", "Budget", at(1, 11, 0), 60, "Yara Cole", "none", "cancelled" to true); meet("m8", "Retro", at(-1, 13, 0), 60, "Maya Stone", "accepted"); meet("m9", "Release day", at(3, 0, 0), 1440, "Maya Stone", "accepted", "allDay" to true)
        issue(230, "Everything a ticket can hold", "bug", 1, "sam"); put("issueText", "SHOP-230", "text" to EVERYTHING, "moves" to moveList(), "pictures" to JSONArray(listOf(o("ref" to "pic1", "name" to "Checkout", "w" to 320, "h" to 205), o("ref" to "pic2", "name" to "In the app", "w" to 220, "h" to 220), o("ref" to "pic3", "name" to "", "w" to 320, "h" to 205))))
        put("comment", "SHOP-230/1", "issueKey" to "SHOP-230", "personId" to "omar", "who" to "Omar Haddad", "at" to now - hour, "text" to "**Tried it**: :white_check_mark: on *.py files\nsecond line\n\n:::panel warning\nNot on Safari\n:::\n\n- [x] web\n- [ ] app\n\n[file: log.txt]")
        put("card", "c5", "title" to "Everything a ticket can hold", "why" to ":::crew callout tone=\"warn\"\nOmar **asked** you `twice` :question:\n:::", "issueKey" to "SHOP-230", "personId" to "omar")
        pr(404, "Send emails once", "email-lock", "omar", 31, 8, "reviews" to JSONArray(listOf(o("who" to "Sam Lee", "state" to "changes")))); pr(362, "Old payment page", "old-payment", "lina", 96, 410, "hidden" to true); pr(340, "Try a new cart", "cart-test", "omar", 1208, 77, "hidden" to true, "draft" to true); seedViews(); seedLong()
        // Things a newer or a broken PC could send.
        records["hologram" to "x"] = o("shine" to 3); records["issue" to "SHOP-1"] = o("statusKind" to 7, "due" to "soon", "title" to JSONObject.NULL, "status" to "Odd"); records["turn" to "t9/x"] = o("steps" to "none", "changes" to 5)
    }
}

private val EVERYTHING = """## What it is about

The **total** goes _up_ with two coupons, ++always++ on the ~~web~~ shop. @Omar Haddad saw it in SHOP-207 first, see [the notes](https://example.com/notes_(1)) and https://demo.example/browse/SHOP-198 for more :warning:. Run `cart.recount()` after it.

:::crew callout tone="warn" title="Read first"
The old total stays in the **receipt**.

Nothing to move.
:::

:::crew callout tone="decision"
The bigger coupon wins.
:::

:::crew parts
- Cart — keeps the items
- Checkout — works out the total, with [image: Checkout] beside it
:::

:::crew steps
1. Take the discount — from the items, not from the shipping
2. Add the shipping
:::

:::crew checklist title="Done when"

- [x] Both orders give one total
- [ ] A test covers it, with a longer line that has to go on under its own beginning
:::

:::crew scope
in: The web shop
in: The app
out: Old receipts
:::

:::crew files
shop_backend: shop/checkout/totals.py - the sum
tests/checkout/test_totals.py
:::

:::crew api
GET /api/cart/{id} - with its total
POST /api/cart/{id}/coupon
DELETE /api/cart/{id}/coupon/{code}
:::

:::crew repro env="staging, Chrome"
1. Put two things in the cart
2. Use SAVE10, then FREESHIP
expected: 108.00
actual: 118.00
:::

:::crew compare left="Today" right="After it"
left: shipping first
right: discount first
right: one rule for all
:::

:::crew links
SHOP-207 - the same cart
SHOP-198 — waits for this
:::

:::crew timeline
Monday: fix it
:::

Where it happens

- Web
  - Safari
    1. new
    2. old
  - Chrome, `v140` and later
- App[image: In the app]
- Till

1. One
2. Two

- [ ] Open one
- [x] Done one

| **Case** | Before | After | Seen by |
| --- | --- | --- | --- |
| Two coupons | 118.00 | **108.00** | @Omar Haddad on the staging shop, twice |
| A \| B | `x` | - one - two | |

:::panel info
An info panel with a list:

- first
- second
:::

:::panel success
It works
:::

:::panel error
It broke
:::

:::panel note
A note
:::

:::expand How it was before
Hidden words with

:::panel warning
a panel in it
:::

[image: Checkout]
:::

> Said by a customer
>
> - twice

```python
def total(order):
    return items(order) - discount(order) + shipping(order)  # one long line
```

[file: plan.pdf]
[file: numbers.xlsx]

[image]

[image: gone.png]

---

​Last words.￼"""

private val TSX = """import { useState } from "react"
import { signIn } from "../api"

export function Login() {
  const [mail, setMail] = useState("")
  const [error, setError] = useState()

  // Says what went wrong under the field
  async function send() {
    const answer = await signIn(mail)
    if (!answer.ok) setError(answer.why)
  }

  return (
    <form onSubmit={send}>
      <h1>Sign in</h1>
      <Mail value={mail} set={setMail} label="The address you signed up with, the one from your team" />
      {error && <Problem text={error} />}
      <Button>Continue</Button>
    </form>
  )
}
"""
