package com.inkyi.markdown.sample

import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import com.inkyi.markdown.compose.*
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class DragTest {
    @Test fun crossPagesBothDirections() {
        for (reverse in listOf(false, true)) {
            val text = "abcdef\n".repeat(6000)
            val state = MarkdownEditorState("large", text)
            val scene = ImageComposeScene(640, 1650) { MarkdownEditor(state) }
            fun render() = repeat(5) { scene.render().close() }
            val first = Offset(8f, 80f)
            val second = Offset(28f, 1500f)
            val start = if (reverse) second else first
            val end = if (reverse) first else second
            try {
                render()
                scene.sendPointerEvent(PointerEventType.Press, start)
                scene.sendPointerEvent(PointerEventType.Move, end)
                render()
                scene.sendPointerEvent(PointerEventType.Release, end)
                render()
                assertTrue(state.selection.length > 310, state.selection.toString())
                assertEquals(reverse, state.selection.reversed)
                val s = state.selection
                assertTrue(state.applyTransaction(state.context().replace(s.min, s.max, "中")))
                assertEquals(text.replaceRange(s.min, s.max, "中"), state.markdown)
                assertTrue(state.undo())
                assertEquals(text, state.markdown)
            } finally {
                scene.close()
            }
        }
    }
}
