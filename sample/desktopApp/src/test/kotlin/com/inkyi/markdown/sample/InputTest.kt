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
    fun liveTableOpensGridWithoutChangingSource() {
        val source = "前言 **粗体**\n\n| 姓名 | 数量 |\n| :--- | ---: |\n| 甲 | 123 |\n\n后文"
        val state = MarkdownEditorState("table", source)
        val scene = ImageComposeScene(600, 360) {
            MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW)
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
            scene.render().close()
            assertTrue(state.editingTable)
            assertEquals(source, state.markdown)
        } finally {
            scene.close()
        }
    }
}
