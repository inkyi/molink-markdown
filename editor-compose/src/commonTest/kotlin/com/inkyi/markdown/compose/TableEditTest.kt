package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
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

    @Test fun liveTableRespectsSelectionCompositionAndPendingEdits() {
        val raw = "前言\n\n| A | B |\n| --- | --- |\n| c | d |\n\n后文"
        val syntax = parseMarkdown(MarkdownEditorState("a", raw).context().document)
        val range = syntax.tables.keys.single()
        assertTrue(syntax.visibleTables(raw, TextRange(range.start), null).isEmpty())
        assertTrue(syntax.visibleTables(raw, TextRange(raw.length, 0), null).isEmpty())
        assertTrue(syntax.visibleTables(raw, null, TextRange(range.endExclusive - 1)).isEmpty())
        assertTrue(syntax.visibleTables(raw.replace("c", "新"), null, null).isEmpty())
        assertEquals(range.start + 1, syntax.visibleTables("新" + raw, null, null).keys.single().start)
        assertEquals(range, syntax.visibleTables(raw + "新", null, null).keys.single())
    }

    @Test fun pageKeepsTableAndImageCoordinatesSeparate() {
        val raw = "![图](a.png)\n\n| A | B |\n| --- | --- |\n| c | d |\n\n后文"
        val syntax = parseMarkdown(MarkdownEditorState("a", raw).context().document)
        val source = PageSource(PageIndex(syntax), raw)
        val page = source.page(0, raw.length, true, true, MarkdownColors())
        val table = page.tables.single()
        assertEquals(raw.indexOf('|') + page.slots.single().space.length, table.start)
        assertFalse("---" in page.output.text)
        assertTrue(page.output.text.endsWith("后文"))
        assertTrue(source.page(0, raw.length, false, false, MarkdownColors()).output.text == raw)
        assertTrue(source.page(0, raw.indexOf("c"), true, false, MarkdownColors()).tables.isEmpty())
    }

    @Test fun gridApplyWithoutChangesPreservesOriginalFormatting() {
        val raw = "前言\n\n| A  |  B |\n|:---|---:|\n| x| y |\n\n尾"
        val state = MarkdownEditorState("a", raw)
        val base = state.context()
        val (range, table) = parseMarkdown(base.document).tables.entries.single()
        state.tableBase = base
        assertTrue(state.applyTable(TableDraft(base, range, table), table))
        state.tableBase = null
        assertEquals(raw, state.markdown)
        assertFalse(state.canUndo)
    }
}
