package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.parser.*
import kotlin.test.*

class HeadingFoldsTest {
    private val text = "# A\n\n第一段\n\n## B\n\n隐藏😀\n\n# C\n\n结束"
    @Test fun nestedSearchSelectionAndHistory() {
        val state = MarkdownEditorState("a", text)
        val syntax = parseMarkdown(state.snapshot)
        val sections = syntax.sections()
        val outer = sections.getValue(0)
        val inner = sections.getValue(text.indexOf("##"))
        assertEquals(text.indexOf("# C"), outer.endExclusive)
        assertTrue(state.toggleSection(syntax, inner))
        assertTrue(state.toggleSection(syntax, outer))
        assertEquals(listOf(outer), state.hiddenSections())
        assertTrue(state.toggleSection(syntax, outer))
        assertEquals(listOf(inner), state.hiddenSections())
        assertTrue(state.toggleSection(syntax, outer))
        state.search.query = "隐藏"
        assertTrue(state.search.next())
        assertTrue(state.collapsed.isEmpty())
        assertEquals(text, state.markdown)
        assertFalse(state.canUndo)
        state.inputState.edit { selection = TextRange(text.length, 0) }
        assertFalse(state.toggleSection(syntax, outer))
        assertEquals(TextRange(text.length, 0), state.selection)
        state.inputState.edit { selection = TextRange.Zero }
        assertTrue(state.toggleSection(syntax, outer))
        assertTrue(MarkdownEditorState("b", text).collapsed.isEmpty())
        assertTrue(state.applyTransaction(state.context().replace(0, 0, "x")))
        assertTrue(state.hiddenSections().isEmpty())
        assertFalse(state.toggleSection(syntax, inner))
        assertTrue(state.undo())
        assertEquals(text, state.markdown)
    }

    @Test fun setextAndPages() {
        val raw = "标题\r\n====\r\n\r\n" + "行\r\n".repeat(12000) + "# 末尾\r\n结尾"
        val state = MarkdownEditorState("b", raw)
        val syntax = parseMarkdown(state.snapshot)
        val section = syntax.sections().getValue(0)
        assertTrue(state.toggleSection(syntax, section))
        val pages = sectionPages(viewportPages(raw), state.hiddenSections(), raw.length)
        assertEquals(listOf(0, raw.indexOf("# 末尾")), pages.starts)
        assertEquals(raw.indexOf("====") + 6, pages.stop(0))
        assertTrue(state.jumpTo(syntax, syntax.headings.last()))
        assertEquals(raw.indexOf("# 末尾"), state.selection.end)
    }
}
