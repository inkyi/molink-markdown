package com.inkyi.markdown.sample

import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.*
import com.inkyi.markdown.compose.*
import kotlinx.coroutines.awaitCancellation
import kotlin.test.*
import com.inkyi.markdown.parser.MarkdownCommand

@OptIn(ExperimentalComposeUiApi::class)
class CompositionTest {
    @Test
    fun taskKeepsPositionThroughoutImeAndEnglishInput() {
        val original = "前\n\n![图](demo://image)\n\n- [x] ~~done~~ ok"
        val state = MarkdownEditorState("taskIme", original)
        val host = object : MarkdownResourceHost {
            override suspend fun loadImage(resource: com.inkyi.markdown.parser.MarkdownResource) = null
            override fun open(resource: com.inkyi.markdown.parser.MarkdownResource) = Unit
        }
        val focus = FocusRequester()
        var session: PlatformTextInputMethodRequest? = null
        val scene = ImageComposeScene(480, 460) {
            InterceptPlatformTextInput({ request, _ ->
                session = request
                awaitCancellation()
            }) { MarkdownEditor(state, Modifier.focusRequester(focus), mode = MarkdownEditorMode.LIVE_PREVIEW, resourceHost = host) }
        }
        fun render(n: Int) = repeat(n) { scene.render().close(); Thread.sleep(12) }
        fun root() = scene.semanticsOwners.first().rootSemanticsNode
        fun SemanticsNode.task(): SemanticsNode? = if (config.getOrNull(SemanticsProperties.Role) == Role.Checkbox)
            this else children.firstNotNullOfOrNull { it.task() }
        try {
            render(10)
            focus.requestFocus()
            render(6)
            val send = checkNotNull(session).onEditCommand
            send(listOf(SetSelectionCommand(original.length, original.length)))
            render(5)
            val bounds = assertNotNull(root().task()).boundsInRoot
            val before = assertNotNull(root().layout())
            fun type(cmd: EditCommand, suffix: String) {
                send(listOf(cmd))
                render(2)
                assertEquals(before + suffix, root().layout())
                val current = assertNotNull(root().task()).boundsInRoot
                // 首次混入中文时字体回退可能改变行顶的像素舍入。
                if ('中' in suffix) assertTrue((current.center - bounds.center).getDistance() <= 1f)
                else assertEquals(bounds, current)
            }
            type(CommitTextCommand("a", 1), "a")
            type(CommitTextCommand("b", 1), "ab")
            type(SetComposingTextCommand("zh", 1), "abzh")
            type(SetComposingTextCommand("zhong", 1), "abzhong")
            assertFalse(state.canEdit)
            type(CommitTextCommand("中", 1), "ab中")
            type(SetComposingTextCommand("qu", 1), "ab中qu")
            type(SetComposingTextCommand("", 1), "ab中")
            assertEquals(original + "ab中", state.markdown)
        } finally {
            scene.close()
        }
    }

    private fun SemanticsNode.layout(): String? {
        if (SemanticsActions.GetTextLayoutResult in config) {
            val result = mutableListOf<TextLayoutResult>()
            if (config[SemanticsActions.GetTextLayoutResult].action!!(result)) {
                return result.single().layoutInput.text.text
            }
        }
        return children.firstNotNullOfOrNull { it.layout() }
    }

