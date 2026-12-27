package com.arafeh.crew

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The records of docs/phone-protocol.md in Crew. They come from another machine: whatever is missing, broken or too long
 * becomes an empty value here, and a record without the fields it can't do without is left out.
 */
class Envelope(val t: String, val k: String, val d: JSONObject) {
    fun text(): String = JSONObject().put("v", VERSION).put("t", t).put("k", k).put("d", d).toString()

    companion object {
        const val VERSION = 1
        fun parse(text: String): Envelope? = try {
            val o = JSONObject(text); val d = o.optJSONObject("d"); val t = o.str("t", 40); val k = o.str("k", 500)
            if (o.optInt("v") != VERSION || d == null || t.isEmpty() || k.isEmpty()) null else Envelope(t, k, d)
        } catch (_: JSONException) { null } catch (_: StackOverflowError) { null }
    }
}

data class Pc(val id: String, val name: String, val version: String, val since: Long, val seenAt: Long, val on: Boolean)
data class Clock(val state: String, val since: Long, val place: String)
data class Me(val personId: String, val name: String, val email: String, val places: List<String>, val place: String, val clock: Clock, val clockReady: Boolean,
    /** What Claude can be asked with, and what a new chat uses when the phone names nothing. */
    val models: List<Choice> = emptyList(), val model: String = "", val mode: String = "")
/** [state] is "" when the PC doesn't know it. */
data class Person(val id: String, val name: String, val state: String, val since: Long, val place: String, val canChat: Boolean) {
    /** The first name, as the lists show people. */
    val short get() = name.substringBefore(' ')
    /** Somebody who is only in Teams: no issue can be theirs. */
    val outside get() = id.startsWith("teams:")
}
data class Choice(val id: String, val name: String)
data class Jira(val key: String, val name: String, val types: List<Choice>)
data class Card(val id: String, val title: String, val why: String, val issueKey: String, val personId: String, val reply: String)
data class Activity(val id: String, val issueKey: String, val title: String, val personId: String, val who: String, val text: String, val at: Long)
data class Issue(val key: String, val title: String, val type: String, val typeKind: String, val status: String, val statusKind: String, val personId: String,
    val priority: String, val due: Long, val updated: Long, val project: String)
data class Move(val id: String, val name: String, val to: String, val kind: String)
data class Pic(val ref: String, val name: String, val w: Int, val h: Int)
data class IssueText(val key: String, val text: String, val moves: List<Move>, val pictures: List<Pic>)
data class Comment(val id: String, val issueKey: String, val personId: String, val who: String, val at: Long, val text: String, val pictures: List<Pic>)
class Picture(val ref: String, val mime: String, val w: Int, val h: Int, val data: String)
data class Draft(val id: String, val title: String, val text: String, val type: String, val project: String, val personId: String, val priority: String)
data class Project(val id: String, val name: String, val branch: String, val state: String, val since: Long, val error: String, val canRun: Boolean)
data class Output(val id: String, val lines: List<String>, val at: Long)
data class Talk(val id: String, val projectId: String, val project: String, val branch: String, val title: String, val state: String, val status: String,
    val since: Long, val updated: Long, val mode: String, val model: String) { val busy get() = state == "working" || state == "asks" }
data class Changed(val ref: String, val name: String, val folder: String, val added: Int, val removed: Int)
data class Change(val id: String, val title: String, val files: Int, val list: List<Changed>, val added: Int, val removed: Int, val undone: Boolean)
data class Option(val id: String, val title: String, val why: String)
data class Question(val id: String, val text: String, val options: List<Option>, val answered: Boolean, val answer: String)
data class Turn(val id: String, val threadId: String, val n: Int, val mine: Boolean, val text: String, val at: Long, val steps: List<String>, val seconds: Int,
    val changes: List<Change>, val ask: Question?, val done: Boolean, val error: String)
data class Review(val who: String, val state: String)
data class Pull(val key: String, val repo: String, val number: Int, val title: String, val from: String, val into: String, val personId: String, val who: String,
    val draft: Boolean, val state: String, val checks: String, val conflicts: Boolean, val reviews: List<Review>, val added: Int, val removed: Int, val updated: Long,
    val forMe: Boolean, val mine: Boolean, val merges: List<String>, val head: String)
