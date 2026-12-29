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
    @Test
    fun localizedIconsShowHintsEvenWhenDisabled() {
        val state = MarkdownEditorState("icons", "")
        val scene = ImageComposeScene(900, 180) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalMarkdownToolbarLabels provides { key -> key.english },
            ) {
                MarkdownToolbar(state)
            }
        }
        fun frame() = scene.render().close()
        fun root() = scene.semanticsOwners.first().rootSemanticsNode
        fun SemanticsNode.buttons(): List<SemanticsNode> =
            if (config.getOrNull(SemanticsProperties.Role) == Role.Button) listOf(this)
            else children.flatMap { it.buttons() }
        fun hint(text: String) = scene.semanticsOwners.any { owner ->
            owner.rootSemanticsNode.find { config ->
                config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            } != null
        }
        try {
            repeat(4) { frame() }
            val buttons = root().buttons()
            assertEquals(22, buttons.size)
            val labels = buttons.map { it.config[SemanticsProperties.ContentDescription].single() }
            assertEquals(22, labels.toSet().size)
            assertTrue(buttons.none { SemanticsProperties.Text in it.config })
            for (label in listOf("Undo", "Bold", "Paste as plain text")) {
                val button = buttons[labels.indexOf(label)]
                if (label == "Undo") assertTrue(SemanticsProperties.Disabled in button.config)
                scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, button.boundsInRoot.center)
                repeat(3) { frame() }
                assertFalse(hint(label))
                repeat(14) { Thread.sleep(45); frame() }
                assertTrue(hint(label), label)
            }
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, androidx.compose.ui.geometry.Offset(30f, 152f))
            repeat(4) { frame() }
            assertFalse(hint("Paste as plain text"))
        } finally {
            scene.close()
        }
    }

    @Test fun largeSelectionKeepsLocalLayoutAndFullReplacement() {
        val text = ("- [ ] next\n\n" + "abc\n".repeat(10) + "\n").repeat(840)
        for (reverse in listOf(false, true)) {
            val state = MarkdownEditorState("range", text)
            val scene = ImageComposeScene(640, 700) {
                MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW)
            }
            fun frame() = scene.render().close()
            fun root() = scene.semanticsOwners.first().rootSemanticsNode
            fun field() = root().find { SemanticsActions.SetSelection in it }!!
            val start = 10
            val stop = text.length - 10
            val a = if (reverse) stop else start
            val b = if (reverse) start else stop
            try {
                repeat(12) { frame(); Thread.sleep(24) }
                assertTrue(field().config[SemanticsActions.RequestFocus].action!!())
                repeat(5) { frame() }
                assertTrue(field().config[SemanticsActions.SetSelection].action!!(a, b, true))
                repeat(10) { frame(); Thread.sleep(16) }
                assertEquals(androidx.compose.ui.text.TextRange(a, b), state.selection)
                val layout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                assertTrue(field().config[SemanticsActions.GetTextLayoutResult].action!!(layout))
                val size = layout.single().layoutInput.text.length
                assertTrue(size <= 8192, "活动排版长度 $size")
                assertNotNull(root().find { it.getOrNull(SemanticsProperties.Role) == Role.Checkbox })
                assertTrue(scene.sendKeyEvent(KeyEvent(Key.Backspace, KeyEventType.KeyDown)))
                repeat(5) { frame() }
                assertEquals(text.removeRange(start, stop), state.markdown)
                assertTrue(state.undo())
                repeat(5) { frame() }
                assertEquals(text, state.markdown)
            } finally {
                scene.close()
            }
        }
    }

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
