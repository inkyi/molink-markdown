package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.DocumentSnapshot
import com.inkyi.markdown.parser.*
import kotlin.test.*

class EditorStateTest {
    @Test
    fun selectionAndDuplicateFlushDoNotPublish() {
        val state = MarkdownEditorState("A", "中文")
        val changes = mutableListOf<DocumentSnapshot>()
        state.inputState.edit { selection = TextRange(2, 0) }
        state.publish(changes::add)
        assertTrue(changes.isEmpty())
        state.inputState.edit { replace(0, 2, "**🌿**") }
        repeat(2) { state.publish(changes::add) }
        assertEquals(listOf(DocumentSnapshot("A", 1, "**🌿**")), changes)
    }

    @Test
    fun staleStylesCannotChangeShorterText() {
        val state = MarkdownEditorState("B", "x")
        val stale = parseMarkdown(DocumentSnapshot("A", 0, "**long**"))
        state.inputState.edit { highlight(stale, MarkdownColors()) }
        assertEquals("x", state.markdown)
    }
    @Test fun localizedCommandsKeepTheirInsertionSemantics() {
        val query = CompletionQuery("/", "任", 0)
        assertEquals("- [ ] ", query.commands(MarkdownLanguage.Chinese::command).single().markdown)
        val table = query.copy(query = "table").commands(MarkdownLanguage.English::command).single()
        assertTrue("Header 1" in table.markdown)
        assertEquals(2, table.caret)
    }

    @Test fun rejectInvalidBudgets() {
        assertFailsWith<IllegalArgumentException> { EditorLimits(maxTotalPixels = 0) }
        assertFailsWith<IllegalArgumentException> { EditorLimits(maxImagesPerBatch = -1) }
        assertFailsWith<IllegalArgumentException> { EditorLimits(maxImageBytes = 0) }
    }
}
