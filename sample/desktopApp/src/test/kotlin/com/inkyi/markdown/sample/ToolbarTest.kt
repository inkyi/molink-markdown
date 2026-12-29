package com.inkyi.markdown.sample

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.*
import com.inkyi.markdown.compose.*
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ToolbarTest {
    private fun SemanticsNode.find(match: (SemanticsConfiguration) -> Boolean): SemanticsNode? =
        if (match(config)) this else children.firstNotNullOfOrNull { it.find(match) }

    @Test
    fun deleteAcrossPageAndUndo() {
        val source = "abc\n".repeat(10000)
        val state = MarkdownEditorState("large", source)
        val focus = FocusRequester()
        val scene = ImageComposeScene(800, 360) { MarkdownEditor(state, Modifier.focusRequester(focus)) }
        fun render() = repeat(5) { scene.render().close() }
        try {
            render()
            focus.requestFocus()
            render()
            fun select(a: Int, b: Int) {
                val field = scene.semanticsOwners.first().rootSemanticsNode.find { SemanticsActions.SetSelection in it }!!
                assertTrue(field.config[SemanticsActions.RequestFocus].action!!())
                assertTrue(field.config[SemanticsActions.SetSelection].action!!(a, b, true))
                render()
            }
            for ((a, b) in listOf(19200 to 19200, 19000 to 19500)) {
                select(a, b)
                assertEquals(a, state.selection.start)
                assertEquals(b, state.selection.end)
                val current = scene.semanticsOwners.first().rootSemanticsNode.find { SemanticsActions.SetSelection in it }!!
                assertTrue(current.config[SemanticsProperties.Focused], "lost focus at $a")
                assertTrue(scene.sendKeyEvent(KeyEvent(Key.Backspace, KeyEventType.KeyDown)))
                render()
                assertEquals(source.length - maxOf(1, b - a), state.markdown.length, "at $a, cursor ${state.selection}")
                assertEquals(source.removeRange(if (a == b) a - 1 else a, b), state.markdown)
                assertTrue(state.undo())
                render()
                assertEquals(source, state.markdown)
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun toolbarAndKeysShareHistoryAndSourceSelection() {
        val state = MarkdownEditorState("A", "中文")
        val focus = FocusRequester()
        val scene = ImageComposeScene(800, 360) {
            Column {
                MarkdownToolbar(state)
                MarkdownEditor(state, Modifier.focusRequester(focus), mode = MarkdownEditorMode.LIVE_PREVIEW)
            }
        }
        fun render() = repeat(3) { scene.render().close() }
        fun root() = scene.semanticsOwners.first().rootSemanticsNode
        fun click(label: String) {
            val node = root().find { it.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true }!!
            assertTrue(node.config[SemanticsActions.OnClick].action!!())
            render()
        }
        fun key(key: Key, shift: Boolean = false, meta: Boolean = false) {
            val ctrl = key != Key.Tab && !meta
            assertTrue(scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isCtrlPressed = ctrl,
                isMetaPressed = meta, isShiftPressed = shift)))
            render()
        }
        try {
            render()
            focus.requestFocus()
            render()
            val editor = root().find { SemanticsActions.SetSelection in it }!!
            assertTrue(editor.config[SemanticsActions.SetSelection].action!!(0, 2, true))
            click("加粗")
            assertEquals("**中文**", state.markdown)
            key(Key.I, meta = true)
            assertEquals("***中文***", state.markdown)
            key(Key.Z)
            assertEquals("**中文**", state.markdown)
            key(Key.Z, shift = true)
            assertEquals("***中文***", state.markdown)
            click("撤销")
            click("撤销")
            assertEquals("中文", state.markdown)
            click("重做")
            assertEquals("**中文**", state.markdown)
            key(Key.Nine, shift = true)
            assertEquals("- [ ] **中文**", state.markdown)
            key(Key.Tab)
            assertEquals("    - [ ] **中文**", state.markdown)
            key(Key.Tab, shift = true)
            assertEquals("- [ ] **中文**", state.markdown)
        } finally {
            scene.close()
        }
    }
}
