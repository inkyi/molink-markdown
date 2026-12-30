package com.inkyi.markdown.compose

import com.inkyi.markdown.parser.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ImportTest {
    @Test
    fun optionalActionsAndBatch() = runTest {
        val state = MarkdownEditorState("host", "")
        val image = MarkdownResourceImporter { listOf(MarkdownResource("a", "https://example.org/a", true)) }
        val files = MarkdownResourceImporter { listOf(MarkdownResource("b", "docs/b"), MarkdownResource("c", "docs/c")) }
        val both = MarkdownResourceOptions(image, files)
        assertTrue(MarkdownResourceOptions().actions(emptySet()).isEmpty())
        assertEquals(image, MarkdownResourceOptions(image).actions(emptySet()).single().second)
        assertEquals(2, both.actions(emptySet()).size)
        assertTrue(both.actions(setOf(MarkdownToolbarText.Insert)).isEmpty())
        val action = both.actions(setOf(MarkdownToolbarText.InsertImage)).single()
        assertEquals(MarkdownToolbarText.InsertAttachment, action.first)
        assertEquals(ImportResult.INSERTED, state.importResources(action.second))
        assertEquals("[b](<docs/b>)\n[c](<docs/c>)", state.markdown)
        assertTrue(state.undo())
        assertEquals(ImportResult.CANCELLED, state.importResources { emptyList() })
        assertEquals("", state.markdown)
    }

    @Test
    fun atomicAndStale() = runTest {
        val state = MarkdownEditorState("A", "")
        val items = listOf(MarkdownResource("图片", "demo://1", true), MarkdownResource("附件", "demo://2"))
        assertEquals(ImportResult.INSERTED, state.importResources { items })
        assertTrue(state.undo())
        assertEquals("", state.markdown)
        assertEquals(ImportResult.STALE, state.importResources {
            state.inputState.edit { append("用户输入") }
            items
        })
        assertEquals("用户输入", state.markdown)
        assertEquals(ImportResult.STALE, state.importResources {
            state.detach {}
            items
        })
        assertEquals(ImportResult.FAILED, state.importResources { error("读取失败") })
    }
}
