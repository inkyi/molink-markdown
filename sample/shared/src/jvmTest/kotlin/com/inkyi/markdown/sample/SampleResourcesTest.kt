package com.inkyi.markdown.sample

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import com.inkyi.markdown.compose.*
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
}
