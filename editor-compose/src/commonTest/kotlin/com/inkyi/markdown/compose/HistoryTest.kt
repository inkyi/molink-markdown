package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.*
import kotlin.test.*

class HistoryTest {
    @Test
    fun sharedUndoRestoresRangeAndInvalidatesRedo() {
        val state = MarkdownEditorState("A", "甲\n乙")
        state.inputState.edit { selection = TextRange(3, 0) }
        val command = EditTransaction(state.context(), listOf(TextChange(0, 0, "- "), TextChange(2, 2, "- ")), EditorSelection(7, 2))
        assertTrue(state.applyTransaction(command))
        assertEquals("- 甲\n- 乙", state.markdown)
        assertFalse(state.applyTransaction(command))
        assertTrue(state.undo())
        assertEquals("甲\n乙", state.markdown)
        assertEquals(TextRange(3, 0), state.selection)
        assertFalse(state.canUndo)
        assertTrue(state.redo())
        assertEquals(TextRange(7, 2), state.selection)
        assertTrue(state.undo())
        state.inputState.edit { replace(0, 1, "丙") }
        assertFalse(state.canRedo)
        assertFalse(state.applyTransaction(command))
    }

    @Test
    fun readOnlyAndSessionsAreIsolated() {
        val a = MarkdownEditorState("A", "x")
        val b = MarkdownEditorState("A", "x")
        val edit = a.context().replace(0, 1, "y")
        assertFalse(b.applyTransaction(edit))
        a.readOnly = true
        assertFalse(a.applyTransaction(edit))
        assertFalse(a.canUndo)
    }
}
