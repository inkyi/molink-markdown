package com.inkyi.markdown.sample

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.*
import com.inkyi.markdown.core.EditorSelection
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.*
import com.inkyi.markdown.compose.*
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ToolbarTest {
    @Test
    fun sampleTemplateAndUppercaseSelection() {
        val session = runBlocking {
            DocumentSession.load("sample.md", object : MarkdownStore {
                override suspend fun load(id: String) = StoredMarkdown("abc", "1")
                override suspend fun save(id: String, markdown: String, expectedVersion: String) = error("无需保存")
            })
        }
        val editor = session.editor
        val scene = ImageComposeScene(1200, 500) { FileApp(session, null) {} }
        fun render() = repeat(6) { scene.render().close() }
        fun node(label: String) = scene.semanticsOwners.reversed().firstNotNullOfOrNull { owner ->
            owner.rootSemanticsNode.find {
                it.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
            }
        }
        fun click(label: String) {
            val item = assertNotNull(node(label), label)
            assertTrue(item.config[SemanticsActions.OnClick].action!!.invoke())
            render()
        }
        try {
            render()
            assertNull(node("选区转大写"))
            click("待办 ▾")
            click("小标题")
            assertEquals("abc", editor.markdown)
            click("插入模板 · 小标题")
            assertEquals("### abc", editor.markdown)
            assertTrue(editor.undo())
            assertEquals("abc", editor.markdown)
            assertTrue(editor.applyTransaction(editor.context().replace(0, 0, "xyz", EditorSelection(3, 0))))
            render()
            click("选区转大写")
            assertEquals("XYZabc", editor.markdown)
            assertNull(node("选区转大写"))
            assertTrue(editor.undo())
            assertEquals("xyzabc", editor.markdown)
        } finally {
            scene.close()
        }
    }

    @Test
    fun extensionMenuAndCustomControlUseEditorTransactions() {
        val state = MarkdownEditorState("extensions", "abc")
        var locked by mutableStateOf(false)
        var show by mutableStateOf(true)
        val group = MarkdownToolbarGroup("start", MarkdownToolbarPosition.Start) {
            Menu("模板", listOf(
                MarkdownMenuItem("不可用", enabled = false) { error("禁止执行") },
                MarkdownMenuItem("引用模板", selected = true) { replace(0, 0, "> ") },
            ))
            if (show) androidx.compose.foundation.text.BasicText("自定义")
        }
        val scene = ImageComposeScene(1200, 320) {
            CompositionLocalProvider(LocalMarkdownToolbarGroups provides listOf(group)) {
                MarkdownToolbar(state, readOnly = locked)
            }
        }
        fun render() = repeat(6) { scene.render().close() }
        fun node(label: String) = scene.semanticsOwners.firstNotNullOfOrNull { owner ->
            owner.rootSemanticsNode.find {
                it.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true ||
                    it.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true
            }
        }
        fun click(label: String) {
            assertTrue(node(label)!!.config[SemanticsActions.OnClick].action!!.invoke())
            render()
        }
        try {
            render()
            assertTrue(node("模板")!!.boundsInRoot.left < node("撤销")!!.boundsInRoot.left)
            assertNotNull(node("自定义"))
            click("模板")
            assertTrue(SemanticsProperties.Disabled in node("不可用")!!.config)
            assertTrue(node("引用模板")!!.config[SemanticsProperties.Selected])
            click("引用模板")
            assertEquals("> abc", state.markdown)
            assertNull(node("不可用"))
            assertTrue(state.undo())
            assertEquals("abc", state.markdown)
            click("模板")
            scene.sendKeyEvent(KeyEvent(Key.Escape, KeyEventType.KeyDown))
            render()
            assertNull(node("不可用"))
            assertNull(node("模板")!!.config.getOrNull(SemanticsProperties.Selected))
            locked = true
            show = false
            render()
            assertTrue(SemanticsProperties.Disabled in node("模板")!!.config)
            assertNull(node("自定义"))
        } finally {
            scene.close()
        }
    }

    @Test
    fun extensionRejectsStaleResultsAndCancelsOnDocumentChange() {
        var editor by mutableStateOf(MarkdownEditorState("first", "abc"))
        var locked by mutableStateOf(false)
        var gate = CompletableDeferred<Unit>()
        var rejected = 0
        var errors = 0
        var calls = 0
        var finished = 0
        val group = MarkdownToolbarGroup("async", onRejected = { rejected++ }, onError = { errors++ }) {
            Button("异步", selected = true, icon = { androidx.compose.foundation.text.BasicText("!") }) {
                calls++
                try {
                    gate.await()
                    replace(selection.start, selection.end, "X")
                } finally {
                    finished++
                }
            }
        }
        val scene = ImageComposeScene(1200, 200) {
            CompositionLocalProvider(LocalMarkdownToolbarGroups provides listOf(group)) {
                MarkdownToolbar(editor, readOnly = locked)
            }
        }
        fun render() = repeat(6) { scene.render().close() }
        fun button() = scene.semanticsOwners.first().rootSemanticsNode.find {
            it.getOrNull(SemanticsProperties.ContentDescription)?.contains("异步") == true
        }!!.config
        fun start() {
            gate = CompletableDeferred()
            assertTrue(button()[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertTrue(SemanticsProperties.Disabled in button())
        }
        try {
            render()
            assertTrue(button()[SemanticsProperties.Selected])
            start()
            assertTrue(button()[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(1, calls)
            assertTrue(editor.applyTransaction(editor.context().replace(0, 0, "Y")))
            gate.complete(Unit)
            render()
            assertEquals("Yabc", editor.markdown)
            assertEquals(1, rejected)
            start()
            locked = true
            render()
            gate.complete(Unit)
            render()
            assertEquals(2, rejected)
            locked = false
            render()
            start()
            gate.completeExceptionally(IllegalStateException("测试失败"))
            render()
            assertEquals(1, errors)
            start()
            val old = editor
            editor = MarkdownEditorState("second", "def")
            render()
            assertEquals(4, finished)
            assertEquals("Yabc", old.markdown)
            assertEquals("def", editor.markdown)
            assertTrue(SemanticsProperties.Disabled !in button())
        } finally {
            scene.close()
        }
    }

    @Test
    fun dismissInsertRestoresButtonOnFirstOutsideClick() = checkInsertDismiss(false)

    @Test
    fun dismissInsertRestoresButtonOnEscape() = checkInsertDismiss(true)

    private fun checkInsertDismiss(escape: Boolean) {
        val state = MarkdownEditorState("menu", "draft")
        val options = MarkdownResourceOptions({ error("意外导入图片") }, { error("意外导入附件") })
        val scene = ImageComposeScene(900, 320) {
            androidx.compose.runtime.CompositionLocalProvider(LocalMarkdownResourceOptions provides options) {
                Column {
                    MarkdownToolbar(state)
                    MarkdownEditor(state)
                }
            }
        }
        fun render() = repeat(5) { scene.render().close() }
        fun button() = scene.semanticsOwners.first().rootSemanticsNode.find {
            it.getOrNull(SemanticsProperties.ContentDescription)?.contains("插入") == true
        }!!
        fun click(at: Offset) {
            for (type in listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release)) {
                scene.sendPointerEvent(type, at, type = PointerType.Mouse)
                render()
            }
        }
        fun pixels() = scene.render().use { image ->
            val bounds = button().boundsInRoot
            val map = image.toComposeImageBitmap().toPixelMap()
            List(34 * 34) { map[bounds.left.toInt() + it % 34, bounds.top.toInt() + it / 34] }
        }
        try {
            render()
            val idle = pixels()
            click(button().boundsInRoot.center)
            assertEquals(true, button().config.getOrNull(SemanticsProperties.Selected))
            if (escape) {
                scene.sendPointerEvent(PointerEventType.Move, Offset(600f, 210f), type = PointerType.Mouse)
                render()
                scene.sendKeyEvent(KeyEvent(Key.Escape, KeyEventType.KeyDown))
                scene.sendKeyEvent(KeyEvent(Key.Escape, KeyEventType.KeyUp))
                render()
            } else {
                click(Offset(600f, 210f))
            }
            repeat(13) { Thread.sleep(45); render() }
            assertNull(button().config.getOrNull(SemanticsProperties.Selected))
            assertFalse(button().config.getOrNull(SemanticsProperties.Focused) == true, "焦点仍停在插入按钮")
            assertTrue(idle == pixels(), "插入按钮未恢复原样")
            assertTrue(scene.semanticsOwners.none { owner ->
                owner.rootSemanticsNode.find { it.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "插入" } == true } != null
            })
            assertEquals("draft", state.markdown)
        } finally {
            scene.close()
        }
    }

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
