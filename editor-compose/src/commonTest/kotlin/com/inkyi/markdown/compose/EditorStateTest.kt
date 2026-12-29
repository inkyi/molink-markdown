package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.DocumentSnapshot
import com.inkyi.markdown.parser.parseMarkdown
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
}
