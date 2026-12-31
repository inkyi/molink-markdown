package com.inkyi.markdown.sample

import androidx.compose.ui.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.*
import com.inkyi.markdown.compose.*
import com.inkyi.markdown.parser.*
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class PreviewTest {
    @Test fun attachmentFeedbackFollowsSampleLanguage() {
        val scene = ImageComposeScene(1220, 740) { App() }
        try {
            scene.settle()
            for (label in listOf("EN", "Insert", "Insert attachment")) {
                val button = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }.first {
                    SemanticsActions.OnClick in it.config &&
                        (it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true ||
                            it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true)
                }
                assertTrue(button.config[SemanticsActions.OnClick].action!!())
                scene.settle()
            }
            assertTrue("Inserted · In memory only" in scene.texts(), scene.texts().toString())
        } finally {
            scene.close()
        }
    }


    @Test fun imagesAlignWithLeftEdgeOfEachPane() {
        val host = object : MarkdownResourceHost {
            override suspend fun loadImage(resource: MarkdownResource) = ImageBitmap(80, 160).also {
                Canvas(it).drawRect(0f, 0f, 80f, 160f, Paint().apply { color = Color.Red })
            }
            override fun open(resource: MarkdownResource) = Unit
        }
        for (mode in listOf(MarkdownEditorMode.LIVE_PREVIEW, MarkdownEditorMode.READING, MarkdownEditorMode.SPLIT)) {
            val state = MarkdownEditorState("left", "![photo](demo://a)\n\n![half](demo://b \"width=50%\")")
            val scene = ImageComposeScene(960, 820) {
                MarkdownEditor(state, mode = mode, resourceHost = host)
            }
            try {
                scene.settle()
                val nodes = scene.semanticsOwners.first().rootSemanticsNode.nodes()
                fun bounds(name: String) = nodes.single {
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true
                }.boundsInRoot
                val photo = bounds("photo")
                val half = bounds("half")
                if (mode == MarkdownEditorMode.LIVE_PREVIEW) {
                    assertEquals(8f, photo.left, 1f)
                    val handle = nodes.first { SemanticsActions.SetProgress in it.config }.boundsInRoot
                    assertEquals(photo.right, handle.center.x, 1f)
                }
                assertEquals(photo.left, half.left, 1f)
                scene.render().use { frame ->
                    val pixels = frame.toComposeImageBitmap().toPixelMap()
                    for (box in listOf(photo, half)) {
                        assertEquals(Color.Red, pixels[box.left.toInt() + 2, box.center.y.toInt()], mode.name)
                    }
                }
            } finally {
                scene.close()
            }
        }
    }

    @OptIn(InternalComposeUiApi::class)
    @Test fun insertImageSwitchesBetweenPreviewAndEditableSource() {
        val scene = ImageComposeScene(960, 640) { App() }
        fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
        fun click(label: String) {
            val node = nodes().first {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true &&
                    SemanticsActions.OnClick in it.config
            }
            assertTrue(node.config[SemanticsActions.OnClick].action!!())
            scene.settle()
        }
        fun displayed(): String {
            val field = nodes().first { SemanticsActions.SetText in it.config }
            val layout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            assertTrue(field.config[SemanticsActions.GetTextLayoutResult].action!!(layout))
            return layout.single().layoutInput.text.text
        }
        try {
            scene.settle()
            val field = nodes().first { SemanticsActions.SetText in it.config }
            assertTrue(field.config[SemanticsActions.SetText].action!!(androidx.compose.ui.text.AnnotatedString("")))
            scene.settle()
            click("插入")
            click("插入图片")
            scene.settle()
            scene.save("insert-image-live")
            assertTrue(nodes().any { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("山间日出") == true })
            assertFalse("demo://sunrise" in displayed(), displayed())
            val raw = "![山间日出](<demo://sunrise>)"
            fun hasImage() = nodes().any {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("山间日出") == true
            }
            fun arrow(key: Key) {
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
                scene.settle()
            }
            click("山间日出")
            assertEquals(raw, displayed())
            assertFalse(hasImage())
            scene.save("insert-image-edit")
            val input = nodes().first { SemanticsActions.SetText in it.config }
            assertTrue(input.config[SemanticsActions.InsertTextAtCursor].action!!(androidx.compose.ui.text.AnnotatedString("新")))
            scene.settle()
            val edited = "![新山间日出](<demo://sunrise>)"
            assertEquals(edited, displayed())
            assertTrue(input.config[SemanticsActions.SetSelection].action!!(edited.length, edited.length, true))
            scene.settle()
            assertFalse("sunrise" in displayed())
            click("撤销")
            scene.settle()
            val restored = nodes().first { SemanticsActions.SetText in it.config }
            assertTrue(restored.config[SemanticsActions.SetSelection].action!!(raw.length, raw.length, true))
            scene.settle()
            assertTrue(hasImage())
            arrow(Key.DirectionLeft)
            assertEquals(raw, displayed())
            arrow(Key.DirectionRight)
            assertTrue(hasImage())
            val start = nodes().first { SemanticsActions.SetText in it.config }
            assertTrue(start.config[SemanticsActions.SetSelection].action!!(0, 0, true))
            scene.settle()
            arrow(Key.DirectionRight)
            assertEquals(raw, displayed())
            arrow(Key.DirectionLeft)
            assertTrue(hasImage())
            val source = nodes().first {
                it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "源码" } == true &&
                    SemanticsActions.OnClick in it.config
            }
            assertTrue(source.config[SemanticsActions.OnClick].action!!())
            scene.settle()
            assertEquals("![山间日出](<demo://sunrise>)", displayed())
            click("撤销")
            assertEquals("", displayed())
        } finally {
            scene.close()
        }
    }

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

    @Test fun foldingSurvivesViewChangesAndSearchRevealsContents() {
        val raw = "# Alpha\n\nsecret\n\n## Nested\n\ndetail\n\n# Beta\n\nvisible"
        val state = MarkdownEditorState("fold", raw).apply { outlineVisible = true }
        val mode = androidx.compose.runtime.mutableStateOf(MarkdownEditorMode.LIVE_PREVIEW)
        val scene = ImageComposeScene(800, 640) {
            ProvideMarkdownLanguage(MarkdownLanguage.English) { MarkdownEditor(state, mode = mode.value) }
        }
        try {
            scene.settle()
            val button = scene.semanticsOwners.first().rootSemanticsNode.nodes().first {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Collapse Alpha") == true
            }
            assertTrue(button.config[SemanticsActions.OnClick].action!!())
            state.outlineVisible = false
            for (view in MarkdownEditorMode.entries) {
                mode.value = view
                scene.settle()
                val displayed = scene.semanticsOwners.first().rootSemanticsNode.nodes().flatMap { node ->
                    val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                    if (node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts) != true) return@flatMap emptyList<String>()
                    layouts.map { it.layoutInput.text.text }
                }.joinToString()
                assertTrue("visible" in displayed && "secret" !in displayed && "detail" !in displayed, "$view $displayed")
                assertEquals(raw, state.markdown)
                assertFalse(state.canUndo)
            }
            state.search.open()
            scene.settle()
            state.search.query = "secret"
            assertTrue(state.search.next())
            scene.settle()
            assertEquals("secret", state.markdown.substring(state.selection.min, state.selection.max))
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

    @Test fun typingBelowVisibleImageReusesBitmap() {
        val state = MarkdownEditorState("image", "![图](demo://photo)\n\n正文")
        var loads = 0
        var versionReads = 0
        val version = androidx.compose.runtime.mutableLongStateOf(1L)
        val host = object : VersionedResourceHost {
            override fun version(resource: MarkdownResource): Long {
                versionReads++
                return version.longValue
            }
            override suspend fun loadImage(resource: MarkdownResource): ImageBitmap {
                loads++
                return ImageBitmap(40, 20)
            }
            override fun open(resource: MarkdownResource) = Unit
        }
        val scene = ImageComposeScene(960, 600) {
            MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW, resourceHost = host)
        }
        try {
            scene.settle()
            assertEquals(1, loads)
            val before = versionReads
            repeat(20) {
                val end = state.markdown.length
                assertTrue(state.applyTransaction(state.context().replace(end, end, "字")))
                scene.render().close()
            }
            scene.settle()
            assertEquals(1, loads)
            assertEquals(state.markdown, state.snapshot.text)
            assertEquals(before, versionReads)
            version.longValue++
            scene.settle()
            assertEquals(2, loads)
        } finally {
            scene.close()
        }
    }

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
