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

    @Test fun tableDraftBlocksImport() = runTest {
        val state = MarkdownEditorState("table", "正文")
        val items = listOf(MarkdownResource("图片", "demo://1", true))
        assertEquals(ImportResult.STALE, state.importResources {
            state.tableBase = state.context()
            items
        })
        assertEquals(ImportResult.BLOCKED, state.importResources { error("不应启动导入") })
        assertEquals("正文", state.markdown)
        val base = assertNotNull(state.tableBase)
        assertEquals(state.context().document, base.document)
        assertFalse(state.applyTransaction(base.replace(0, 0, "外部写入")))
        val table = MarkdownTable()
        assertTrue(state.applyTable(TableDraft(base, null, table), table))
        assertTrue(state.markdown.contains(table.render()))
    }

    @Test fun totalImagePixelsAreBounded() {
        val batch = ImagePixelBudget()
        batch.reserve(4000, 2000)
        batch.reserve(4000, 2000)
        assertFailsWith<IllegalArgumentException> { batch.reserve(1, 1) }
        assertFailsWith<IllegalArgumentException> { ImagePixelBudget().reserve(65536, 65536) }
    }

    @Test fun completedToolbarImportIsNotCancellation() = runTest {
        val state = MarkdownEditorState("A", "")
        var available = true
        val result = state.importWhenAvailable(MarkdownResourceImporter {
            available = false
            listOf(MarkdownResource("文档", "demo://1"))
        }) { available }
        assertEquals(ImportResult.STALE, result)
        assertEquals("", state.markdown)
        assertEquals(ImportResult.BLOCKED, state.importWhenAvailable(MarkdownResourceImporter { error("不应启动") }) { false })
    }
}
