package com.inkyi.markdown.sample

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.input.*
import kotlinx.coroutines.awaitCancellation
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import com.inkyi.markdown.compose.*
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class InputTest {
    private fun SemanticsNode.editor(): SemanticsNode? {
        if (SemanticsActions.SetText in config) return this
        return children.firstNotNullOfOrNull { it.editor() }
    }

    @Test
    fun codeIsMonospacedOnEveryFrame() {
        val source = "```kotlin\nval name = \"\"\n```"
        val state = MarkdownEditorState("code", source)
        val scene = ImageComposeScene(650, 350) {
            MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW)
        }
        try {
            repeat(8) { scene.render().close(); Thread.sleep(25) }
            val field = scene.semanticsOwners.first().rootSemanticsNode.editor()!!
            val at = source.lastIndexOf('"')
            assertTrue(field.config[SemanticsActions.SetSelection].action!!(at, at, true))
            for (ch in "fastEnglish") {
                assertTrue(field.config[SemanticsActions.InsertTextAtCursor].action!!(AnnotatedString(ch.toString())))
                scene.render().close()
                val layout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                assertTrue(field.config[SemanticsActions.GetTextLayoutResult].action!!(layout))
                val rendered = layout.single().layoutInput.text
                assertEquals(state.markdown, rendered.text)
                assertTrue(rendered.spanStyles.any {
                    it.start == 0 && it.end == rendered.length &&
                        it.item.fontFamily == androidx.compose.ui.text.font.FontFamily.Monospace &&
                        it.item.background == MarkdownColors().codeBackground
                })
            }
            assertTrue(state.markdown.contains("fastEnglish"))
        } finally {
            scene.close()
        }
    }

    @Test
    fun onlySendNewMarkdownFromEditableField() {
        val state = MarkdownEditorState("A", "初稿")
        val changes = mutableListOf<String>()
        val scene = ImageComposeScene(600, 300) {
            MarkdownEditor(state) { changes.add(it.text) }
        }
        try {
            scene.render().close()
            val node = scene.semanticsOwners.first().rootSemanticsNode.editor()!!
            val text = "中文🌿 **编辑**\n\n# 标题"
            assertTrue(node.config[SemanticsActions.SetText].action!!(AnnotatedString(text)))
            repeat(8) {
                Thread.sleep(30)
                scene.render().close()
            }
            assertEquals(text, state.markdown)
            assertEquals(listOf(text), changes)
            assertEquals(1L, state.snapshot.revision)
            val layout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!(layout))
            val rendered = layout.single().layoutInput.text
            assertEquals(text, rendered.text)
            assertTrue(rendered.spanStyles.any { it.start == text.indexOf("**") })
        } finally {
            scene.close()
        }
    }

    @Test
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    fun liveTableEditsInPlaceWithoutChangingSource() {
        val source = "前言 **粗体**\n\n| 姓名 | 数量 |\n| :--- | ---: |\n| 甲 | 123 |\n\n后文"
        val state = MarkdownEditorState("table", source)
        var session: PlatformTextInputMethodRequest? = null
        val scene = ImageComposeScene(600, 360) {
            InterceptPlatformTextInput({ request, _ ->
                session = request
                awaitCancellation()
            }) { MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW) }
        }
        fun SemanticsNode.cell(): SemanticsNode? {
            if (config.getOrNull(SemanticsProperties.Text)?.any { it.text == "123" } == true) return this
            return children.firstNotNullOfOrNull { it.cell() }
        }
        try {
            repeat(12) { scene.render().close(); Thread.sleep(25) }
            val root = scene.semanticsOwners.first().rootSemanticsNode
            val cell = assertNotNull(root.cell())
            val layout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            assertTrue(root.editor()!!.config[SemanticsActions.GetTextLayoutResult].action!!(layout))
            val text = layout.single()
            assertFalse("---:" in text.layoutInput.text.text)
            assertTrue(cell.boundsInRoot.bottom <= text.getCursorRect(text.layoutInput.text.length).top)
            assertTrue(cell.config[SemanticsActions.OnClick].action!!())
            repeat(4) { scene.render().close() }
            fun send(command: EditCommand) {
                assertNotNull(session).onEditCommand(listOf(command))
                repeat(4) { scene.render().close() }
            }
            fun press(key: Key, shift: Boolean = false) {
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isShiftPressed = shift))
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isShiftPressed = shift))
                repeat(4) { scene.render().close() }
            }
            assertTrue(state.editingTable)
            assertEquals("123", assertNotNull(session).value().text)
            press(Key.Tab, true)
            assertEquals("甲", assertNotNull(session).value().text)
            send(SetComposingTextCommand("zhong", 1))
            assertNotNull(assertNotNull(session).value().composition)
            send(CommitTextCommand("中|文", 1))
            press(Key.Tab)
            assertEquals("123", assertNotNull(session).value().text)
            assertEquals(source, state.markdown)
            press(Key.Enter)
            assertFalse(state.editingTable)
            assertTrue("甲中\\|文" in state.markdown, state.markdown)
            assertTrue(state.undo())
            assertEquals(source, state.markdown)
        } finally {
            scene.close()
        }
    }

    @Test
    fun liveTableKeepsRowHeightWhenTallerThanViewport() {
        fun SemanticsNode.cell(label: String): SemanticsNode? {
            if (config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true) return this
            return children.firstNotNullOfOrNull { it.cell(label) }
        }
        val source = "| 列名 | 数据类型 | 备注 |\n| --- | --- | --- |\n" +
            (1..29).joinToString("\n") { "| field_$it | varchar(64) | 经销商编码 |" } + "\n\n后文"
        val state = MarkdownEditorState("long-table", source)
        val scene = ImageComposeScene(320, 300) {
            MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW)
        }
        try {
            repeat(12) { scene.render().close(); Thread.sleep(25) }
            val root = scene.semanticsOwners.first().rootSemanticsNode
            val first = assertNotNull(root.cell("field_1")).boundsInRoot
            val second = assertNotNull(root.cell("field_2")).boundsInRoot
            assertTrue(second.top - first.top >= 28f, "行高被压缩为 ${second.top - first.top}px")
            // 在单元格上发送真实滚轮事件，直接调用输入框的 ScrollBy 会绕过命中测试。
            var frame = System.nanoTime()
            fun wheel(x: Float, y: Float) {
                scene.sendPointerEvent(PointerEventType.Scroll, Offset(160f, 150f), scrollDelta = Offset(x, y))
                // 同时推进动画帧与滚轮手势的空闲超时，避免两个方向被合并成一次手势。
                repeat(36) {
                    frame += 20_000_000L
                    scene.render(frame).close()
                    Thread.sleep(5)
                }
            }
            wheel(0f, 1f)
            val moved = assertNotNull(root.cell("field_1")).positionInRoot.y
            assertTrue(moved < first.top, "悬停在表格时未向下滚动：$moved")
            wheel(0f, -1f)
            assertTrue(assertNotNull(root.cell("field_1")).positionInRoot.y > moved)
            val left = assertNotNull(root.cell("field_1")).positionInRoot.x
            wheel(2f, 0f)
            val after = assertNotNull(root.cell("field_1")).positionInRoot.x
            assertTrue(after < left, "横向滚动失败 $left -> $after")
            wheel(-2f, 0f)
            assertEquals(left, assertNotNull(root.cell("field_1")).positionInRoot.x)
            wheel(0f, 100f)
            val bottom = assertNotNull(root.cell("field_29")).positionInRoot.y
            wheel(0f, -1f)
            assertTrue(assertNotNull(root.cell("field_29")).positionInRoot.y > bottom, "表头滚出视口后无法向上滚动")
            wheel(0f, 100f)
            val last = assertNotNull(root.cell("field_29")).boundsInRoot
            assertTrue(last.height >= 28f && last.bottom < 300f, "末行不可见或被压缩 $last")
            scene.sendPointerEvent(PointerEventType.Press, last.center)
            scene.sendPointerEvent(PointerEventType.Release, last.center)
            scene.render(frame + 20_000_000L).close()
            assertTrue(state.editingTable)
            assertEquals(source, state.markdown)
        } finally {
            scene.close()
        }
    }
}
