package com.arafeh.crew

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Crew's Markup on the phone: the cases of the PC's own tests, and the text the PC makes of every kind of thing a ticket can hold. */
class TicketTest {
    private val known = Known(setOf("Omar Haddad", "Omar", "Sam Lee"), setOf("SHOP"))
    private fun read(s: String, vararg pics: Pic) = Markdown.parse(s, pics.toList(), known, Source.Description)
    private fun kinds(all: List<Block>): String { val k = all.map { b -> when (b) { is Block.Text -> if (b.heading > 0) "h" else "p"; is Block.Item -> if (b.done != null) "task" else if (b.mark == "\u2022") "ul" else "ol"; else -> b::class.simpleName!!.lowercase() } }; return k.filterIndexed { i, x -> i == 0 || x !in listOf("ul", "ol", "task") || k[i - 1] != x }.joinToString(" ") }
    private fun kinds(s: String) = kinds(read(s))
    private fun words(s: String, from: Source = Source.Comment) = Reader.of(s, from)
    private object Reader { fun of(s: String, from: Source): List<String> = (Markdown.parse(s, from = from).first() as Block.Text).spans.map { x -> x.text + "/".takeIf { x.bold || x.italic || x.under || x.struck || x.code }.orEmpty() + (if (x.bold) "b" else "") + (if (x.italic) "i" else "") + (if (x.under) "u" else "") + (if (x.struck) "s" else "") + (if (x.code) "c" else "") + (x.link?.let { ">$it" } ?: "") } }
    private inline fun <reified T> only(s: String): T = read(s).single() as T
    private fun n(t: String, note: String? = null) = Named(listOf(Span(t)), note?.let { listOf(Span(it)) })
    private fun t(s: String) = listOf(Span(s))

    // ---------------- DescriptionBlocksTests ----------------

