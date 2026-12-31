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
        state.limits = EditorLimits(maxReplacementLength = 13)
        assertTrue(search.exceedsReplacementLimit)
        assertFalse(search.replaceAll())
        assertEquals("abc abc abc", state.markdown)
        state.limits = EditorLimits(maxReplacementLength = 14)
        assertTrue(search.replaceAll())
        assertEquals("abcd abcd abcd", state.markdown)
        assertTrue(state.undo())
    }

    @Test fun navigationKeepsIndexAndRejectsNegativeLimits() {
        val state = MarkdownEditorState("a", "abc ".repeat(10000))
        val search = state.search
        search.query = "abc"
        val initial = search.matches
        repeat(100) {
            assertTrue(search.next())
            assertSame(initial, search.matches)
        }
        assertFailsWith<IllegalArgumentException> { state.limits = EditorLimits(maxReplacementLength = -1) }
        search.matchCase = true
        assertNotSame(initial, search.matches)
    }

    @Test fun lastWindowAndBudgetWithoutAnIndex() {
        val state = MarkdownEditorState("a", "abc ".repeat(10000))
        val search = state.search
        search.query = "abc"
        search.replacement = "abcd"
        state.limits = EditorLimits(maxReplacementLength = 49999)
        assertTrue(search.exceedsReplacementLimit)
        assertFalse(search.replaceAll())
        assertEquals(listOf(39992, 39996), search.matchesIn(39991, 39999).map { it.start })
        assertTrue(search.matchesIn(39997, 40000).isEmpty())
        search.query = ""
        assertTrue(search.matchesIn(0, 0).isEmpty())
    }

    @Test fun draftProtectsSelectionButReadingAllowsSearch() {
        val state = MarkdownEditorState("a", "前文 后文")
        val base = state.context()
        state.tableBase = base
        state.search.query = "后文"
        state.search.open()
        assertFalse(state.search.visible)
        assertFalse(state.search.next())
        assertEquals(base.selection, state.context().selection)
        state.tableBase = null
        state.readOnly = true
        assertTrue(state.search.next())
    }

    @Test fun packedMatchesPreserveUtf16OffsetsAndNonOverlappingRanges() {
        val raw = "a".repeat(2200) + "🍏" + "x".repeat(70000) + "Aa中aİıiKkσΣς\r\n".repeat(900)
        val state = MarkdownEditorState("mixed", raw)
        val search = state.search
        for (exact in listOf(true, false)) {
            search.matchCase = exact
            for (term in listOf("a", "aa", "🍏", "x", "i", "k", "σ", "中", "缺失")) {
                val expected = mutableListOf<Int>()
                var from = 0
                while (true) {
                    val at = raw.indexOf(term, from, ignoreCase = !exact)
                    if (at < 0) break
                    expected += at
                    from = at + term.length
                }
                search.query = term
                assertEquals(expected, search.matches.map { it.start })
                assertEquals(expected.filter { it >= 1023 && it + term.length <= 73000 },
                    search.matchesIn(1023, 73000).map { it.start })
            }
        }
        search.query = "aa"
        search.replacement = "乙"
        assertTrue(search.replaceAll())
        assertEquals(raw.replace("aa", "乙", ignoreCase = true), state.markdown)
        assertTrue(state.undo())
        assertEquals(raw, state.markdown)
    }

    @Test fun partialSurrogatesCannotCorruptEmoji() {
        val text = "前😀后😀"
        val state = MarkdownEditorState("emoji", text)
        for (query in listOf("\uD83D", "\uDE00")) {
            state.search.query = query
            state.search.replacement = "x"
            assertFalse(state.search.replaceAll())
            assertFalse(state.search.next())
            assertEquals(text, state.markdown)
        }
    }
}
