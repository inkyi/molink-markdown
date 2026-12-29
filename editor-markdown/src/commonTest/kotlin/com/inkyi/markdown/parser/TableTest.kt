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
}