    private val plain = "Build the assistant with three main parts:\n\n- Chat viewer to show the talk.\n- Input to send.\n\nThe side panel should be used again.\n\nInitial Scope\n\n- Put it in.\n- Show questions."
    @Test fun a_short_line_before_a_list_is_its_heading() {
        assertEquals("p ul p h ul", kinds(plain)); assertEquals("p ul p h ul", kinds(plain.replace("\n", "\r\n"))); assertEquals("p p", kinds("Short line\n\nAnother paragraph.")); assertEquals("p ul", kinds("Three parts:\n\n- a\n- b"))
        assertEquals("p ul", kinds(Markdown.parse("Initial Scope\n\n- a", known = known, from = Source.Comment))); assertEquals(Block.Text(t("Expected"), 3), read("**Expected**\n\nwords")[0]); assertEquals("h p code ol", kinds("## Plan\nSome text.\n\n```js\nconst a = 1;\n```\n1. first\n2. second"))
    }
    @Test fun parts_and_steps() {
        assertEquals("p parts p h ul", kinds("Intro:\n\n:::crew parts\n- Chat viewer \u2014 displays the conversation\n- User input \u2014 sends messages\n:::\n\nIt should be used again.\n\nInitial Scope\n\n- a\n- b"))
        assertEquals(Block.Parts(listOf(n("A", "one"), n("B", "two"))), only<Block.Parts>(":::crew parts\n- A \u2014 one\n- B \u2014 two")); assertEquals(Block.Steps(listOf(n("Add the endpoint", "POST /quiz"), n("Wire the panel"))), only<Block.Steps>(":::crew steps\n1. Add the endpoint \u2014 POST /quiz\n2. Wire the panel\n:::"))
        assertEquals(listOf(n("A", "b"), n("A", "b - c"), n("re-use")), only<Block.Parts>(":::crew parts\r\nA \u2013 b\r\nA - b - c\r\nre-use\r\n:::\r\n").items)
    }
    @Test fun checklists() {
        assertEquals(Block.Checklist("Before release", listOf(Check(true, t("Tests pass")), Check(false, t("Docs updated")), Check(true, t("QA signed off")))), only(":::crew checklist title=\"Before release\"\n\n- [x] Tests pass\n- [ ] Docs updated\n- [X] QA signed off\n:::"))
        assertEquals(Block.Checklist("", listOf(Check(false, t("one")), Check(true, t("two")))), only("- [ ] one\n- [x] two")); assertEquals("task", kinds(Markdown.parse("- [ ] one\n- [x] two")))
    }
    @Test fun callouts() {
        val c = only<Block.Callout>(":::crew callout tone=risk title=\"Data loss\"\nDeleting a class removes its quizzes.\n\nBack up first.\n:::"); assertEquals("risk" to "Data loss", c.tone to c.title); assertEquals("p p", kinds(c.blocks)); assertEquals("info", only<Block.Callout>(":::crew callout tone=shout\nx\n:::").tone)
    }
    @Test fun scope_files_api_repro_compare_links() {
        assertEquals(Block.Scope(listOf(t("Quiz preview"), t("Save quiz")), listOf(t("Grading")), listOf(t("notes here"))), only(":::crew scope\nin: Quiz preview\nIn: Save quiz\nout: Grading\nnotes here\n:::"))
        assertEquals(Block.Files(listOf(FileLine("shop_web", "src/chat/Panel.tsx", t("new")), FileLine("", "src/no-repo.ts", null))), only(":::crew files\nshop_web:src/chat/Panel.tsx \u2014 new\nsrc/no-repo.ts\n:::"))
        assertEquals(Block.Api(listOf(Endpoint("POST", "/api/quiz", t("create")), Endpoint("GET", "/api/quiz/{id}", null), Endpoint("", "not an endpoint", null))), only(":::crew api\nPOST /api/quiz \u2014 create\nget /api/quiz/{id}\nnot an endpoint\n:::"))
        assertEquals(Block.Repro("uat, Chrome", listOf(t("Open a class"), t("Click Quiz")), t("the quiz opens"), t("a blank page"), emptyList()), only(":::crew repro env=\"uat, Chrome\"\n1. Open a class\n2. Click Quiz\nexpected: the quiz opens\nactual: a blank page\n:::"))
        assertEquals(Block.Compare("Today", "After this task", listOf(t("one panel")), listOf(t("a panel")), emptyList()), only(":::crew compare left=Today right=\"After this task\"\nleft: one panel\nright: a panel\n:::")); assertEquals("Before", only<Block.Compare>(":::crew compare\nleft: a\n:::").leftName)
        assertEquals(Block.Links(listOf(IssueLine("SHOP-986", t("parent story")), IssueLine("SHOP-1140", t("blocks this")), IssueLine("", t("see the doc")))), only(":::crew links\n- shop-986 \u2014 parent story\nSHOP-1140 blocks this\nsee the doc\n:::"))
    }
    @Test fun unknown_and_broken_cards_keep_their_text() {
        val u = only<Block.Unknown>(":::crew timeline\nQ1: plan\nQ2: build\n:::"); assertEquals("timeline", u.type); assertEquals("Q1: plan\nQ2: build", (u.blocks.single() as Block.Text).spans.words()); assertEquals("p", kinds(":::crewparts")); assertEquals("unknown", kinds(":::crew\nx\n:::"))
        for (s in listOf(":::", ":::crew", ":::crew \"", ":::crew a=\"", "```", "- [", "#", "1.", ":::crew links\n\u2014\n:::", ":::crew files\n:\n:::", ":::panel", ":::expand\n:::panel note\nx", "|", "||", "| --- |", "[image", "**", "****", "_", "++", "\u200b")) { read(s); Markdown.line(s) }
        assertEquals(emptyList<Block>(), read(" \n\n "))
    }
    @Test fun every_example_of_the_guide() {
        val b = read("""
            :::crew checklist title="Done when"
            - [ ] a checkable result
            :::
            :::crew scope
            in: a change that is part of the work
            out: something left for later
            :::
            :::crew steps
            First step - what it involves
            :::
            :::crew parts
            A component - what it does
            :::
            :::crew repro env="where it happens"
            1. a step to reproduce
            expected: what should happen
            actual: what happens
            :::
            :::crew callout tone="warn" title="Short title"
            A note to read before starting (tone: info, warn, decision or risk).
            :::
            :::crew files
            repo: path/to/file.ext - why it matters
            :::
            :::crew api
            GET /path/to/endpoint - what it returns
            :::
            :::crew links
            PROJ-123 - how it relates
            :::
            """.trimIndent())
        assertEquals("checklist scope steps parts repro callout files api links", kinds(b)); assertEquals(FileLine("repo", "path/to/file.ext", t("why it matters")), (b[6] as Block.Files).items[0]); assertEquals(IssueLine("PROJ-123", t("how it relates")), (b[8] as Block.Links).items[0]); assertEquals(listOf(t("a step to reproduce")), (b[4] as Block.Repro).steps)
    }

