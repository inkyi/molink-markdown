package com.inkyi.markdown.compose

import com.inkyi.markdown.parser.*
import kotlin.test.*

class TableCellsTest {
    @Test fun moveDeleteAlignAndDuplicate() {
        val table = MarkdownTable(listOf(listOf("A","B"),listOf("1","2"),listOf("3","4")))
        val grid = TableCells(TableDraft(MarkdownEditorState("a", "").context(), null, table))
        grid.select(1, 1)
        grid.align(":---:")
        grid.moveColumn(-1)
        grid.moveRow(1)
        assertEquals("2", grid.rows[2][0].text)
        assertEquals(":---:", grid.marks.first())
        grid.insertRow(2, true)
        assertNotSame(grid.rows[2][0], grid.rows[3][0])
        grid.deleteRow()
        grid.insertColumn(0)
        assertEquals("", grid.rows[0][0].text)
        grid.deleteColumn()
        grid.deleteColumn()
        grid.deleteColumn()
        grid.select(0, 0)
        grid.deleteRow()
        assertEquals("A", grid.rows.first().single().text)
        assertEquals(3, grid.rows.size)
    }

    @Test fun largeTableOnlyCreatesFieldsOnDemand() {
        val table = MarkdownTable(List(5000) { listOf("第$it 行", "乙") })
        val grid = TableCells(TableDraft(MarkdownEditorState("a", "").context(), null, table))
        assertTrue(grid.rows.all { row -> row.none { it.initialized } })
        grid.rows.last().first().field().edit { append("修改") }
        grid.select(4999, 0)
        grid.moveRow(-1)
        assertEquals("第4999 行修改", grid.rows[4998][0].text)
        assertEquals(1, grid.rows.sumOf { row -> row.count { it.initialized } })
        grid.insertRow(4999, duplicate = true)
        assertEquals("第4999 行修改", grid.rows[4999][0].text)
    }
}
