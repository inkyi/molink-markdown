package com.inkyi.markdown.compose

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class HostContractTest {
    @Test fun defaultOptionsAndLimits() {
        val options = MarkdownOptions()
        assertTrue(options.smartLists && options.suggestions)
        assertTrue(options.hiddenTools.isEmpty() && options.extraTools.isEmpty() && options.slashCommands.isEmpty())
        assertEquals(EditorLimits(8 * 1024 * 1024, 4, 16 * 1024 * 1024, 16_000_000L),
            MarkdownEditorState("note", "").limits)
    }

    @Test fun cancellationAndFailureKeepOriginalEditor() = runTest {
        var failure: Exception? = null
        val store = object : MarkdownStore {
            override suspend fun load(id: String): StoredMarkdown {
                failure?.let { throw it }
                return StoredMarkdown("原文", "v1")
            }
            override suspend fun save(id: String, markdown: String, expectedVersion: String) = error("不应写入")
        }
        val session = DocumentSession.load("note", store)
        val original = session.editor
        for (error in listOf(CancellationException("取消"), IllegalStateException("读取失败"))) {
            failure = error
            assertSame(error, assertFails { session.refresh() })
            assertSame(original, session.editor)
            assertFalse(session.busy || session.dirty || session.closed)
        }
        assertEquals(ImportResult.CANCELLED, original.importResources { emptyList() })
        assertEquals(ImportResult.FAILED, original.importResources { error("读取失败") })
        assertFailsWith<CancellationException> { original.importResources { throw CancellationException("取消") } }
        assertEquals("原文", original.markdown)
        assertTrue(session.close())
        assertTrue(session.close())
        assertFalse(session.save())
        assertFalse(session.refresh())
    }
}
