package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.DocumentSnapshot
import com.inkyi.markdown.parser.parseMarkdown
import kotlin.test.*

class LivePreviewTest {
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
