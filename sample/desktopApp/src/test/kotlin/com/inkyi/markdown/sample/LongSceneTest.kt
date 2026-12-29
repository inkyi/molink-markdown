package com.inkyi.markdown.sample

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import kotlinx.coroutines.awaitCancellation
import com.inkyi.markdown.compose.*
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class LongSceneTest {
    @Test
    fun viewportInput() {
        val bench = System.getenv("MME_BENCH") == "1"
        val size = if (bench) 1048576 else 65536
        val text = "abc\n".repeat(size / 4)
        val state = MarkdownEditorState("input", text)
        var session: PlatformTextInputMethodRequest? = null
        val scene = ImageComposeScene(960, 600) {
            InterceptPlatformTextInput({ request, _ ->
                session = request
                awaitCancellation()
            }) { MarkdownEditor(state) }
        }
        fun SemanticsNode.field(): SemanticsNode? =
            if (SemanticsActions.SetSelection in config) this else children.firstNotNullOfOrNull { it.field() }
        fun frame() = scene.render().close()
        try {
            repeat(3) { frame() }
            val field = scene.semanticsOwners.first().rootSemanticsNode.field()!!
            assertTrue(field.config[SemanticsActions.RequestFocus].action!!())
            repeat(4) { frame() }
            val middle = size / 2
            checkNotNull(session).onEditCommand(listOf(SetSelectionCommand(middle, middle)))
            repeat(5) { frame() }
            val samples = mutableListOf<Long>()
            repeat(7) { i ->
                val start = System.nanoTime()
                checkNotNull(session).onEditCommand(listOf(CommitTextCommand("字", 1)))
                frame()
                if (i > 0) samples += (System.nanoTime() - start) / 1000
                repeat(2) { frame() }
                assertEquals(middle + i + 1, state.selection.end)
            }
            assertEquals(text.substring(0, middle) + "字".repeat(7) + text.substring(middle), state.markdown)
            fun settle() = repeat(6) { Thread.sleep(16); frame() }
            settle()
            val beforeIme = state.markdown
            assertEquals(beforeIme, state.snapshot.text)
            val at = middle + 7
            fun send(cmd: EditCommand) {
                checkNotNull(session).onEditCommand(listOf(cmd))
                settle()
            }
            send(SetComposingTextCommand("zh", 1))
            send(SetComposingTextCommand("zhong", 1))
            assertEquals(beforeIme, state.snapshot.text)
            assertNotNull(state.composition)
            send(CommitTextCommand("中", 1))
            val committed = beforeIme.replaceRange(at, at, "中")
            assertEquals(committed, state.snapshot.text)
            send(SetComposingTextCommand("qu", 1))
            send(SetComposingTextCommand("", 1))
            assertNull(state.composition)
            assertEquals(committed, state.markdown)
            if (bench) {
                val heap = java.lang.management.ManagementFactory.getMemoryMXBean().heapMemoryUsage
                println("BENCH input/$size median_us=${samples.sorted()[3]} max_us=${samples.max()} heap_used=${heap.used}")
            }
        } finally {
            scene.close()
        }
    }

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
                repeat(4) { scene.render().close() }
                assertEquals(state.markdown, state.snapshot.text)
                println("BENCH scene/$size first_us=$first median_us=${timings.sorted()[3]} max_us=${timings.max()}")
            } finally {
                scene.close()
            }
        }
    }
}
