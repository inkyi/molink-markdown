package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.*
import kotlin.test.*

class WebInputWindowTest {
    private val raw = "甲😀\r\n".repeat(20000)

    @Test fun compositionRegionUsesFullDocumentOffsets() {
        val window = WebInputWindow()
        val local = window.project(TextFieldValue(raw, TextRange(40000))).selection.start
        val command = SetComposingRegionCommand(local, local + 5)
        assertEquals(SetComposingRegionCommand(40000, 40005), window.restore(listOf(command)).single())
    }

    @Test fun absoluteSelectionAndWholeDocumentRoundTrip() {
        val window = WebInputWindow()
        for (cursor in listOf(0, 9999, 40000, 40001, 90000, raw.length)) {
            val projected = window.project(TextFieldValue(raw, TextRange(cursor)))
            assertTrue(projected.text.length <= 12290)
            val position = projected.selection.start
            val commit = CommitTextCommand("乙", 1)
            val restored = window.restore(listOf(SetSelectionCommand(position, position), commit))
            assertEquals(SetSelectionCommand(cursor, cursor), restored.first())
            assertSame(commit, restored.last())
        }
        val selected = TextFieldValue(raw, TextRange(raw.length, 0))
        assertEquals(selected, window.project(selected))
        assertEquals(listOf(SetSelectionCommand(0, raw.length)), window.restore(listOf(SetSelectionCommand(0, raw.length))))
    }

    @Test fun preservesCompositionOriginAcrossBoundary() {
        val window = WebInputWindow()
        val at = 40959
        val before = window.project(TextFieldValue(raw, TextRange(at)))
        val next = raw.replaceRange(at, at, "zhong")
        val ime = window.project(TextFieldValue(next, TextRange(at + 5), TextRange(at, at + 5)))
        assertEquals(before.text.replaceRange(before.selection.start, before.selection.start, "zhong"), ime.text)
        assertEquals(TextRange(before.selection.start, before.selection.start + 5), ime.composition)
        val selected = window.project(TextFieldValue(next, TextRange(at + 5, at)))
        val range = selected.selection
        assertTrue(range.reversed)
        assertEquals("zhong", selected.text.substring(range.min, range.max))
        assertEquals(SetSelectionCommand(at, at + 5), window.restore(listOf(SetSelectionCommand(range.min, range.max))).single())
    }

    @Test fun edgesKeepCompleteSurrogateAndNewlinePairs() {
        for (pair in listOf("🌿", "\r\n")) {
            val source = "a".repeat(4095) + pair + "b".repeat(8190) + pair + "c".repeat(30000)
            val view = WebInputWindow().project(TextFieldValue(source, TextRange(8192)))
            assertTrue(view.text.startsWith(pair))
            assertTrue(view.text.endsWith(pair))
            assertEquals(8192 - 4095, view.selection.start)
        }
    }
}