data class PullText(val key: String, val summary: String, val files: List<Changed>)
data class Line(val kind: Char, val old: Int, val new: Int, val text: String)
data class Hunk(val head: String, val lines: List<Line>)
data class Diff(val ref: String, val name: String, val hunks: List<Hunk>, val cut: Boolean)
data class Chat(val id: String, val name: String, val group: Boolean, val personIds: List<String>, val last: String, val lastWho: String, val at: Long, val unread: Boolean)
data class Message(val id: String, val chatId: String, val personId: String, val who: String, val mine: Boolean, val at: Long, val text: String,
    val pictures: List<Pic>, val files: List<String>, val issueKeys: List<String>, val requestId: String)
data class Meeting(val id: String, val title: String, val from: Long, val to: Long, val allDay: Boolean, val by: String, val people: Int, val place: String,
    val text: String, val join: String, val answer: String, val cancelled: Boolean)
data class Result(val id: String, val state: String, val text: String, val at: Long, val ref: String)

/** Makes the record of an envelope; null when it is of a type this version doesn't know, or can't be used. */
fun Envelope.record(): Any? = try { read(t, k, d) } catch (_: RuntimeException) { null } catch (_: JSONException) { null }

private fun read(t: String, k: String, d: JSONObject): Any? = when (t) {
    "pc" -> Pc(k, d.str("name", 100), d.str("version", 40), d.time("since"), d.time("seenAt"), d.optBoolean("on", true))
    "me" -> Me(d.str("personId"), d.str("name", 100), d.str("email", 200), d.strings("places", 20, 100), d.str("place", 100),
        d.optJSONObject("clock").let { Clock(it.str("state", 10).ifEmpty { "out" }, it.time("since"), it.str("place", 100)) }, d.optBoolean("clockReady", true),
        d.objects("models", 100).map { Choice(it.str("id"), it.str("name", 100)) }.filter { it.id.isNotEmpty() }, d.str("model"), d.str("mode", 40))
    "person" -> Person(k, d.str("name", 100).ifEmpty { "?" }, d.str("state", 10).takeIf { it == "in" || it == "break" || it.isEmpty() } ?: "out", d.time("since"), d.str("place", 100), d.optBoolean("canChat"))
    "jira" -> Jira(k, d.str("name", 100).ifEmpty { k }, d.objects("types", 50).map { Choice(it.str("id"), it.str("name", 60)) }.filter { it.name.isNotEmpty() })
    "card" -> Card(k, d.str("title", 300), d.str("why", 600), d.str("issueKey", 60), d.str("personId"), d.str("reply", 8000))
    "activity" -> Activity(k, d.str("issueKey", 60), d.str("title", 300), d.str("personId"), d.str("who", 100), d.str("text", 600), d.time("at"))
    "issue" -> Issue(k, d.str("title", 400).ifEmpty { k }, d.str("type", 60), d.str("typeKind", 10), d.str("status", 60), d.str("statusKind", 10), d.str("personId"),
        d.str("priority", 40), d.day("due"), d.time("updated"), d.str("project", 60).ifEmpty { k.substringBeforeLast('-') })
    "issueText" -> IssueText(k, d.str("text", LONG), d.objects("moves", 60).map { Move(it.str("id"), it.str("name", 80), it.str("to", 80), it.str("kind", 10)) }.filter { it.id.isNotEmpty() }, d.pictures())
    "comment" -> Comment(k, d.str("issueKey", 60).ifEmpty { k.substringBeforeLast('/') }, d.str("personId"), d.str("who", 100), d.time("at"), d.str("text", LONG), d.pictures())
    "picture" -> Picture(k, d.str("mime", 60), d.optInt("w"), d.optInt("h"), d.str("data", Int.MAX_VALUE))
    "draft" -> Draft(k, d.str("title", 400), d.str("text", LONG), d.str("type", 60), d.str("project", 60), d.str("personId"), d.str("priority", 40))
    "project" -> Project(k, d.str("name", 100).ifEmpty { k }, d.str("branch", 200), d.str("state", 10), d.time("since"), d.str("error", 600), d.optBoolean("canRun", true))
    "output" -> Output(k, d.strings("lines", 400, 4000, keepEmpty = true), d.time("at"))
    "thread" -> Talk(k, d.str("projectId"), d.str("project", 100), d.str("branch", 200), d.str("title", 300).ifEmpty { "Chat" }, d.str("state", 10), d.str("status", 300),
        d.time("since"), d.time("updated"), d.str("mode", 40), d.str("model"))
    "turn" -> Turn(k, d.str("threadId").ifEmpty { k.substringBeforeLast('/') }, if (d.has("n")) d.optInt("n") else k.substringAfterLast('/').toIntOrNull() ?: 0, d.str("by", 10) == "me", d.str("text", LONG),
        d.time("at"), d.steps(), d.optInt("seconds"), d.objects("changes", 100).map(::change).filter { it.id.isNotEmpty() }, d.optJSONObject("ask")?.let(::question), d.optBoolean("done", true), d.str("error", 1000))
    "pr" -> Pull(k, d.str("repo", 200).ifEmpty { k.substringBeforeLast('#') }, if (d.has("number")) d.optInt("number") else k.substringAfterLast('#').toIntOrNull() ?: 0, d.str("title", 400), d.str("from", 200), d.str("into", 200),
        d.str("personId"), d.str("who", 100), d.optBoolean("draft"), d.str("state", 10), d.str("checks", 10), d.optBoolean("conflicts"),
        d.objects("reviews", 30).map { Review(it.str("who", 100), it.str("state", 40).lowercase()) }, d.optInt("added"), d.optInt("removed"), d.time("updated"), d.optBoolean("forMe"), d.optBoolean("mine"),
        d.strings("merges", 5, 20), d.str("head", 100))
    "prText" -> PullText(k, d.str("summary", LONG), d.objects("files", 500).map(::changed).filter { it.ref.isNotEmpty() })
    "diff" -> Diff(k, d.str("name", 400), d.objects("hunks", 500).map { h -> Hunk(h.str("head", 400), h.optJSONArray("lines").list(5000) { a, i -> a.optJSONArray(i)?.let(::line) }) }, d.optBoolean("cut"))
    "chat" -> Chat(k, d.str("name", 200), d.optBoolean("group"), d.strings("personIds", 200, 200), d.str("last", 500), d.str("lastWho", 200), d.time("at"), d.opt("unread").let { it == true || it is Number && it.toInt() > 0 })
    "message" -> Message(k, d.str("chatId").ifEmpty { k.substringBeforeLast('/') }, d.str("personId"), d.str("who", 100), d.optBoolean("mine"), d.time("at"), d.str("text", LONG),
        d.pictures(), d.optJSONArray("files").list(20) { a, i -> (a.optJSONObject(i)?.str("name", 200) ?: a.optString(i).take(200)).ifEmpty { null } }, d.strings("issueKeys", 10, 60), d.str("requestId"))
    "meeting" -> Meeting(k, d.str("title", 300).ifEmpty { "Meeting" }, d.time("from"), d.time("to").coerceAtLeast(d.time("from")), d.optBoolean("allDay"), d.str("by", 100),
        d.opt("people").let { (it as? JSONArray)?.length() ?: (it as? Number)?.toInt() ?: 0 }, d.str("place", 200), d.str("text", LONG), d.str("join", 2000), d.str("answer", 12).ifEmpty { "none" }, d.optBoolean("cancelled"))
    "result" -> Result(k, d.str("state", 10), d.str("text", 600), d.time("at"), d.str("ref"))
    else -> null
}

