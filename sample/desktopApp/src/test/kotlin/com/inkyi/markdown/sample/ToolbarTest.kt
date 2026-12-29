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
