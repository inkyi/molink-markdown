package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*
import kotlin.test.*

class TableTest {
    @Test fun alignedTable() {
        val raw = "前\n\nA | B\n:--- | ---:\na\\|b | c\n\n后"
        val syntax = parseMarkdown(DocumentSnapshot("t", 0, raw))
        val range = syntax.tables.keys.single()
        val table = syntax.tables.getValue(range)
        assertEquals("a\\|b", table.rows.last().first())
        assertEquals(table, parseTable(table.render("\r\n")))
        assertEquals(":---", table.separators.first())
        assertNull(parseTable("|x|y|\n|---|---|\n|z|"))
        assertTrue(MarkdownTable(listOf(listOf("a|b", "c"))).render().contains("a\\|b"))
    }

    @Test fun renderPreservesSpacingEscapesAndRowSeparators() {
        val table = MarkdownTable(listOf(
            listOf("  甲  ", "\t乙\n"),
            listOf("a|b", "c\\|d"),
            listOf("a\\\\|b", "先\r\n后"),
            listOf("", "  "),
        ), listOf(":---", "---:"))
        val expected = listOf("| 甲 | 乙 |", "| :--- | ---: |", "| a\\|b | c\\|d |",
            "| a\\\\\\|b | 先  后 |", "|  |  |")
        assertEquals(expected.joinToString("\r\n"), table.render("\r\n"))
        assertEquals(expected.joinToString("\n"), table.render())
        assertEquals("| 甲 | 乙 |\n| :--- | ---: |", table.copy(rows = table.rows.take(1)).render())
        assertFailsWith<IllegalArgumentException> { table.copy(rows = listOf(listOf("甲"))).render() }
    }
}
