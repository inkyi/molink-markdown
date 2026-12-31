package com.inkyi.markdown.sample

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.PointerEventType
import com.inkyi.markdown.compose.*
import com.inkyi.markdown.parser.MarkdownResource
import java.lang.management.ManagementFactory
import kotlinx.coroutines.runBlocking
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class EditorSoakTest {
    private class Host : MarkdownResourceHost {
        val images = mutableMapOf<String, ImageBitmap>()
        var loads = 0
        override suspend fun loadImage(resource: MarkdownResource): ImageBitmap? {
            loads++
            return images[resource.uri]
        }
        override fun open(resource: MarkdownResource) = Unit
    }

    @Test fun switchDocumentsAndEdit() {
        if (System.getenv("MME_SOAK") != "1") return
        val host = Host()
        val text = "## 标题\n\n正文 **片段**\n\n".repeat(2048)
        val state = mutableStateOf(MarkdownEditorState("start", text))
        val scene = ImageComposeScene(960, 600) {
            MarkdownEditor(state.value, mode = MarkdownEditorMode.LIVE_PREVIEW, resourceHost = host)
        }
        fun frame() = scene.render().close()
        val start = System.nanoTime()
        fun elapsed() = (System.nanoTime() - start) / 1_000_000
        var edits = 0
        var peak = 0L
        val memory = ManagementFactory.getMemoryMXBean()
        fun sample(stage: String) {
            val heap = memory.heapMemoryUsage.used
            val rss = ProcessBuilder("ps", "-o", "rss=", "-p", ProcessHandle.current().pid().toString())
                .start().inputStream.bufferedReader().use { it.readText().trim() }
            println("SOAK ms=${elapsed()} stage=$stage edits=$edits heap=$heap peak=$peak rssKiB=$rss loads=${host.loads}")
        }
        try {
            repeat(8) { frame() }
            sample("start")
            repeat(30) { minute ->
                val editor = state.value
                val loads = host.loads
                runBlocking {
                    assertEquals(ImportResult.INSERTED, editor.importResources {
                        List(6) { i ->
                            val uri = "demo://image/$minute/$i"
                            val bitmap = ImageBitmap(1024, 768)
                            Canvas(bitmap).drawRect(0f, 0f, 1024f, 768f, Paint().apply { color = Color.Green })
                            host.images[uri] = bitmap
                            MarkdownResource("图$i", uri, true)
                        }
                    })
                }
                repeat(30) { frame(); Thread.sleep(20) }
                assertTrue(host.loads > loads)
                sample("import")
                repeat(32) {
                    scene.sendPointerEvent(PointerEventType.Scroll, Offset(160f, 150f), scrollDelta = Offset(0f, if (it < 16) 2f else -2f))
                    frame()
                    Thread.sleep(16)
                }
                sample("scroll")
                val initial = editor.markdown
                var count = 0
                while (elapsed() < (minute + 1) * 60_000L) {
                    val at = editor.selection.end
                    assertTrue(editor.applyTransaction(editor.context().replace(at, at, "字")))
                    frame()
                    edits++
                    count++
                    peak = maxOf(peak, memory.heapMemoryUsage.used)
                    Thread.sleep(240)
                }
                assertTrue(count > 0)
                assertEquals(initial.length + count, editor.markdown.length)
                sample("edited")
                state.value = MarkdownEditorState("doc$minute", text)
                repeat(6) { frame() }
                host.images.clear()
                System.gc()
                Thread.sleep(150)
                sample("switch")
            }
        } finally {
            scene.close()
        }
    }
}
