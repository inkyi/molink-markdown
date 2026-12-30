package com.inkyi.markdown.compose

import kotlin.test.*

class SearchTest {
    @Test
    fun navigationAndAtomicReplacement() {
        val state = MarkdownEditorState("A", "A🌿 a🌿 a🌿")
        val search = state.search
        search.open(true)
        search.query = "a🌿"
        assertEquals(3, search.matches.size)
        assertTrue(search.next(true))
        assertEquals(2, search.index)
        search.next()
        assertEquals(0, search.index)
        search.replacement = "甲"
        assertTrue(search.replaceCurrent())
        assertEquals("甲 a🌿 a🌿", state.markdown)
        assertTrue(state.undo())
        search.matchCase = true
        assertEquals(2, search.matches.size)
        search.replacement = ""
        assertTrue(search.replaceAll())
        assertEquals("A🌿  ", state.markdown)
        assertTrue(state.undo())
        assertEquals("A🌿 a🌿 a🌿", state.markdown)
    }

    @Test
    fun literalAndReadOnly() {
        val state = MarkdownEditorState("A", "**a**")
        state.readOnly = true
        assertFalse(state.search.next())
        state.search.query = "**"
        assertTrue(state.search.next())
        assertFalse(state.search.replaceAll())
        assertEquals("**a**", state.markdown)
    }
    @Test fun navigationFromPartialSelectionAndBoundedExpansion() {
        val state = MarkdownEditorState("a", "abc abc abc")
        val search = state.search
        search.query = "abc"
        state.inputState.edit { selection = androidx.compose.ui.text.TextRange(6, 5) }
        assertTrue(search.next())
        assertEquals(2, search.index)
        assertTrue(search.next(true))
        assertEquals(1, search.index)
        search.replacement = "abcd"
        search.maxReplacementLength = 13
        assertTrue(search.exceedsReplacementLimit)
        assertFalse(search.replaceAll())
        assertEquals("abc abc abc", state.markdown)
        search.maxReplacementLength = 14
        assertTrue(search.replaceAll())
        assertEquals("abcd abcd abcd", state.markdown)
        assertTrue(state.undo())
    }
}
