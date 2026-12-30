package com.inkyi.markdown.sample

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import com.inkyi.markdown.compose.*
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class SampleResourcesTest {
    @Test
    fun insertPreviewAndOpen() = runBlocking {
        var preview: String? = null
        val host = SampleResources({ MarkdownLanguage.Chinese }, {}, { preview = it })
        val image = checkNotNull(host.options.imageImporter).importResources().single()
        val file = checkNotNull(host.options.attachmentImporter).importResources().single()
        val state = MarkdownEditorState("demo", "")
        assertEquals(ImportResult.INSERTED, state.importResources { listOf(image, file) })
        assertEquals("![山间日出](<demo://sunrise>)\n[观察表.csv](<demo://sheet>)", state.markdown)
        // 通过离屏场景初始化 Compose 图形后端。
        val scene = ImageComposeScene(480, 240) {}
        try {
            scene.render().close()
            assertEquals(480, host.loadImage(image)?.width)
        } finally {
            scene.close()
        }
        assertNull(host.loadImage(file))
        host.open(file.copy(uri = "https://example.org/sheet"))
        assertNull(preview)
        host.open(file)
        assertTrue(checkNotNull(preview).startsWith("time,place,weather"))
        assertTrue(state.undo())
        assertEquals("", state.markdown)
    }

    // 从独立消费模块验证，只能使用组件公开的接口。
    @Test fun standaloneEditorContract() {
        val state = MarkdownEditorState("article", "**title**")
        state.limits = EditorLimits(maxReplacementLength = 10)
        state.search.query = "title"
        assertTrue(state.search.next())
        assertTrue(state.execute(MarkdownCommand.ITALIC))
        assertTrue(state.execute(MarkdownCommand.ITALIC))
        assertEquals("**title**", state.markdown)
        assertFalse(state.hasUncommittedInput)
        state.search.replacement = "long title"
        assertTrue(state.search.exceedsReplacementLimit)
        assertFalse(state.search.replaceAll())
        val analysis = MarkdownAnalysisSession()
        val other = MarkdownEditorState("other", "")
        assertTrue(other.applyTransaction(other.context().replace(0, 0, "/task")))
        val base = other.context()
        val query = assertNotNull(analysis.completionQuery(base))
        val item = query.commands { CompletionItem("任务", it.markdown) }.single()
        assertTrue(other.applyTransaction(assertNotNull(analysis.complete(base, item))))
        assertEquals("- [ ] ", other.markdown)
        assertTrue(other.undo())
        assertEquals("/task", other.markdown)
    }
}
