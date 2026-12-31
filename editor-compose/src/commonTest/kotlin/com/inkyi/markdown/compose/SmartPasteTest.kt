package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.parser.MarkdownResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class SmartPasteTest {
    private suspend fun MarkdownEditorState.paste(text: String?, html: String?, options: MarkdownSmartPaste = MarkdownSmartPaste()) =
        smartTransfer(options, { PasteContent(text, html) })

    @Test fun tsvAndRawFallback() = runTest {
        val state = MarkdownEditorState("tsv", "前后\r\n")
        state.inputState.edit { selection = TextRange(1) }
        assertEquals(ClipStatus.DONE, state.paste("甲\t乙\n1\t2|3\n", null))
        assertEquals("前\r\n\r\n| 甲 | 乙 |\r\n| --- | --- |\r\n| 1 | 2\\|3 |\r\n\r\n后\r\n", state.markdown)
        assertTrue(state.undo())
        assertEquals("前后\r\n", state.markdown)
        for (plain in listOf("\t缩进", "a\tb\nc", "  保留😀  \r\n")) {
            val raw = MarkdownEditorState("p", "")
            assertEquals(ClipStatus.DONE, raw.paste(plain, "<script>bad()</script>"))
            assertEquals(plain, raw.markdown)
        }
    }

    @Test fun formattedTextAndResources() = runTest {
        val state = MarkdownEditorState("html", "abc")
        state.inputState.edit { selection = TextRange(3, 0) }
        val html = """<p>看<strong>这里</strong> &amp; <i>那边</i><img alt="a src='wrong'" src="cid:1" /></p>"""
        assertEquals(ClipStatus.DONE, state.paste("看这里", html, MarkdownSmartPaste {
            assertEquals("cid:1", it)
            MarkdownResource("图", "demo://stable", true)
        }))
        assertEquals("看**这里** & *那边*![图](<demo://stable>)", state.markdown)
        assertTrue(state.undo())
        assertEquals("abc", state.markdown)
        val fallback = MarkdownEditorState("plain", "")
        assertEquals(ClipStatus.DONE, fallback.paste("文字", html))
        assertEquals("文字", fallback.markdown)
    }

    @Test fun invalidFragmentDoesNotStartImportAndReadIsRechecked() = runTest {
        val state = MarkdownEditorState("html", "")
        var imports = 0
        val options = MarkdownSmartPaste { imports++; null }
        val html = """<img src="cid:1">"""
        assertEquals(ClipStatus.DONE, state.paste("保留", html + "<script>bad()</script>", options))
        assertEquals(ClipStatus.STALE, state.smartTransfer(options, {
            state.inputState.edit { selection = TextRange.Zero }
            PasteContent(null, html)
        }))
        assertEquals(0, imports)
        assertEquals("保留", state.markdown)
    }

    @Test fun lateResultsAndCancellation() = runTest {
        val image = """<img src="cid:1">"""
        val state = MarkdownEditorState("img", "正文")
        assertEquals(ClipStatus.STALE, state.paste(null, image, MarkdownSmartPaste {
            state.detach {}
            MarkdownResource("图", "demo://stable", true)
        }))
        assertEquals(ClipStatus.STALE, state.paste(null, image, MarkdownSmartPaste {
            state.inputState.edit { selection = TextRange(1) }
            MarkdownResource("图", "demo://stable", true)
        }))
        assertFailsWith<CancellationException> {
            state.paste(null, image, MarkdownSmartPaste { throw CancellationException("取消") })
        }
        assertEquals(ClipStatus.FAILED, state.paste(null, image, MarkdownSmartPaste {
            MarkdownResource("临时", "blob:temp", true)
        }))
        assertEquals(ClipStatus.EMPTY, state.paste("原文", image, MarkdownSmartPaste { null }))
        assertEquals("正文", state.markdown)
        assertFalse(state.canUndo)
    }

    @Test fun tsvWithSignificantWhitespacePreservesPlainText() = runTest {
        for (plain in listOf("甲\t乙\r\n  001\t尾 \r\n", "    a\tb\n    c\td")) {
            val state = MarkdownEditorState("raw", "")
            assertEquals(ClipStatus.DONE, state.paste(plain, "<p>摘要</p>"))
            assertEquals(plain, state.markdown)
        }
    }
}
