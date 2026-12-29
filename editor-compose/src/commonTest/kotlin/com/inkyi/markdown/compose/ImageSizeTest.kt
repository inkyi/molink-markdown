package com.inkyi.markdown.compose

import com.inkyi.markdown.parser.*
import kotlin.test.*

class ImageSizeTest {
    @Test fun resizeAndRestore() {
        for (uri in listOf("<demo://image/1>", "https://example.org/p.png")) for (title in listOf("", " \"拍摄地点\"", " 'a b'")) {
            val raw = "![照片]($uri$title) 后文"
            val state = MarkdownEditorState("doc", raw)
            fun resize(size: Int?) {
                val ctx = state.context()
                val syntax = parseMarkdown(ctx.document)
                assertTrue(state.applyTransaction(ctx.resizeImage(syntax, size)!!))
                assertEquals(size, parseMarkdown(state.context().document).spans.first().widthPercent)
            }
            resize(25)
            resize(75)
            resize(null)
            assertEquals(raw, state.markdown)
            assertTrue(state.undo())
            assertTrue("width=75%" in state.markdown)
        }
    }
}
