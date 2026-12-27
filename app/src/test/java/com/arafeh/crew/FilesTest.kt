package com.arafeh.crew

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilesTest {
    private fun read(t: String, k: String, d: String) = Envelope.parse("""{"v":1,"t":"$t","k":"$k","d":$d}""")!!.record()
    private fun turn(files: String) = read("turn", "t1/2", """{"threadId":"t1","n":2,"by":"claude","files":$files}""") as Turn
    private fun spans(text: String, names: Map<String, FileAt>) = Markdown.parse(text, emptyList(), Known(files = names)).flatMap { when (it) { is Block.Text -> it.spans; is Block.Item -> it.spans; else -> emptyList() } }

    @Test fun a_document_says_what_it_is() {
        val f = turn("""[{"ref":"a","name":"x.pdf","kind":"design","format":"pdf","how":"made"},{"ref":"b","name":"y.odd","kind":"design","format":"slides","how":"made"},{"ref":"c","name":"z.figcraft","kind":"design","how":"made"}]""").files; assertEquals(listOf("pdf", "", ""), f.map { it.format }); assertEquals(listOf("design", "design", "design"), f.map { it.kind })
        val c = read("file", "a", """{"kind":"design","format":"pdf","page":1,"pages":[{"name":"","w":400,"h":620}],"morePages":true,"grid":{"cols":[],"rows":[]}}""") as Content; assertTrue(c.morePages); assertEquals(1, c.pages.size)
    }

    @Test fun every_way_to_write_a_file_is_a_link_and_nothing_else_is() {
        val names = turn("""[{"ref":"a","name":"split.figcraft","folder":"tests","kind":"design","how":"made","says":[{"text":"tests/split.figcraft"}]},{"ref":"b","name":"api.ts","folder":"src","kind":"code","how":"named","says":[{"text":"src/api.ts:142","line":142},{"text":"src/api.ts#L9","line":9}]}]""").names
        val all = spans("- `tests/split.figcraft`\n- [the split one](tests/split.figcraft)\n- tests/split.figcraft, and `src/api.ts:142`\n- [here](src/api.ts#L9)\n- `src/other.ts` and tests/nothing.py and [web](https://example.com/src/api.ts)", names)
        val links = all.filter { it.file != null }; assertEquals(listOf("tests/split.figcraft" to "a", "the split one" to "a", "tests/split.figcraft" to "a", "src/api.ts:142" to "b", "here" to "b"), links.map { it.text to it.file!!.ref }); assertEquals(listOf(0, 0, 0, 142, 9), links.map { it.file!!.line })
        assertEquals("https://example.com/src/api.ts", all.single { it.link != null }.link)
        // A PC of before: the same text without one link.
        assertTrue(spans("`tests/split.figcraft` tests/split.figcraft", emptyMap()).all { it.file == null })
    }
    @Test fun a_name_inside_a_longer_path_is_not_that_file() {
        val all = spans("see lib/src/api.ts and src/api.tsx and src/api.ts.", mapOf("src/api.ts" to FileAt("b", 0)))
        assertEquals(1, all.count { it.file != null }); assertEquals("see lib/src/api.ts and src/api.tsx and src/api.ts.", all.joinToString("") { it.text })
    }
    @Test fun broken_lists_do_no_harm() {
        val t = turn("""[null,5,{"ref":"../../etc","name":"x"},{"ref":"C:\\a","name":"x"},{"ref":"ok"},{"ref":"g","name":"g.xyz","kind":"hologram","how":"","says":[{"text":""},{"text":"g.xyz","line":-4},7]}]""")
        assertEquals(listOf("g"), t.files.map { it.ref }); assertEquals("other", t.files[0].kind); assertEquals("named", t.files[0].how); assertEquals(listOf("g.xyz" to 0), t.files[0].says)
        assertTrue(turn("7").files.isEmpty()); assertTrue((read("files", "t1", "{}") as Docs).files.isEmpty())
        val c = read("file", "g", """{"from":-3,"pages":[1,{"name":5}],"page":0}""") as Content; assertEquals(1, c.from); assertEquals(1, c.page); assertNull(c.picture)
    }
    @Test fun a_piece_of_a_big_file_knows_where_it_begins() { val c = read("file", "g", """{"kind":"code","text":"a\nb","from":4001,"cut":true,"changed":9}""") as Content; assertEquals(4001, c.from); assertTrue(c.cut); assertEquals(9L, c.changed) }
    @Test fun what_is_asked_names_a_ref_and_never_a_path() {
        val w = Wishes.open("file", "a/2", line = 12, have = 9); assertEquals("""{"t":"file","k":"a/2","line":12,"have":9}""".let { JSONObject(it).toString() }, JSONObject(w.args.toString()).toString())
        assertFalse(Wishes.open("file", "a").args.has("have")); assertFalse(Wishes.open("file", "a").args.has("line"))
    }
}
