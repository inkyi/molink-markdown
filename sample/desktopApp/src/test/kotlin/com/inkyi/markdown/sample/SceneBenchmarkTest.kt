package com.inkyi.markdown.sample

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import com.inkyi.markdown.bench.*
import com.inkyi.markdown.compose.*
import kotlinx.coroutines.awaitCancellation
import kotlin.system.measureNanoTime
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class SceneBenchmarkTest {
    @Test fun firstFrame() {
        if (System.getenv("MME_PIPELINE") != "1") return
        for (size in sizes) {
            val raw = corpus(size)
            for (at in listOf(0, raw.length / 2, raw.length)) {
                val state = MarkdownEditorState("doc", raw)
                var session: PlatformTextInputMethodRequest? = null
                val scene = ImageComposeScene(960, 600) {
                    InterceptPlatformTextInput({ request, _ ->
                        session = request
                        awaitCancellation()
                    }) { MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW) }
                }
                fun frame() = scene.render().close()
                fun SemanticsNode.field(): SemanticsNode? =
                    if (SemanticsActions.SetSelection in config) this else children.firstNotNullOfOrNull { it.field() }
                fun send(cmd: EditCommand) = checkNotNull(session).onEditCommand(listOf(cmd))
                try {
                    repeat(4) { frame() }
                    val node = checkNotNull(scene.semanticsOwners.first().rootSemanticsNode.field())
                    assertTrue(node.config[SemanticsActions.RequestFocus].action!!())
                    repeat(4) { frame() }
                    send(SetSelectionCommand(at, at))
                    repeat(8) { frame(); Thread.sleep(80) }
                    val inputs = mutableListOf<Long>()
                    val frames = mutableListOf<Long>()
                    repeat(warmup + samples) {
                        inputs += measureNanoTime { send(CommitTextCommand("字", 1)) }
                        frames += measureNanoTime { frame() }
                        repeat(2) { frame() }
                        assertEquals(at + it + 1, state.selection.end)
                    }
                    assertEquals(raw.replaceRange(at, at, "字".repeat(warmup + samples)), state.markdown)
                    report("input/$size/$at", inputs)
                    report("frame/$size/$at", frames)
                    report("total/$size/$at", inputs.zip(frames, Long::plus))
                } finally {
                    scene.close()
                }
            }
        }
    }

    @Test fun textLayoutAndDraw() {
        if (System.getenv("MME_PIPELINE") != "1") return
        lateinit var measurer: TextMeasurer
        val scene = ImageComposeScene(960, 600) { measurer = rememberTextMeasurer(cacheSize = 0) }
        try {
            scene.render().close()
            val canvas = Canvas(ImageBitmap(960, 600))
            val style = TextStyle(fontSize = 17.sp, lineHeight = 29.sp)
            for (size in sizes) {
                val raw = corpus(size)
                val page = AnnotatedString(raw.substring(raw.length / 2).lineSequence().take(24).joinToString("\n"))
                lateinit var layout: TextLayoutResult
                measure("layout/$size") {
                    layout = measurer.measure(page, style, constraints = Constraints(maxWidth = 960))
                }
                measure("draw/$size") { TextPainter.paint(canvas, layout) }
            }
        } finally {
            scene.close()
        }
    }
}
