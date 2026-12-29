package com.inkyi.markdown.compose

import com.inkyi.markdown.parser.*
import kotlin.test.*

class TaskTest {
    @Test fun onlyToggleParsedTasks() {
        val text = "正文 [ ] 静态\n\n- [ ] 一\n  - [X] 二\n\n```\n- [ ] 示例\n```"
        val state = MarkdownEditorState("tasks", text)
        val ctx = state.context()
        val syntax = parseMarkdown(ctx.document)
        val tasks = syntax.spans.filter { it.kind == SyntaxKind.TASK }
        assertEquals(2, tasks.size)
        val change = ctx.toggleTask(syntax, tasks[1])!!
        assertTrue(state.applyTransaction(change))
        assertEquals(text.replace("[X]", "[ ]"), state.markdown)
        assertEquals(0, state.selection.start)
        assertNull(state.context().toggleTask(syntax, tasks[0]))
        assertTrue(state.undo())
        assertEquals(text, state.markdown)
        state.readOnly = true
        assertFalse(state.applyTransaction(change))
    }
}