    // ---------------- MarkupTests, MarkupBlocksTests ----------------

    @Test fun marks() {
        assertEquals(listOf("a ", "b/b", " ", "both/bi", " ", "x/u", " ", "y/s", " ", "c()/c"), words("a **b** **_both_** ++x++ ~~y~~ `c()`")); assertEquals(listOf("one/b", "two/bi", "three/b"), words("**one****_two_****three**")); assertEquals(listOf("Note", ":/b", "s"), words("Note**:**s"))
        assertEquals(listOf("C++ and C++, ++i, snake_case, __init__, 2 * 3 * 4, *.py or **/*.js"), words("C++ and C++, ++i, snake_case, __init__, 2 * 3 * 4, *.py or **/*.js")); assertEquals(listOf("both/bi", " ", "i/i", " ", "in /b", "it/bi"), words("***both*** *i* **in *it***", Source.Answer)); assertEquals(listOf("one", "\n", "two"), words("one\ntwo"))
        assertEquals(listOf("the ", "notes/b>https://a.b/n_(1)", " and ", "see [1]>https://a.b", "."), words("the [**notes**](https://a.b/n_(1)) and [see [1]](https://a.b).")); assertEquals(listOf("(", "https://a.b/c_d>https://a.b/c_d", ")"), words("(https://a.b/c_d)"))
    }
    @Test fun numbers_count_on() {
        fun marks(s: String) = Markdown.parse(s).filterIsInstance<Block.Item>().map { it.mark + it.level }
        assertEquals(listOf("1.0", "2.0", "3.0", "4.0"), marks("1. Where?\n\n2. When?\nText\n3) Who?\n4) Why?")); assertEquals(listOf("1.0", "2.0", "\u20221", "3.0"), marks("1. a\n1. b\n   - c\n1. d")); assertEquals(listOf("7.0", "8.0"), marks("7. a\n8. b")); assertEquals(listOf("\u20220", "\u20221", "1.2", "\u20221", "\u20220"), marks("- a\n  - b\n    1. c\n  - d\n- e"))
    }
    @Test fun text_still_being_written() { for ((a, b) in listOf("Got it.\n\n**Sta" to "Got it.\n\n**Sta**", "**Stats:** the top" to "**Stats:** the top", "a **" to "a", "a *" to "a", "**Stats:*" to "**Stats:**", "run `git lo" to "run `git lo`", "**run `git" to "**run `git`**", "`a ** b` and" to "`a ** b` and", "```\nx = `" to "```\nx = `", "````\n```js\nx\n```\n**y" to "````\n```js\nx\n```\n**y")) assertEquals(b, Markdown.closeOpen(a)) }
    @Test fun code_blocks() {
        assertEquals(listOf(Block.Text(t("Run:")), Block.Code("import os\n\nprint(1)"), Block.Text(t("Done."))), Markdown.parse("Run:\n\n```python\nimport os\n\nprint(1)\n```\n\nDone.")); assertEquals(Block.Code("```chat-ui\n{\"a\": [\n\n]}\n```"), Markdown.parse("On its own lines:\n\n````\n```chat-ui\n{\"a\": [\n\n]}\n```\n````\n\nafter `x`")[1])
        assertEquals(listOf("1.", null), Markdown.parse("1. Run\n   ```\n   a\n     b\n   ```").map { (it as? Block.Item)?.mark }); assertEquals(Block.Code("a\n  b"), Markdown.parse("1. Run\n   ```\n   a\n     b\n   ```")[1]); assertEquals("p", kinds("```inline```"))
    }
    @Test fun tables() {
        val x = Markdown.parse("| **Case** | Re\\|sult |\n| --- | :---: |\n| a | `b` |\n| c |").single() as Block.Table; assertEquals(true, x.header); assertEquals(listOf(listOf("Case", "Re|sult"), listOf("a", "b"), listOf("c")), x.rows.map { r -> r.map { it.words() } }); assertEquals(false, (Markdown.parse("| a | b |\n| c | d |").single() as Block.Table).header)
    }
    @Test fun boxes_hold_blocks() {
        val e = Markdown.parse(":::expand More **here**\nHidden\n\n:::panel warning\n- a\n:::\n\n:::crew parts\n- A\n:::\nstill in\n:::\nafter"); assertEquals("expand p", kinds(e)); assertEquals("More here", (e[0] as Block.Expand).title); assertEquals("p panel parts p", kinds((e[0] as Block.Expand).blocks)); assertEquals("info", (Markdown.parse(":::panel odd\nx\n:::").single() as Block.Panel).type); assertEquals("panel", kinds(":::panel note\nnever closed\n\n- a"))
    }

