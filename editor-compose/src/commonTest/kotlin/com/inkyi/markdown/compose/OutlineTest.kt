package com.inkyi.markdown.compose

import com.inkyi.markdown.parser.*
import kotlin.test.*

class OutlineTest {
    @Test fun sameTitleAndStaleJump() {
        val source = "# 重名\n\n重名\n---\n\n~~~\n## 忽略\n~~~\n\n###### 最后 ###"
        val state = MarkdownEditorState("a", source)
        val syntax = parseMarkdown(state.snapshot)
        assertEquals(listOf(1, 2, 6), syntax.headings.map { it.level })
        assertEquals(listOf("重名", "重名", "最后"), syntax.headings.map { it.title })
        assertTrue(state.jumpTo(syntax, syntax.headings[1]))
        assertEquals(source.lastIndexOf("重名"), state.selection.start)
        assertFalse(state.canUndo)
        assertTrue(state.applyTransaction(state.context().replace(0, 0, "新")))
        assertFalse(state.jumpTo(syntax, syntax.headings[2]))
    }
}