private const val LONG = 60_000

private fun changed(o: JSONObject) = Changed(o.str("ref", 500), o.str("name", 300), o.str("folder", 500), o.optInt("added"), o.optInt("removed"))
private fun change(o: JSONObject): Change {
    val list = o.objects("files", 200).map(::changed).filter { it.ref.isNotEmpty() }
    return Change(o.str("id"), o.str("title", 300), if (list.isEmpty()) o.optInt("files") else list.size, list, o.optInt("added"), o.optInt("removed"), o.optBoolean("undone"))
}
private fun question(o: JSONObject): Question? {
    val said = o.opt("answered"); val answer = if (said is String) o.str("answered", 1000) else ""
    return Question(o.str("id"), o.str("text", 4000), o.objects("options", 20).map { Option(it.str("id"), it.str("title", 300), it.str("why", 600)) }.filter { it.title.isNotEmpty() },
        said == true || answer.isNotEmpty(), answer).takeIf { it.id.isNotEmpty() }
}
private fun line(a: JSONArray): Line = Line(a.optString(0).firstOrNull()?.takeIf { it == '+' || it == '-' } ?: ' ', a.optInt(1), a.optInt(2), if (a.isNull(3)) "" else a.optString(3).take(2000))

/** A step is its text; one that is an object says it in `text`. */
private fun JSONObject.steps() = optJSONArray("steps").list(200) { a, i -> (a.optJSONObject(i)?.str("text", 300) ?: if (a.isNull(i)) "" else a.optString(i).take(300)).ifEmpty { null } }
private fun JSONObject.pictures() = optJSONArray("pictures").list(30) { a, i ->
    a.optJSONObject(i)?.let { Pic(it.str("ref", 500), it.str("name", 200), it.optInt("w"), it.optInt("h")) } ?: Pic(if (a.isNull(i)) "" else a.optString(i).take(500), "", 0, 0)
}.filter { it.ref.isNotEmpty() }

