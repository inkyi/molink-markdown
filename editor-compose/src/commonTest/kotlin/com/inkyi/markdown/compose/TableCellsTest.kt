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
        assertEquals("2", grid.rows[2][0].text.toString())
        assertEquals(":---:", grid.marks.first())
        grid.insertRow(2, true)
        assertNotSame(grid.rows[2][0], grid.rows[3][0])
        grid.deleteRow()
        grid.insertColumn(0)
        assertEquals("", grid.rows[0][0].text.toString())
        grid.deleteColumn()
        grid.deleteColumn()
        grid.deleteColumn()
        grid.select(0, 0)
        grid.deleteRow()
        assertEquals("A", grid.rows.first().single().text.toString())
        assertEquals(3, grid.rows.size)
    }
}