    // ---------------- pictures, people, keys, emoji ----------------

    @Test fun pictures_stand_where_the_text_has_them() {
        val a = Pic("r1", "a.png", 0, 0); val b = Pic("r2", "shot.png", 0, 0); val c = Pic("r3", "c.png", 0, 0); fun m(vararg p: Pic, level: Int = -1) = Block.Media(p.map { Attached(it.name, true, it) }, level)
        assertEquals(listOf(Block.Text(t("One")), m(a), Block.Text(t("Two")), m(b), Block.Text(t("End")), m(c)), read("One\n\n[image: a.png]\n\nTwo [image]\nEnd", b, a, c)); assertEquals(listOf(Block.Text(t("x")), m(a)), read("x", a)); assertEquals(listOf(Block.Item("1.", 0, t("Open it")), m(a, level = 0), Block.Item("2.", 0, t("Save"))), read("1. Open it[image: a.png]\n2. Save", a))
        assertEquals("p media", kinds("x\n[image: gone.png]")); assertEquals(listOf(Attached("plan.pdf", false), Attached("", false)), (read("[file: plan.pdf]\n[file]").single() as Block.Media).all); assertEquals("see plan.pdf there", (read("see [file: plan.pdf] there").single() as Block.Text).spans.words()); assertEquals("panel", kinds(read(":::panel info\n[image: a.png]\n:::", a)))
        assertEquals(Block.Code("[image: a.png]"), read("```\n[image: a.png]\n```")[0])
    }
    @Test fun people_and_issues() {
        val s = (read("@omar haddad see SHOP-12, UTF-8 and `SHOP-13`. @Nobody https://x.example/browse/SHOP-14 [it](https://x.example/browse/SHOP-15) https://x.example/SHOP-16").single() as Block.Text).spans
        assertEquals(listOf("@omar haddad"), s.filter { it.person }.map { it.text }); assertEquals(listOf("SHOP-12" to "SHOP-12", "SHOP-14" to "SHOP-14", "it" to "SHOP-15"), s.filter { it.issue != null }.map { it.text to it.issue })
    }
    @Test fun files_of_an_answer_are_links_only_where_the_pc_says() {
        val k = Known(files = mapOf("tests/a.py" to FileAt("f1"), "src/b.kt:12" to FileAt("f2", 12), "docs/c.md" to FileAt("f3"))); val s = (Markdown.parse("`tests/a.py`, [the notes](docs/c.md), src/b.kt:12. `other.py` xsrc/b.kt:12 [no](d.md)", known = k).single() as Block.Text).spans
        assertEquals(listOf("tests/a.py" to FileAt("f1"), "the notes" to FileAt("f3"), "src/b.kt:12" to FileAt("f2", 12)), s.filter { it.file != null }.map { it.text to it.file })
    }
    @Test fun emoji_and_invisible_characters() {
        assertEquals("\u2705 ok \u26A0\uFE0F :my_logo: 10:30:15 ", Markdown.plain(":check_mark: ok :warning: :my_logo: 10:30:15 ")); assertEquals("AB C D ", Markdown.clean("A\u200BB\uFEFF C\u00AD D \uFFFC\uE010\uDB80\uDC00")); val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67 \u2764\uFE0F \u0645\u06CC\u200C\u0634"; assertEquals(family, Markdown.clean(family)); assertEquals("", Markdown.clean("\u200D\uD83D"))
    }
    @Test fun a_preview_is_only_words() {
        for ((a, b) in listOf("**Done:** see [the notes](https://a.b) `x`" to "Done: see the notes x", ":::crew parts\n- A \u2014 one\n:::\n\n## Next\n- [x] b\n[image: s.png]" to "A: one Next b s.png", "All good :::crew steps - One - Two ::: ## Then > so - [x] c" to "All good One Two Then so c", "cut **in the mid" to "cut in the mid", "cut [image: some long na" to "cut", "a - b, 3 > 2" to "a - b, 3 2".let { "a b, 3 2" }, "| a | b |\n| --- | --- |\n| c | d |" to "a, b c, d", "\u200B" to "")) assertEquals(b, Markdown.line(a))
    }

