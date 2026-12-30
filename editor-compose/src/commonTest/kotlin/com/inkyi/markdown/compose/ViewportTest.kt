package com.inkyi.markdown.compose

import kotlin.test.*

class ViewportTest {
    @Test fun consecutiveChangesDoNotDependOnParserOrCaretAccuracy() {
        var text = "abc\n".repeat(12000)
        var pages = viewportPages(text)
        val random = kotlin.random.Random(9)
        repeat(160) { i ->
            val start = random.nextInt(text.length)
            val stop = (start + random.nextInt(5)).coerceAtMost(text.length)
            val replacement = listOf("中", "", "\r\n", "🌿", "abc\n")[i % 5]
            val next = text.replaceRange(start, stop, replacement)
            val caret = if (i % 3 == 0) random.nextInt(next.length) else start + replacement.length
            val updated = viewportPages(next, PageCuts(text, pages), caret = caret)
            assertEquals(viewportPages(next), updated)
            text = next
            pages = updated
        }
    }

    @Test fun resumedPagesMatchFullScan() {
        val raw = "短行\r\n".repeat(200) + "🌱".repeat(1800) + "\n尾段".repeat(400)
        val doc = MarkdownEditorState("pages", raw).snapshot
        val index = PageIndex(com.inkyi.markdown.parser.MarkdownSyntax(doc, emptyList()))
        val old = PageCuts(raw, viewportPages(raw))
        for (start in (old.starts + listOf(17, raw.length, 800, 1111, 3500, 5580))) {
            for (value in listOf("x", "中文\n", "🌱", "", "\r\n".repeat(36))) {
                for (count in listOf(0, 2, 85, 1800)) {
                    val text = raw.replaceRange(start, minOf(raw.length, start + count), value)
                    assertEquals(viewportPages(text), viewportPages(text, old, PageSource(index, text)))
                }
            }
        }
    }

    @Test fun controlsUseOriginalOffsetsEvenInsideLongFences() {
        val head = "![图](demo://1)\n\n- [ ] hello\n\n"
        val code = "```java\n" + "int i = 3;\n".repeat(110) + "```"
        val raw = head + code + "\n\n- [x] end"
        val syntax = com.inkyi.markdown.parser.parseMarkdown(MarkdownEditorState("page", raw).snapshot)
        val index = PageIndex(syntax)
        for (word in listOf("hello", "helloABC", "hello中文")) {
            val text = raw.replace("hello", word)
            val source = PageSource(index, text)
            val pages = viewportPages(text)
            val visuals = pages.mapIndexed { i, begin ->
                val end = pages.getOrNull(i + 1)?.minus(1) ?: text.length
                val view = source.page(begin, end, true, true, MarkdownColors())
                for (p in 0..end - begin) assertEquals(p, view.source(view.display(p)))
                view
            }
            assertEquals(1, visuals.sumOf { it.slots.size })
            assertEquals(2, visuals.sumOf { it.tasks.size })
            assertEquals(1, visuals.flatMap { it.fences }.count { it.opening })
            assertEquals(1, visuals.flatMap { it.fences }.count { it.closing })
            assertTrue(visuals.all { it.fences.single().span.language == "java" })
        }
    }

    @Test
    fun reconstructAndFindEveryBoundary() {
        val text = "a".repeat(1535) + "🌿" + "中文\r\n".repeat(9000) + "末"
        val pages = viewportPages(text)
        assertEquals(text, pages.mapIndexed { i, start ->
            assertEquals(i, pages.pageAt(start))
            assertFalse(text[start].isLowSurrogate())
            text.substring(start, pages.getOrNull(i + 1) ?: text.length)
        }.joinToString(""))
        assertEquals(pages.lastIndex, pages.pageAt(text.length))
    }
    @Test fun cumulativeImageOffsetsIncludeCoincidentSlots() {
        val ref = com.inkyi.markdown.parser.MarkdownResource("图", "demo://1", true)
        val slots = listOf(0, 4, 4, 8).map {
            ImageSlot(it, ref, null, com.inkyi.markdown.core.SourceRange(it, it), null, false)
        }
        assertSame(ImageOffsets.Empty, ImageOffsets.of(emptyList()))
        val offsets = ImageOffsets.of(slots)
        for (i in 0..10) {
            assertEquals(i + 4 * slots.count { it.offset < i }, offsets.display(i, true))
            assertEquals(i + 4 * slots.count { it.offset <= i }, offsets.display(i))
        }
    }

    @Test fun edgeStepsSkipSurrogatePairsAndCrLf() {
        val text = "a🌿\r\nb"
        assertEquals(3, text.edgeStep(1, forward = true))
        assertEquals(1, text.edgeStep(3, forward = false))
        assertEquals(5, text.edgeStep(3, forward = true))
        assertEquals(3, text.edgeStep(5, forward = false))
        assertEquals(6, text.edgeStep(5, forward = true))
    }
}