/** The text of a field, "" when it isn't there; numbers count as text. Never longer than [max]. */
internal fun JSONObject?.str(name: String, max: Int = 300): String = when (val v = this?.opt(name)) { is String -> v.take(max); is Number -> v.toString(); else -> "" }
internal fun JSONObject?.time(name: String): Long = this?.optLong(name)?.takeIf { it in 0..32_503_680_000_000 } ?: 0
/** A day: milliseconds, or "2026-12-30" as Jira writes it. */
private fun JSONObject.day(name: String): Long = (opt(name) as? String)?.let { s -> try { LocalDate.parse(s.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() } catch (_: Exception) { null } } ?: time(name)
private fun JSONObject.strings(name: String, most: Int, max: Int, keepEmpty: Boolean = false) = optJSONArray(name).list(most) { a, i -> (if (a.isNull(i)) "" else a.optString(i).take(max)).takeIf { keepEmpty || it.isNotEmpty() } }
private fun JSONObject.objects(name: String, most: Int) = optJSONArray(name).list(most) { a, i -> a.optJSONObject(i) }
private fun <T : Any> JSONArray?.list(most: Int, read: (JSONArray, Int) -> T?): List<T> = if (this == null) emptyList() else (0 until minOf(length(), most)).mapNotNull { read(this, it) }

private val image = Regex("\\[image(?::\\s*([^\\]\\n]+))?]")
/** The text with its pictures where they belong: each part is words or pictures. What has no place comes last; a mark without its picture is left out. */
fun placed(text: String, pictures: List<Pic>): List<Pair<String, List<Pic>>> {
    val left = pictures.toMutableList(); val named = image.findAll(text).map { it.groupValues[1].trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    val out = ArrayList<Pair<String, List<Pic>>>(); var from = 0
    fun put(words: String, pics: List<Pic>) { val last = out.lastOrNull(); if (words.isBlank() && last != null) out[out.lastIndex] = last.first to last.second + pics else out += words.trim('\n') to pics }
    for (m in image.findAll(text)) {
        val name = m.groupValues[1].trim(); val p = left.find { if (name.isEmpty()) it.name.lowercase() !in named else it.name.equals(name, true) }
        if (p != null) left.remove(p)
        put(text.substring(from, m.range.first), listOfNotNull(p)); from = m.range.last + 1
    }
    put(text.substring(from), left); return out.filter { it.first.isNotBlank() || it.second.isNotEmpty() }
}
