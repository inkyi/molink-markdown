package com.inkyi.markdown.compose

import com.inkyi.markdown.parser.*
import kotlin.test.*

class TableEditTest {
    @Test fun oneStepAndStale() {
        val original = "| A | B |\n| --- | --- |\n| c | d |\n\n后文"
        val state = MarkdownEditorState("a", original)
        val base = state.context()
        val (range, table) = parseMarkdown(base.document).tables.entries.single()
        val draft = TableDraft(base, range, table)
        val edit = draft.apply(table.copy(rows = table.rows + listOf(listOf("新", "行"))))
        assertTrue(state.applyTransaction(edit))
        assertTrue(state.markdown.endsWith("| 新 | 行 |\n\n后文"))
        assertFalse(state.applyTransaction(edit))
        assertTrue(state.undo())
        assertEquals(original, state.markdown)
    }
}
