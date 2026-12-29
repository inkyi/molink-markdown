package com.inkyi.markdown.sample

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import com.inkyi.markdown.compose.*
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class LongSceneTest {
    @Test
    fun editorFrames() {
        if (System.getenv("MME_BENCH") != "1") return
        val unit = "## 示例\n\n写下 **重要** 观察与 `记录`，[资料](sample://ref)。\n\n"
        val bytes = unit.toByteArray().size
        for (size in listOf(10240, 102400, 1048576).filter { it <= (System.getenv("MME_MAX_BYTES")?.toInt() ?: 1048576) }) {
            val text = unit.repeat(size / bytes) + "x".repeat(size % bytes)
            val state = MarkdownEditorState("doc", text)
            val start = System.nanoTime()
            val scene = ImageComposeScene(960, 600) {
                MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW)
            }
            try {
                scene.render().close()
                val first = (System.nanoTime() - start) / 1000
                val timings = mutableListOf<Long>()
                repeat(7) { i ->
                    Thread.sleep(350)
                    repeat(2) { scene.render().close() }
                    val before = System.nanoTime()
                    val at = state.markdown.length
                    assertTrue(state.applyTransaction(state.context().replace(at, at, "字")))
                    scene.render().close()
                    val duration = (System.nanoTime() - before) / 1000
                    if (i > 0) timings.add(duration)
                }
                assertEquals(text + "字".repeat(7), state.markdown)
                println("BENCH scene/$size first_us=$first median_us=${timings.sorted()[3]} max_us=${timings.max()}")
            } finally {
                scene.close()
            }
        }
    }
}
