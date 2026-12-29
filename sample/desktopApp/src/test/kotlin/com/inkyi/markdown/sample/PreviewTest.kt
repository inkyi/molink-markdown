package com.inkyi.markdown.sample

import androidx.compose.ui.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.*
import com.inkyi.markdown.compose.*
import com.inkyi.markdown.parser.*
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class PreviewTest {
    @Test fun hostToolUsesSharedHistory() {
        val state = MarkdownEditorState("custom", "原文")
        val options = MarkdownOptions(
            hiddenTools = setOf(MarkdownToolbarText.Bold),
            extraTools = listOf(MarkdownTool("★", "插入星标") { replace(0, 0, "★") }),
        )
        val scene = ImageComposeScene(1100, 100) {
            androidx.compose.runtime.CompositionLocalProvider(LocalMarkdownOptions provides options) {
                MarkdownToolbar(state)
            }
        }
        try {
            scene.settle()
            val nodes = scene.semanticsOwners.first().rootSemanticsNode.nodes().toList()
            fun SemanticsNode.label() = config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            assertFalse(nodes.any { it.label() == "加粗" })
            assertTrue(nodes.first { it.label() == "插入星标" }.config[SemanticsActions.OnClick].action!!())
            assertEquals("★原文", state.markdown)
            assertTrue(state.undo())
            assertEquals("原文", state.markdown)
        } finally {
            scene.close()
        }
    }

    @Test fun englishOutlineDoesNotChangeSource() {
        val state = MarkdownEditorState("demo", "中文😀").apply { outlineVisible = true }
        val scene = ImageComposeScene(640, 480) {
            ProvideMarkdownLanguage(MarkdownLanguage.English) { MarkdownEditor(state) }
        }
        try {
            scene.settle()
            assertTrue(scene.texts().any { "Close outline" in it })
            assertEquals("中文😀", state.markdown)
        } finally {
            scene.close()
        }
    }

    @Test fun darkReadingAndRetry() {
        val text = "# Title\n\n### Notes\n\n> Quote\n\n---\n\n- item\n\n![leaf](demo://image)"
        var count = 0
        val host = object : MarkdownResourceHost {
            override suspend fun loadImage(resource: MarkdownResource): ImageBitmap? {
                if (++count == 1) return null
                return ImageBitmap(50, 50)
            }
            override fun open(resource: MarkdownResource) = Unit
        }
        val scene = ImageComposeScene(640, 480) {
            ProvideMarkdownTheme(MarkdownTheme.Dark) {
                MarkdownViewer(text, Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF172127)), resourceHost = host)
            }
        }
        try {
            scene.settle()
            scene.save("reader-dark")
            val button = scene.semanticsOwners.first().rootSemanticsNode.nodes().first {
                it.config.getOrNull(SemanticsProperties.Text)?.any { t -> "点击重试" in t.text } == true &&
                    SemanticsActions.OnClick in it.config
            }
            assertTrue(button.config[SemanticsActions.OnClick].action!!())
            scene.settle()
            assertEquals(2, count)
            assertFalse(scene.texts().any { "点击重试" in it })
        } finally {
            scene.close()
        }
    }

    @Test fun inactivePageUsesGlobalTaskOffset() {
        val prefix = "行\n".repeat(47) + "\n"
        val raw = prefix + "- [ ] 后页\n\n" + "a".repeat(33000)
        val state = MarkdownEditorState("inactive", raw)
        val scene = ImageComposeScene(420, 1860) {
            MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW)
        }
        try {
            scene.settle()
            scene.settle()
            val task = scene.semanticsOwners.first().rootSemanticsNode.nodes().single {
                it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox
            }
            assertTrue(task.boundsInRoot.top > 1100f)
            assertTrue(task.config[SemanticsActions.OnClick].action!!())
            assertEquals(raw.replace("[ ]", "[x]"), state.markdown)
            assertEquals(0, state.selection.end)
            assertTrue(state.undo())
            assertEquals(raw, state.markdown)
        } finally {
            scene.close()
        }
    }

    @Test fun interactiveViewport() {
        val text = "- [ ] hello\n\n```java\nint i = 3;\n```\n\n![图](demo://image)\n\n" + "正文。".repeat(12000)
        val state = MarkdownEditorState("viewport", text)
        val host = object : MarkdownResourceHost {
            override suspend fun loadImage(resource: MarkdownResource) = ImageBitmap(120, 60)
            override fun open(resource: MarkdownResource) = Unit
        }
        val scene = ImageComposeScene(480, 620) {
            MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW, resourceHost = host)
        }
        try {
            scene.settle()
            scene.settle()
            scene.save("viewport8")
            val nodes = scene.semanticsOwners.first().rootSemanticsNode.nodes()
            val actions = nodes.flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            for (key in listOf("拖动调整图片宽度", "代码语言", "复制代码")) assertTrue(key in actions, actions.toString())
            val resize = nodes.single { SemanticsActions.SetProgress in it.config }
            assertTrue(resize.config[SemanticsActions.SetProgress].action!!(65f))
            assertTrue("width=65%" in state.markdown)
            assertTrue(state.undo())
            scene.settle()
            val task = scene.semanticsOwners.first().rootSemanticsNode.nodes().single { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox }
            assertTrue(task.config[SemanticsActions.OnClick].action!!())
            scene.settle()
            assertEquals(text.replace("[ ]", "[x]"), state.markdown)
            assertTrue(state.undo())
            assertEquals(text, state.markdown)
        } finally {
            scene.close()
        }
    }

    private fun SemanticsNode.nodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.nodes() }

    private fun ImageComposeScene.settle() {
        repeat(12) {
            render().close()
            Thread.sleep(24)
        }
    }

    private fun ImageComposeScene.save(name: String) {
        render().use { image ->
            val file = File("build/reports/$name.png")
            file.parentFile.mkdirs()
            image.encodeToData()!!.use { file.writeBytes(it.bytes) }
        }
    }

    private fun ImageComposeScene.texts() = semanticsOwners.first().rootSemanticsNode.nodes()
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }

    @Test
    fun readingAndSplitKeepSource() {
        val text = "# 计划\n\n**正文**\n\n```java\nint number = 1;\n```\n\n![照片](demo://image)"
        val state = MarkdownEditorState("A", text)
        var loaded = false
        val host = object : MarkdownResourceHost {
            override suspend fun loadImage(resource: MarkdownResource): ImageBitmap {
                loaded = resource.uri == "demo://image"
                return ImageBitmap(20, 20)
            }
            override fun open(resource: MarkdownResource) = Unit
        }
        val scene = ImageComposeScene(960, 600) {
            MarkdownEditor(state, mode = MarkdownEditorMode.READING, resourceHost = host)
        }
        try {
            scene.settle()
            assertFalse(state.canEdit)
            assertTrue(loaded)
            assertTrue("正文" in scene.texts(), scene.texts().toString())
            assertTrue(scene.texts().any { it.trim() == "int number = 1;" })
            assertEquals(text, state.markdown)
            scene.setContent { MarkdownEditor(state, mode = MarkdownEditorMode.SPLIT) }
            scene.settle()
            assertTrue(state.canEdit)
            assertTrue(state.applyTransaction(state.context().replace(2, 4, "新标题")))
            scene.settle()
            assertTrue("新标题" in scene.texts(), scene.texts().toString())
            assertTrue(state.undo())
            assertEquals(text, state.markdown)
        } finally {
            scene.close()
        }
    }

    @Test
    fun toggleInBothPanesAndRespectReadOnly() {
        val source = "**前文**\n\n- [ ] 任务"
        for (mode in listOf(MarkdownEditorMode.LIVE_PREVIEW, MarkdownEditorMode.SPLIT, MarkdownEditorMode.READING)) {
            val state = MarkdownEditorState("task", source)
            val scene = ImageComposeScene(900, 380) { MarkdownEditor(state, mode = mode) }
            try {
                scene.settle()
                val checkbox = scene.semanticsOwners.first().rootSemanticsNode.nodes().single {
                    it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox
                }
                if (mode == MarkdownEditorMode.READING) {
                    assertTrue(SemanticsProperties.Disabled in checkbox.config)
                } else {
                    assertTrue(checkbox.config[SemanticsActions.OnClick].action!!())
                    scene.settle()
                    assertEquals(source.replace("[ ]", "[x]"), state.markdown)
                    assertTrue(state.undo())
                    assertEquals(source, state.markdown)
                }
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun sampleModes() {
        val scene = ImageComposeScene(1220, 740) { App() }
        try {
            scene.settle()
            for ((button, name) in listOf("阅读" to "reading", "双栏" to "split", "查找和替换" to "search")) {
                val node = scene.semanticsOwners.first().rootSemanticsNode.nodes().first {
                    (it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(button) == true ||
                        it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == button } == true) &&
                        SemanticsActions.OnClick in it.config
                }
                assertTrue(node.config[SemanticsActions.OnClick].action!!())
                scene.settle()
                scene.save(name)
            }
        } finally {
            scene.close()
        }
    }
}
