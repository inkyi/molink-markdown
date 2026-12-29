package com.inkyi.markdown.compose

import com.inkyi.markdown.parser.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ImportTest {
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
