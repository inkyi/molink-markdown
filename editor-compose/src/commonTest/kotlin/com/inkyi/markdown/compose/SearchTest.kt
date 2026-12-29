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
}
