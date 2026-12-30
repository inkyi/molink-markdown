package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.DocumentSnapshot
import com.inkyi.markdown.parser.parseMarkdown
import kotlin.test.*

class LivePreviewTest {
    @Test fun onlyActiveImageExpandsInBothLayouts() {
        val prefix = "段落\n"
        val image = "![a](<demo://one>)"
        val raw = "$prefix$image\n$image"
        val syntax = parseMarkdown(DocumentSnapshot("images", 0, raw))
        val source = PageSource(PageIndex(syntax), raw)
        val first = prefix.length
        val end = first + image.length
        fun check(caret: TextRange, expected: List<Int>) {
            val slots = syntax.imageSlots(caret)
            val page = source.page(first, raw.length, true, true, MarkdownColors(), caret)
            assertEquals(expected, slots.map { it.range.start })
            assertEquals(expected, page.slots.map { it.range.start })
        }
        check(TextRange(first), listOf(first, end + 1))
        check(TextRange(end), listOf(first, end + 1))
        check(TextRange(first + 2), listOf(end + 1))
        check(TextRange(end - 1, first + 1), listOf(end + 1))
        check(TextRange(end + 3), listOf(first))
    }


    @Test fun imagePlaceholdersKeepPageOffsetsAndSurroundingText() {
        val prefix = "前一段\n"
        val image = "![山](<demo://sunrise>)"
        val body = "$image\n前${image}中${image}后\n[表](demo://sheet)"
        val raw = prefix + body
        val syntax = parseMarkdown(DocumentSnapshot("page", 0, raw))
        val source = PageSource(PageIndex(syntax), raw)
        fun page(live: Boolean, host: Boolean, ime: TextRange? = null) =
            source.page(prefix.length, raw.length, live, host, MarkdownColors(), ime = ime)
        val live = page(true, true)
        assertEquals(listOf(true, false, false), live.slots.map { it.standalone })
        val visible = live.output.text.replace("\u200B", "").replace("\n", "")
        assertEquals("前中后[表](demo://sheet)", visible)
        for (offset in 0..body.length) assertEquals(offset, live.source(live.display(offset)))
        assertEquals(body, page(false, true).output.text)
        assertEquals(body, page(true, false).output.text)
        val ime = TextRange(prefix.length + 2, prefix.length + 3)
        assertTrue(page(true, true, ime).output.text.startsWith(image))
        assertEquals(2, syntax.imageSlots(null, raw, ime).size)
    }

    @Test fun multipleImagesStayOnTheirLine() {
        val raw = "# ![a](demo://1) ![b](demo://2)\n下面"
        val doc = parseMarkdown(DocumentSnapshot("image", 0, raw))
        val slots = doc.imageSlots(null)
        assertEquals(listOf("a", "b"), slots.map { it.ref.label })
        assertTrue(slots.all { it.offset == raw.indexOf('\n') - 2 })
    }

    @Test fun fenceKeepsStyleBetweenKeystrokes() {
        val before = "前\n\n```kotlin\nval x = 1\nprintln(x)\n```\n\n后"
        val syntax = parseMarkdown(DocumentSnapshot("code", 0, before))
        var current = before
        for (ch in "English") {
            current = current.replace("println(", "println($ch")
            val spans = syntax.editorSpans(current, current.indexOf(')'))
            assertEquals(parseMarkdown(syntax.source.edit(current)).spans, spans)
        }
    }

    @Test fun denseFenceStillHasBackground() {
        val raw = "```sql\n" + "select 1;\n".repeat(700) + "```"
        val syntax = parseMarkdown(DocumentSnapshot("dense", 0, raw))
        val edited = raw.replaceFirst("select", "selected")
        val spans = syntax.editorSpans(edited, edited.length - 6)
        assertTrue(spans.any { it.fenceBody != null && it.range.endExclusive == edited.length })
    }

    private val text = "前 **中文🌿** 和 `代码` 后"
    private val syntax = parseMarkdown(DocumentSnapshot("A", 0, text))

    private fun preview(selection: TextRange, ime: TextRange? = null): String {
        val map = FoldMap(syntax.spans, selection, ime)
        val output = map.hidden.asReversed().fold(text) { result, marker ->
            result.removeRange(marker.start, marker.endExclusive)
        }
        assertEquals(output.length, map.offset(text.length))
        assertTrue((0..text.length).map(map::offset).zipWithNext().all { (a, b) -> b - a in 0..1 })
        return output
    }

    @Test
    fun caretSelectionAndComposition() {
        assertEquals("前 中文🌿 和 代码 后", preview(TextRange.Zero))
        for (i in 2..10) assertEquals("前 **中文🌿** 和 代码 后", preview(TextRange(i)))
        assertEquals(text, preview(TextRange(15, 5)))
        assertEquals("前 **中文🌿** 和 代码 后", preview(TextRange.Zero, TextRange(4, 6)))
    }

    @Test
    fun keepOnlyUnchangedLinesWhileTyping() {
        val old = "**首行**\n**拼音**\n`末行`"
        val current = old.replace("拼音", "pin'yin🌿")
        val spans = parseMarkdown(DocumentSnapshot("A", 0, old)).unchangedSpans(current)
        assertEquals(listOf("**首行**", "`末行`"), spans.map { current.substring(it.range.start, it.range.endExclusive) })
        assertEquals(listOf("**", "**", "`", "`"), spans.flatMap { it.markers }.map { current.substring(it.start, it.endExclusive) })
    }
}

class DensePreviewTest {
    @Test
    fun windowFollowsCaretAndNeverAppliesStaleStyles() {
        val text = "**中文**\n\n".repeat(DENSE_SPAN_LIMIT + 10)
        val syntax = parseMarkdown(DocumentSnapshot("dense", 0, text))
        val first = syntax.editorSpans(text, 0)
        val last = syntax.editorSpans(text, text.length)
        assertTrue(first.size <= 160)
        assertEquals(syntax.spans.first(), first.first())
        assertEquals(syntax.spans.last(), last.last())
        assertTrue(syntax.editorSpans(text + "字", 0).isEmpty())
        assertTrue(syntax.editorSpans("X" + text.drop(1), 0).isEmpty())
    }
}
