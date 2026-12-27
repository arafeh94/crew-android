package com.arafeh.crew

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random

/** On a real Android, because its own database gives at most 2 MB of a row at once. */
@RunWith(AndroidJUnit4::class)
class BookTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val book = Book(context, null)
    @After fun close() = book.close()

    private fun noise(w: Int, h: Int): Bitmap { val r = Random(7); return Bitmap.createBitmap(IntArray(w * h) { Color.rgb(r.nextInt(256), r.nextInt(256), r.nextInt(256)) }, w, h, Bitmap.Config.ARGB_8888) }
    private fun jpeg(b: Bitmap, q: Int) = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()
    private fun text(t: String, k: String, vararg of: Pair<String, Any?>) = Envelope(t, k, JSONObject().apply { of.forEach { (n, v) -> put(n, v) } }).text()

    @Test fun a_picture_of_more_than_two_megabytes() {
        val data = Base64.encodeToString(jpeg(noise(2000, 1500), 80), Base64.NO_WRAP); assertTrue("${data.length}", data.length in 2_200_000..4_194_304)
        book.arrive(listOf("p_1" to text("picture", "big", "data" to data, "mime" to "image/jpeg"), "p_2" to text("issue", "A-1", "title" to "After it")))
        val taken = book.take(5); assertEquals(listOf("picture", "issue"), taken.changed.map { it.t })
        val p = book.one("picture", "big")!!.record() as Picture; assertEquals(data, p.data); assertNotNull(Pictures.read(p)); Pictures.forget()
        assertEquals("After it", (book.one("issue", "A-1")!!.record() as Issue).title)
    }
    @Test fun a_diff_of_four_megabytes_with_letters_of_every_size() {
        val line = "x é ع 漢 😀 ".repeat(20); val lines = JSONArray(); while (lines.length() < 12_000) lines.put(JSONArray(listOf("+", 0, line)))
        val d = JSONArray(listOf(JSONObject().put("header", "h").put("lines", lines))); val all = text("diff", "d", "path" to "a.py", "hunks" to d); assertTrue("${all.toByteArray().size}", all.toByteArray().size > 3_500_000)
        book.arrive(listOf("p_1" to all)); book.take(5); assertEquals(line, book.one("diff", "d")!!.d.getJSONArray("hunks").getJSONObject(0).getJSONArray("lines").getJSONArray(11_999).getString(2)); assertNotNull(book.one("diff", "d")!!.record())
        var seen = 0; book.each("diff") { _, _ -> seen++ }; assertEquals(1, seen)
    }
    @Test fun a_request_with_a_big_picture_is_kept_over_a_restart() {
        val w = Wishes.comment("A-1", "Hi"); val big = "z".repeat(3_000_000); book.save(Request("r1", w.act, JSONObject(w.args.toString()).put("picture", big), w.label, w.about, w.show, 1, 2, Step.Waiting))
        assertEquals(big, book.requests().single().args.getString("picture"))
    }
    @Test fun what_does_not_come_again_is_gone() {
        book.arrive(listOf("p_1" to text("issue", "A-1", "title" to "a"), "p_2" to text("issue", "A-2", "title" to "b"))); book.take(1); book.startRound()
        book.arrive(listOf("p_2" to text("issue", "A-2", "title" to "b"))); book.take(2); assertEquals(listOf("issue" to "A-1"), book.endRound()); assertNull(book.one("issue", "A-1"))
        book.arrive(listOf("p_2" to null)); assertEquals(listOf("issue" to "A-2"), book.take(3).gone); book.wipe(); assertEquals(0, book.size())
    }
    @Test fun a_photo_is_made_to_fit_the_limit_of_the_moment() {
        val f = File(context.cacheDir, "test.jpg").apply { writeBytes(jpeg(noise(2400, 1800), 95)) }
        try { val small = Pictures.pack(context, Uri.fromFile(f), 512 * 1024)!!; val large = Pictures.pack(context, Uri.fromFile(f), 4 * 1024 * 1024)!!; assertTrue(small.length < 512 * 1024); assertTrue("${large.length}", large.length in small.length + 1..4 * 1024 * 1024) } finally { f.delete() }
    }
}
