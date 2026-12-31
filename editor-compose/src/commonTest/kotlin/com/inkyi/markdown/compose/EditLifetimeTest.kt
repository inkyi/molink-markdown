package com.inkyi.markdown.compose

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.*

class EditLifetimeTest {
    @Test fun publishingPendingInputKeepsTableDraftValid() {
        val state = MarkdownEditorState("a", "")
        state.inputState.edit { append("正文") }
        val base = state.context()
        state.tableBase = base
        state.publish {}
        val table = MarkdownTable()
        assertTrue(state.applyTable(TableDraft(base, null, table), table))
        state.tableBase = null
        assertTrue(state.undo())
        assertEquals("正文", state.markdown)
    }

    @Test fun publicationAloneDoesNotInvalidateImport() = runTest {
        val state = MarkdownEditorState("a", "")
        state.inputState.edit { append("甲") }
        assertEquals(ImportResult.INSERTED, state.importResources {
            state.publish {}
            listOf(MarkdownResource("附件", "demo://a"))
        })
    }

    @Test fun detachedEditorRejectsDelayedToolbarAction() = runTest {
        val state = MarkdownEditorState("a", "原文")
        var rejected = 0
        val group = MarkdownToolbarGroup("test", onRejected = { rejected++ }) {}
        val toolbar = MarkdownToolbarScope(
            state, this, mutableStateOf(group), mutableStateOf(false), mutableStateOf(MarkdownColors()),
        )
        toolbar.execute {
            state.detach {}
            replace(0, text.length, "迟到的内容")
        }
        yield()
        assertEquals("原文", state.markdown)
        assertEquals(1, rejected)
        assertFalse(toolbar.busy)
    }

    @Test fun reversedSelectionAndPublishedUndoInvalidateOldImports() = runTest {
        val raw = "甲😀\r\n乙"
        val state = MarkdownEditorState("a", raw)
        val items = listOf(MarkdownResource("附件", "demo://a"))
        state.inputState.edit { selection = TextRange(raw.length, 0) }
        assertEquals(ImportResult.STALE, state.importResources {
            state.inputState.edit { selection = TextRange(0, raw.length) }
            items
        })
        assertEquals(ImportResult.STALE, state.importResources {
            assertTrue(state.applyTransaction(state.context().replace(0, 1, "变")))
            state.publish {}
            assertTrue(state.undo())
            state.publish {}
            items
        })
        assertEquals(raw, state.markdown)
        assertEquals(TextRange(0, raw.length), state.selection)
        assertFailsWith<CancellationException> {
            state.importResources { throw CancellationException() }
        }
        assertEquals(raw, state.markdown)
    }
}
