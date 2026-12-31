package com.inkyi.markdown.compose

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import com.inkyi.markdown.parser.*
import kotlin.test.*

class InlineTableTest {
    @Test fun moveAndCommitOnce() {
        val raw = "| a | b |\r\n| --- | --- |\r\n| 1 | 2 |\r\n\r\n尾"
        val state = MarkdownEditorState("table", raw)
        val (range, table) = parseMarkdown(state.snapshot).tables.entries.single()
        val model = TableCells(TableDraft(state.context(), range, table))
        state.tableBase = model.draft.base
        state.tableCells = model
        assertTrue(state.hasUncommittedInput)
        model.moveCell(-1)
        assertEquals(0, model.column)
        model.moveCell(1)
        model.rows[0][1].field().setTextAndPlaceCursorAtEnd("中|文")
        model.moveCell(1)
        assertEquals(1, model.row)
        assertEquals(0, model.column)
        model.rows[1][0].field().setTextAndPlaceCursorAtEnd("新")
        assertEquals(raw, state.markdown)
        assertTrue(state.finishInline(model, true))
        assertTrue("中\\|文 |\r\n" in state.markdown && "| 新 | 2 |" in state.markdown)
        assertTrue(state.markdown.endsWith("| 2 |\r\n\r\n尾"), state.markdown)
        assertFalse(state.finishInline(model, true))
        assertTrue(state.undo())
        assertEquals(raw, state.markdown)
    }
}
