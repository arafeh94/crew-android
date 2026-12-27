package com.arafeh.crew

import org.json.JSONObject

private const val MINUTE = 60_000L

/** What the phone can ask for (docs/phone-protocol.md, Requests), and how long the PC may take to begin with it. */
enum class Act(val word: String, val lasts: Long, val needsPc: Boolean = false, val quiet: Boolean = false) {
    Open("open", 2 * MINUTE, quiet = true), Refresh("refresh", 2 * MINUTE, quiet = true),
    CardDone("card.done", 60 * MINUTE),
    IssueComment("issue.comment", 60 * MINUTE), IssueMove("issue.move", 60 * MINUTE), IssueAssign("issue.assign", 60 * MINUTE),
    IssueDraft("issue.draft", 10 * MINUTE), IssueCreate("issue.create", 60 * MINUTE),
    AskSend("ask.send", 10 * MINUTE), AskAnswer("ask.answer", 60 * MINUTE), AskStop("ask.stop", 2 * MINUTE), AskUndo("ask.undo", 2 * MINUTE),
    Merge("pr.merge", MINUTE, needsPc = true), PullHide("pr.hide", 60 * MINUTE), PullClose("pr.close", MINUTE, needsPc = true), PullStop("pr.stop", MINUTE, needsPc = true), ProjectStart("project.start", MINUTE, needsPc = true), ProjectStop("project.stop", MINUTE, needsPc = true),
    ClockIn("clock.in", 30_000, needsPc = true), ClockBreak("clock.break", 30_000, needsPc = true), ClockBack("clock.back", 30_000, needsPc = true), ClockOut("clock.out", 30_000, needsPc = true),
    ChatSend("chat.send", 10 * MINUTE), ChatRead("chat.read", 60 * MINUTE, quiet = true),
    MeetingAnswer("meeting.answer", 60 * MINUTE);

    companion object { fun of(word: String) = entries.find { it.word == word } }
}

/** Where a request is. The first two can still become one of the others. */
enum class Step { Waiting, Working, Done, Failed, Late, Unsure;
    val open get() = this == Waiting || this == Working
    val bad get() = this == Failed || this == Late || this == Unsure
}

/**
 * One request as this phone keeps it. [args] is what the PC gets; [label] and [about] are only for this phone: what it is called in
 * the lists, and the record it is about ("issue|SHOP-214"). [show] is what the change looks like until the PC's own record comes.
 */
data class Request(val id: String, val act: Act, val args: JSONObject, val label: String, val about: String, val show: JSONObject, val madeAt: Long, val until: Long,
    val step: Step = Step.Waiting, val text: String = "", val endedAt: Long = 0, val ref: String = "", val seen: Boolean = false) {
    fun arg(name: String) = args.str(name, Int.MAX_VALUE)

    fun envelope(phoneId: String) = Envelope("request", id, JSONObject().put("do", act.word).put("args", args).put("phoneId", phoneId).put("madeAt", madeAt).put("until", until))

    /** After the PC's answer. An answer that came after the last word is ignored, but one after this phone gave up counts. */
    fun answered(r: Result, now: Long): Request {
        if (step == Step.Done || step == Step.Failed || step == Step.Unsure && r.state != "done" && r.state != "failed") return this
        val next = when (r.state) { "working" -> if (step == Step.Late) return this else Step.Working; "done" -> Step.Done; "late" -> Step.Late; "unsure" -> Step.Unsure; "failed" -> Step.Failed; else -> return this }
        return copy(step = next, text = r.text.ifEmpty { if (next == Step.Late) LATE else "" }, ref = r.ref, endedAt = if (next.open) 0 else now, seen = seen && !step.bad)
    }

    /** Given up here when the PC never answered: it refuses the request by itself after [until]. */
    fun expired(now: Long): Request? = when {
        step == Step.Waiting && now > until + GRACE -> copy(step = Step.Late, text = LATE, endedAt = now)
        step == Step.Working && now > until + LONGEST -> copy(step = Step.Unsure, text = "Your PC began, but didn't say how it ended.", endedAt = now)
        else -> null
    }

    /**
     * Whether the change is shown over the PC's record: until it failed, and once it is done until that record came again
     * ([received] is when it last did). Never for long, in case the record didn't change at all.
     */
    fun holds(received: Long, now: Long) = step.open || step == Step.Done && received <= madeAt && now - endedAt < SETTLE

    companion object {
        const val LATE = "Your PC didn't get to it in time."
        const val GRACE = 15_000L
        const val LONGEST = 30 * MINUTE
        const val SETTLE = MINUTE
    }
}

/** What to ask for; [Crew.send] turns it into a [Request]. */
class Wish(val act: Act, val label: String, val about: String = "", val args: JSONObject = JSONObject(), val show: JSONObject = JSONObject())

