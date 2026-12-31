package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ClipboardTest {
    @Test fun sameTextPasteCollapsesWithoutHistory() = runTest {
        val state = MarkdownEditorState("clip", "前中文后")
        state.inputState.edit { selection = TextRange(3, 1) }
        assertEquals(ClipStatus.DONE, state.transfer(ClipCommand.PASTE, { "中文" }, {}))
        assertEquals(TextRange(3), state.selection)
        assertFalse(state.canUndo)
    }

    @Test fun reversedSelectionAndRawMultilinePaste() = runTest {
        val state = MarkdownEditorState("clip", "前**中文🌱**后")
        val end = state.markdown.lastIndex
        state.inputState.edit { selection = TextRange(end, 1) }
        var data = ""
        assertEquals(ClipStatus.DONE, state.transfer(ClipCommand.COPY, { null }, { data = it }))
        assertEquals("**中文🌱**", data)
        assertEquals(ClipStatus.DONE, state.transfer(ClipCommand.CUT, { null }, { data = it }))
        assertEquals("前后", state.markdown)
        assertTrue(state.undo())
        assertEquals("前" + data + "后", state.markdown)
        state.inputState.edit { selection = TextRange(end, 1) }
        assertEquals(ClipStatus.DONE, state.transfer(ClipCommand.PASTE, { "- [x] 一\n二" }, {}))
        assertEquals("前- [x] 一\n二后", state.markdown)
        assertTrue(state.undo())
        assertEquals("前" + data + "后", state.markdown)
    }

    @Test fun deniedEmptyMovedDetachedAndReadOnly() = runTest {
        val state = MarkdownEditorState("clip", "abc")
        state.inputState.edit { selection = TextRange(0, 2) }
        assertEquals(ClipStatus.FAILED, state.transfer(ClipCommand.CUT, { null }, { error("denied") }))
        assertEquals(ClipStatus.EMPTY, state.transfer(ClipCommand.PASTE, { "" }, {}))
        assertEquals(ClipStatus.STALE, state.transfer(ClipCommand.CUT, { null }, {
            state.inputState.edit { selection = TextRange(2) }
        }))
        assertEquals(ClipStatus.STALE, state.transfer(ClipCommand.PASTE, { state.detach {}; "bad" }, {}))
        state.readOnly = true
        assertEquals(ClipStatus.BLOCKED, state.transfer(ClipCommand.PASTE, { error("禁止读取") }, {}))
        assertEquals("abc", state.markdown)
    }

    @Test fun toolbarBecomesReadOnlyWhileWritingCut() = runTest {
        val state = MarkdownEditorState("clip", "正文")
        state.inputState.edit { selection = TextRange(0, 2) }
        var allowed = true
        assertEquals(ClipStatus.STALE, state.transfer(ClipCommand.CUT, { null }, { allowed = false }, { allowed }))
        assertEquals("正文", state.markdown)
        assertFalse(state.canUndo)
    }
}
