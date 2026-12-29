package com.inkyi.markdown.sample

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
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
}
