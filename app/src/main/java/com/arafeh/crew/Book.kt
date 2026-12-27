package com.arafeh.crew

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONException
import org.json.JSONObject

/** What this phone keeps: the PC's records as they came, the requests made here, and a few settings. Everything on screen comes from it. */
class Book(context: Context, name: String? = "crew.db") : SQLiteOpenHelper(context, name, null, 1) {
    init { setWriteAheadLoggingEnabled(true) }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE records (t TEXT NOT NULL, k TEXT NOT NULL, item TEXT NOT NULL, d TEXT NOT NULL, received INTEGER NOT NULL, round INTEGER NOT NULL, PRIMARY KEY (t, k))")
        db.execSQL("CREATE INDEX records_item ON records (item)")
        db.execSQL("CREATE TABLE arrived (n INTEGER PRIMARY KEY AUTOINCREMENT, item TEXT NOT NULL, d TEXT)")
        db.execSQL("CREATE TABLE requests (id TEXT PRIMARY KEY, act TEXT NOT NULL, args TEXT NOT NULL, label TEXT NOT NULL, about TEXT NOT NULL, show TEXT NOT NULL, made INTEGER NOT NULL, until INTEGER NOT NULL, step TEXT NOT NULL, said TEXT NOT NULL, ended INTEGER NOT NULL, ref TEXT NOT NULL, seen INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE settings (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    private fun <T> together(what: SQLiteDatabase.() -> T): T = writableDatabase.run {
        beginTransactionNonExclusive()
        try { what().also { setTransactionSuccessful() } } finally { endTransaction() }
    }
    private fun row(vararg of: Pair<String, Any?>) = ContentValues().apply { of.forEach { (k, v) -> when (v) { null -> putNull(k); is Long -> put(k, v); is Int -> put(k, v); else -> put(k, v.toString()) } } }

    // ---------------- arriving ----------------

    /** Puts changes aside as they came. Quick, because it runs on the main thread; [take] reads them. */
    fun arrive(changes: List<Pair<String, String?>>) = together { changes.forEach { (item, text) -> insert("arrived", null, row("item" to item, "d" to text)) } }

    class Taken(val changed: List<Envelope>, val gone: List<Pair<String, String>>, val more: Boolean)