private fun args(vararg of: Pair<String, Any?>) = JSONObject().apply { of.forEach { (k, v) -> if (v != null && v != "") put(k, v) } }

/** Every request of the contract, with exactly its arguments. */
object Wishes {
    fun open(t: String, k: String, before: Long = 0, line: Int = 0, have: Long = 0) = Wish(Act.Open, "", "$t|$k", args("t" to t, "k" to k, "before" to before.takeIf { it > 0 }, "line" to line.takeIf { it > 0 }, "have" to have.takeIf { it > 0 }))
    fun board(v: View) = Views.id(v).let { Wish(Act.Open, "", "board|$it", args("t" to "board", "k" to it, "view" to Views.query(v))) }
    fun refresh() = Wish(Act.Refresh, "Refresh")
    fun cardDone(c: Card) = Wish(Act.CardDone, "Done: ${c.title}", "card|${c.id}", args("id" to c.id))
    fun comment(key: String, text: String) = Wish(Act.IssueComment, "Comment on $key", "issue|$key", args("key" to key, "text" to text))
    fun move(key: String, m: Move) = Wish(Act.IssueMove, "Move $key to ${m.to.ifEmpty { m.name }}", "issue|$key", args("key" to key, "move" to m.id), args("status" to m.to.ifEmpty { m.name }, "kind" to m.kind))
    fun assign(key: String, p: Person?) = Wish(Act.IssueAssign, if (p == null) "Unassign $key" else "Assign $key to ${p.short}", "issue|$key", args("key" to key, "personId" to p?.id))
    /** Words only: the picture goes with the issue itself. */
    fun draft(text: String) = Wish(Act.IssueDraft, "Draft an issue", "", args("text" to text))
    fun create(title: String, text: String, type: String, project: String, personId: String, priority: String, picture: String?) =
        Wish(Act.IssueCreate, "Create \"$title\"", "", args("title" to title, "text" to text, "type" to type, "project" to project, "personId" to personId, "priority" to priority, "picture" to picture))
    fun ask(threadId: String?, projectId: String, text: String, mode: String, model: String, picture: String?, file: String? = null) =
        Wish(Act.AskSend, if (threadId == null) "New chat with Claude" else "Ask Claude", threadId?.let { "thread|$it" } ?: "", args("threadId" to threadId, "projectId" to projectId, "text" to text, "mode" to mode, "model" to model, "picture" to picture, "file" to file))
    fun answer(threadId: String, askId: String, option: Option?, text: String) =
        Wish(Act.AskAnswer, "Answer Claude", "thread|$threadId", args("threadId" to threadId, "askId" to askId, "option" to option?.id, "text" to if (option == null) text else null), args("answer" to (option?.title ?: text)))
    fun stop(threadId: String) = Wish(Act.AskStop, "Stop Claude", "thread|$threadId", args("threadId" to threadId))
    fun undo(threadId: String, c: Change) = Wish(Act.AskUndo, "Undo \"${c.title}\"", "thread|$threadId", args("threadId" to threadId, "change" to c.id))
    fun merge(p: Pull, way: String, head: String) = Wish(Act.Merge, "Merge #${p.number}", "pr|${p.key}", args("key" to p.key, "way" to way, "head" to head))
    /** By one of the PC's own methods: its id, never what it does. The three of GitHub are also said the old way. */
    fun merge(p: Pull, m: Method, typed: Map<String, String>, head: String) = Wish(Act.Merge, "${m.name} #${p.number}", "pr|${p.key}", args("key" to p.key, "method" to m.id, "way" to m.id.takeIf { !m.command }, "inputs" to typed.takeIf { it.isNotEmpty() }?.let { JSONObject(it) }, "head" to head))
    fun hide(p: Pull, on: Boolean) = Wish(Act.PullHide, (if (on) "Hide" else "Show") + " #${p.number}", "pr|${p.key}", args("key" to p.key, "hidden" to on))
    fun close(p: Pull, head: String) = Wish(Act.PullClose, "Close #${p.number}", "pr|${p.key}", args("key" to p.key, "head" to head))
    fun stop(p: Pull, run: MergeRun) = Wish(Act.PullStop, "Stop ${run.name}", "pr|${p.key}", args("key" to p.key, "run" to run.id))
    fun run(p: Project, on: Boolean) = Wish(if (on) Act.ProjectStart else Act.ProjectStop, (if (on) "Start " else "Stop ") + p.name, "project|${p.id}", args("id" to p.id))
    fun clockIn(place: String) = Wish(Act.ClockIn, "Clock in", "me|me", args("place" to place))
    fun clockBreak() = Wish(Act.ClockBreak, "Take a break", "me|me")
    fun clockBack() = Wish(Act.ClockBack, "Back from the break", "me|me")
    fun clockOut() = Wish(Act.ClockOut, "Clock out", "me|me")
    fun say(chatId: String?, person: Person?, name: String, text: String, picture: String?) =
        Wish(Act.ChatSend, "Message to $name", chatId?.let { "chat|$it" } ?: "person|${person?.id}", args("chatId" to chatId, "personId" to if (chatId == null) person?.id else null, "text" to text, "picture" to picture))
    fun read(chatId: String) = Wish(Act.ChatRead, "Read", "chat|$chatId", args("chatId" to chatId))
    fun meeting(m: Meeting, answer: String) = Wish(Act.MeetingAnswer, (when (answer) { "accept" -> "Accept "; "maybe" -> "Maybe: "; else -> "Decline " }) + m.title, "meeting|${m.id}", args("id" to m.id, "answer" to answer))
}