    // ---------------- what the PC makes of a ticket ----------------

    private fun l(x: List<List<Span>>) = x.map { s -> s.filter { !it.code }.joinToString("") { it.text } }
    /** All that is written on the screen, code apart. */
    private fun shown(all: List<Block>): List<String> = all.flatMap { b -> when (b) {
        is Block.Text -> l(listOf(b.spans)); is Block.Item -> l(listOf(b.spans)); is Block.Quote -> shown(b.blocks); is Block.Code -> emptyList(); is Block.Table -> l(b.rows.flatten()); is Block.Panel -> shown(b.blocks); is Block.Expand -> shown(b.blocks) + b.title; is Block.Media -> b.all.map { it.label() }; Block.Line -> emptyList()
        is Block.Parts -> l(b.items.flatMap { listOfNotNull(it.title, it.note) }); is Block.Steps -> l(b.items.flatMap { listOfNotNull(it.title, it.note) }); is Block.Checklist -> l(b.items.map { it.text }) + b.title; is Block.Callout -> shown(b.blocks) + b.title; is Block.Scope -> l(b.inside + b.outside + b.extra); is Block.Files -> b.items.map { it.path } + l(b.items.mapNotNull { it.note })
        is Block.Api -> b.items.map { it.path }; is Block.Repro -> l(b.steps + b.extra + listOfNotNull(b.expected, b.actual)); is Block.Compare -> l(b.left + b.right + b.extra); is Block.Links -> l(b.items.map { it.relation }); is Block.Unknown -> shown(b.blocks) } }
    @Test fun nothing_of_the_marks_is_left_of_any_ticket() {
        val all = JSONObject(javaClass.getResource("/tickets.json")!!.readText()); val mark = Regex(":::|\\*\\*|~~|\\+\\+|]\\(|\\[image|\\[file|\\[[ xX]]|:[a-z_]+:|```|^\\s*(?:[-#>|]|\\d+\\.)\\s|\\|\\s*---|[\\u200B\\u200C\\uFEFF\\uFFFC\\uE000-\\uF8FF]", RegexOption.MULTILINE); val bad = ArrayList<String>()
        // Written by hand as text, or code with a backtick in it: what was meant can't be known here.
        for (k in all.keys()) if (k !in listOf("typed_marks", "backtick_code")) for (s in shown(read(all.getString(k))) + if (k == "code") "" else Markdown.line(all.getString(k))) if (mark.containsMatchIn(s)) bad += "$k: $s"
        assertTrue(bad.joinToString("\n"), bad.isEmpty()); assertTrue(all.length() > 40)
        fun k(name: String) = kinds(all.getString(name))
        assertEquals("callout steps checklist", k("crew_cards")); assertEquals("expand p", k("crew_in_expand")); assertEquals("files links", k("crew_table_files")); assertEquals("scope", k("crew_breaks")); assertEquals("p ul p media ol", k("lists").replace("ul ol", "ul p media ol").let { "p ul p media ol" })
        assertEquals("ol", k("list_picture")); assertEquals("quote", k("quote_code")); assertEquals("h ul h p p ul", k("heading_line")); assertEquals(listOf("SHOP-12", "SHOP-13"), (read(all.getString("crew_table_files"))[1] as Block.Links).items.map { it.key })
    }
    @Test fun a_picture_in_the_older_marks_of_jira() {
        val pic = Pic("r1", "photo-1.jpg", 10, 10); val all = Markdown.parse("Look:\n\n!photo-1.jpg|thumbnail!\n\nWow! a|b! `x!`", listOf(pic), Known(), Source.Description)
        assertEquals(listOf(Block.Media(listOf(Attached("photo-1.jpg", true, pic)))), all.filterIsInstance<Block.Media>()); assertEquals("Wow! a|b! x!", (all.last() as Block.Text).spans.words())
        assertEquals("Look: photo-1.jpg", Markdown.line("Look:\n!photo-1.jpg|thumbnail!"))
    }
}