    /** Moves the oldest changes into the records and says what they were. One that can't be read is dropped. */
    fun take(now: Long, most: Int = 100): Taken {
        val read = ArrayList<Pair<String, Envelope?>>(); var last = 0L; var size = 0
        // Read and understood first, so that the main thread never waits long to put more aside.
        readableDatabase.rawQuery("SELECT n, item, ${part("d")}, length(d) FROM arrived ORDER BY n LIMIT $most", null).use { c ->
            while (size < 8_000_000 && c.moveToNext()) {
                last = c.getLong(0); val item = c.getString(1)
                if (c.isNull(3)) { read += item to null; continue }
                val text = c.whole(2, 3) { off, n -> readableDatabase.piece("arrived", "d", "n = ?", arrayOf("$last"), off, n) }
                size += text.length; Envelope.parse(text)?.let { read += item to it }
            }
        }
        if (last == 0L) return Taken(emptyList(), emptyList(), false)
        val texts = read.map { it.second?.d?.toString() }; val gone = ArrayList<Pair<String, String>>()
        return together {
            val round = round()
            read.forEachIndexed { i, (item, e) ->
                if (e == null) {
                    rawQuery("SELECT t, k FROM records WHERE item = ?", arrayOf(item)).use { while (it.moveToNext()) gone += it.getString(0) to it.getString(1) }
                    delete("records", "item = ?", arrayOf(item))
                } else if (e.t !in NOT_KEPT) {
                    gone.remove(e.t to e.k)
                    insertWithOnConflict("records", null, row("t" to e.t, "k" to e.k, "item" to item, "d" to texts[i], "received" to now, "round" to round), SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            delete("arrived", "n <= ?", arrayOf("$last"))
            Taken(read.mapNotNull { it.second }, gone, longOf("SELECT count(*) FROM arrived") > 0)
        }
    }

    /** The account sends everything again: what doesn't come by [endRound] is not there any more. */
    fun startRound() { if (this["round.open"] != "1") { this["round"] = "${round() + 1}"; this["round.open"] = "1" } }
    fun endRound(): List<Pair<String, String>> {
        if (this["round.open"] != "1") return emptyList()
        return together {
            val old = ArrayList<Pair<String, String>>()
            rawQuery("SELECT t, k FROM records WHERE round < ${round()}", null).use { while (it.moveToNext()) old += it.getString(0) to it.getString(1) }
            delete("records", "round < ${round()}", null); this@Book["round.open"] = null; old
        }
    }
    private fun round() = this["round"]?.toLongOrNull() ?: 0

    // ---------------- records ----------------

    fun each(t: String, take: (Envelope, Long) -> Unit) = readableDatabase.rawQuery("SELECT k, ${part("d")}, length(d), received FROM records WHERE t = ? ORDER BY rowid", arrayOf(t)).use { c ->
        while (c.moveToNext()) {
            val k = c.getString(0)
            envelope(t, k, c.whole(1, 2) { off, n -> readableDatabase.piece("records", "d", "t = ? AND k = ?", arrayOf(t, k), off, n) })?.let { take(it, c.getLong(3)) }
        }
    }
    fun one(t: String, k: String): Envelope? = readableDatabase.rawQuery("SELECT ${part("d")}, length(d) FROM records WHERE t = ? AND k = ?", arrayOf(t, k)).use { c ->
        if (c.moveToFirst()) envelope(t, k, c.whole(0, 1) { off, n -> readableDatabase.piece("records", "d", "t = ? AND k = ?", arrayOf(t, k), off, n) }) else null
    }
    /** How many characters the PC's records take here. */
    fun size() = readableDatabase.longOf("SELECT coalesce(sum(length(d)), 0) FROM records")
    private fun envelope(t: String, k: String, d: String) = try { Envelope(t, k, JSONObject(d)) } catch (_: JSONException) { null }

    // ---------------- requests ----------------

    fun save(r: Request) { writableDatabase.insertWithOnConflict("requests", null, row("id" to r.id, "act" to r.act.word, "args" to r.args, "label" to r.label, "about" to r.about, "show" to r.show, "made" to r.madeAt, "until" to r.until,
        "step" to r.step.name, "said" to r.text, "ended" to r.endedAt, "ref" to r.ref, "seen" to if (r.seen) 1 else 0), SQLiteDatabase.CONFLICT_REPLACE) }
    fun forget(id: String) { writableDatabase.delete("requests", "id = ?", arrayOf(id)) }
    fun requests(): List<Request> = readableDatabase.rawQuery("SELECT id, act, ${part("args")}, length(args), label, about, show, made, until, step, said, ended, ref, seen FROM requests ORDER BY made", null).use { c ->
        val all = ArrayList<Request>()
        while (c.moveToNext()) try {
            val id = c.getString(0)
            all += Request(id, Act.of(c.getString(1)) ?: continue, JSONObject(c.whole(2, 3) { off, n -> readableDatabase.piece("requests", "args", "id = ?", arrayOf(id), off, n) }), c.getString(4), c.getString(5), JSONObject(c.getString(6)),
                c.getLong(7), c.getLong(8), Step.valueOf(c.getString(9)), c.getString(10), c.getLong(11), c.getString(12), c.getInt(13) == 1)
        } catch (_: JSONException) { } catch (_: IllegalArgumentException) { }
        all
    }

    // ---------------- settings ----------------

    operator fun get(k: String): String? = readableDatabase.rawQuery("SELECT v FROM settings WHERE k = ?", arrayOf(k)).use { if (it.moveToFirst()) it.getString(0) else null }
    operator fun set(k: String, v: String?) { if (v == null) writableDatabase.delete("settings", "k = ?", arrayOf(k)) else writableDatabase.insertWithOnConflict("settings", null, row("k" to k, "v" to v), SQLiteDatabase.CONFLICT_REPLACE) }

    /** After signing out nothing of the account stays; the settings of this phone do. */
    fun wipe() { together { listOf("records", "arrived", "requests").forEach { delete(it, null, null) }; delete("settings", "k LIKE 'round%'", null) }; writableDatabase.execSQL("VACUUM") }

    private fun SQLiteDatabase.longOf(sql: String) = compileStatement(sql).use { it.simpleQueryForLong() }

    // Android reads a row through a window of 2 MB, and a record can be bigger: those are read in pieces.
    private fun part(column: String) = "CASE WHEN length($column) > $PIECE THEN NULL ELSE $column END"
    private fun Cursor.whole(text: Int, length: Int, piece: (Int, Int) -> String): String {
        if (!isNull(text)) return getString(text)
        val size = getInt(length); return buildString(size) { var off = 0; while (off < size) { append(piece(off, PIECE)); off += PIECE } }
    }
    private fun SQLiteDatabase.piece(table: String, column: String, where: String, args: Array<String>, off: Int, n: Int) =
        rawQuery("SELECT substr($column, ${off + 1}, $n) FROM $table WHERE $where", args).use { if (it.moveToFirst()) it.getString(0) else "" }

    companion object {
        private const val PIECE = 400_000
        private val NOT_KEPT = setOf("request", "phone", "result")
    }
}