/** The records with this phone's own changes over them. [received] says when the PC last sent a record. */
class Overlay(all: Collection<Request>, private val now: Long, private val received: (String) -> Long) {
    private val by = all.sortedBy { it.madeAt }.groupBy { it.about }
    private fun on(about: String) = by[about].orEmpty().filter { it.holds(received(about), now) }

    fun issue(i: Issue) = on("issue|${i.key}").fold(i) { at, r -> when (r.act) {
        Act.IssueMove -> at.copy(status = r.show.str("status"), statusKind = r.show.str("kind"))
        Act.IssueAssign -> at.copy(personId = r.arg("personId"))
        else -> at
    } }
    fun pull(p: Pull) = on("pr|${p.key}").fold(p) { at, r -> if (r.act == Act.PullHide) at.copy(hidden = r.args.optBoolean("hidden")) else at }
    fun card(c: Card) = c.takeIf { on("card|${c.id}").none { it.act == Act.CardDone } }
    fun me(m: Me) = on("me|me").fold(m) { at, r -> when (r.act) {
        Act.ClockIn -> at.copy(clock = Clock("in", r.madeAt, r.arg("place")))
        Act.ClockBack -> at.copy(clock = at.clock.copy(state = "in", since = r.madeAt))
        Act.ClockBreak -> at.copy(clock = at.clock.copy(state = "break", since = r.madeAt))
        Act.ClockOut -> at.copy(clock = at.clock.copy(state = "out", since = r.madeAt))
        else -> at
    } }
    fun meeting(m: Meeting) = on("meeting|${m.id}").fold(m) { at, r -> if (r.act == Act.MeetingAnswer) at.copy(answer = when (r.arg("answer")) { "accept" -> "accepted"; "maybe" -> "maybe"; else -> "declined" }) else at }
    /** Answered or read here. */
    fun chat(c: Chat) = on("chat|${c.id}").fold(c) { at, r -> when (r.act) {
        Act.ChatRead -> if (c.at <= r.madeAt) at.copy(unread = false) else at
        Act.ChatSend -> at.copy(last = Markdown.line(r.arg("text"), 500).ifEmpty { "Sent a picture" }, lastWho = ME, at = r.madeAt, unread = false)
        else -> at
    } }
    fun talk(t: Talk) = on("thread|${t.id}").fold(t) { at, r -> when (r.act) {
        Act.AskStop -> if (at.busy) at.copy(state = "done", status = "Stopped") else at
        Act.AskAnswer -> if (at.state == "asks") at.copy(state = "working", status = "") else at
        else -> at
    } }
    fun turn(t: Turn): Turn {
        val on = by["thread|${t.threadId}"].orEmpty().filter { it.holds(received("turn|${t.id}"), now) }
        val all = on.fold(t) { at, r -> when (r.act) {
            Act.AskUndo -> at.copy(changes = at.changes.map { if (it.id == r.arg("change")) it.copy(undone = true) else it })
            Act.AskAnswer -> if (at.ask?.id == r.arg("askId")) at.copy(ask = at.ask.copy(answered = true, answer = r.show.str("answer", 1000))) else at
            else -> at
        } }
        // The PC may say only that it was answered; what was answered here is known.
        val ask = all.ask; if (ask == null || !ask.answered || ask.answer.isNotEmpty()) return all
        val said = by["thread|${t.threadId}"].orEmpty().lastOrNull { it.act == Act.AskAnswer && it.step == Step.Done && it.arg("askId") == ask.id } ?: return all
        return all.copy(ask = ask.copy(answer = said.show.str("answer", 1000)))
    }
    /** The step a project or a merge is taking now; these two are never shown as done before the PC says so. */
    fun going(about: String) = by[about].orEmpty().lastOrNull { it.act.needsPc && it.holds(received(about), now) }

    companion object { const val ME = "\u0000me" }
}