    @OptIn(InternalComposeUiApi::class)
    @Test
    fun commandCommitCancelAndComposition() {
        val state = MarkdownEditorState("s", "")
        val focus = FocusRequester()
        var session: PlatformTextInputMethodRequest? = null
        val scene = ImageComposeScene(600, 300) {
            InterceptPlatformTextInput({ request, _ ->
                session = request
                awaitCancellation()
            }) { MarkdownEditor(state, Modifier.focusRequester(focus)) }
        }
        fun render() = repeat(5) { scene.render().close() }
        fun key(key: Key) {
            assertTrue(scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)))
            render()
        }
        try {
            render()
            focus.requestFocus()
            render()
            checkNotNull(session).onEditCommand(listOf(CommitTextCommand("/task", 1)))
            render()
            key(Key.Escape)
            assertEquals("/task", state.markdown)
            checkNotNull(session).onEditCommand(listOf(SetSelectionCommand(0, 5), SetComposingTextCommand("/h", 1)))
            render()
            assertNotNull(state.composition)
            assertFalse(state.canEdit)
            checkNotNull(session).onEditCommand(listOf(FinishComposingTextCommand()))
            render()
            key(Key.DirectionDown)
            key(Key.Enter)
            assertEquals("## ", state.markdown)
            assertTrue(state.undo())
            assertEquals("/h", state.markdown)
        } finally {
            scene.close()
        }
    }

    @Test
    fun imeNewlineAndHistory() {
        val state = MarkdownEditorState("list", "- [x] 开发")
        val focus = FocusRequester()
        var session: PlatformTextInputMethodRequest? = null
        val scene = ImageComposeScene(600, 300) {
            InterceptPlatformTextInput({ request, _ ->
                session = request
                awaitCancellation()
            }) {
                MarkdownEditor(state, Modifier.focusRequester(focus))
            }
        }
        try {
            scene.render().close()
            focus.requestFocus()
            repeat(5) { scene.render().close() }
            val end = state.markdown.length
            val send = checkNotNull(session).onEditCommand
            send(listOf(SetSelectionCommand(end, end)))
            send(listOf(CommitTextCommand("\n", 1)))
            assertEquals("- [x] 开发\n- [ ] ", state.markdown)
            assertEquals(state.markdown.length, state.selection.start)
            assertTrue(state.undo())
            assertEquals("- [x] 开发", state.markdown)
            assertTrue(state.redo())
            send(listOf(CommitTextCommand("\n", 1)))
            assertEquals("- [x] 开发\n", state.markdown)
        } finally {
            scene.close()
        }
    }

    @Test
    fun chineseCompositionAndCancellation() {
        val state = MarkdownEditorState("A", "前 **字** 后\n\n`末行`")
        val changes = mutableListOf<String>()
        val focus = FocusRequester()
        var session: PlatformTextInputMethodRequest? = null
        val scene = ImageComposeScene(600, 300) {
            InterceptPlatformTextInput({ request, _ ->
                session = request
                awaitCancellation()
            }) {
                MarkdownEditor(state, Modifier.focusRequester(focus), mode = MarkdownEditorMode.LIVE_PREVIEW) {
                    changes.add(it.text)
                }
            }
        }
        fun display() = scene.semanticsOwners.first().rootSemanticsNode.layout()
        fun settle() {
            repeat(10) {
                scene.render().close()
                Thread.sleep(16)
            }
        }
        fun send(command: EditCommand) {
            checkNotNull(session).onEditCommand(listOf(command))
            settle()
        }
        try {
            scene.render().close()
            focus.requestFocus()
            settle()
            assertEquals("前 字 后\n\n末行", display())
            send(SetSelectionCommand(4, 4))
            assertTrue(state.execute(MarkdownCommand.ITALIC))
            assertTrue(state.undo())
            assertEquals("前 **字** 后\n\n末行", display())
            send(SetComposingTextCommand("zhong", 1))
            assertNotNull(state.composition)
            assertFalse(state.execute(MarkdownCommand.BOLD))
            assertFalse(state.undo())
            assertEquals("前 **zhong字** 后\n\n末行", display())
            assertTrue(changes.isEmpty())
            send(CommitTextCommand("中", 1))
            assertNull(state.composition)
            assertEquals(listOf("前 **中字** 后\n\n`末行`"), changes)
            send(SetComposingTextCommand("qu", 1))
            send(SetComposingTextCommand("", 1))
            assertEquals(1, changes.size)
            assertEquals(changes.single(), state.markdown)
            send(SetSelectionCommand(0, 0))
            assertEquals("前 中字 后\n\n末行", display())
            // IME 允许原样提交，不能把这种情况误判成中断。
            send(SetComposingTextCommand("甲", 1))
            send(FinishComposingTextCommand())
            assertEquals("甲前 **中字** 后\n\n`末行`", changes.last())
            assertEquals(2, changes.size)
            send(SetSelectionCommand(0, 0))
            send(SetComposingTextCommand("lin", 1))
            assertNotNull(state.composition)
            val other = MarkdownEditorState("B", "另一篇")
            scene.setContent { MarkdownEditor(other) { changes.add(it.text) } }
            settle()
            assertEquals("另一篇", display())
            assertEquals("lin甲前 **中字** 后\n\n`末行`", state.interruptedDraft)
            assertEquals(changes.last(), state.snapshot.text)
            scene.setContent { MarkdownEditor(state) { changes.add(it.text) } }
            settle()
            assertEquals(2, changes.size)
            assertEquals("甲前 **中字** 后\n\n`末行`", state.snapshot.text)
            assertTrue(state.hasUncommittedInput)
            assertTrue(state.acceptInterruptedDraft())
            assertFalse(state.hasUncommittedInput)
            assertFalse(state.acceptInterruptedDraft())
            assertTrue(state.markdown.startsWith("lin"))
            assertEquals(state.markdown, state.snapshot.text)
            settle()
            assertEquals(3, changes.size)
            assertEquals(state.markdown, changes.last())
        } finally {
            scene.close()
        }
    }
}
