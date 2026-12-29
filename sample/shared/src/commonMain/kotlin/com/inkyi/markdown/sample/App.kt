package com.inkyi.markdown.sample

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkyi.markdown.compose.*
import com.inkyi.markdown.parser.*
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.launch

private val modes = mapOf(
    MarkdownEditorMode.SOURCE to "源码",
    MarkdownEditorMode.LIVE_PREVIEW to "即时",
    MarkdownEditorMode.READING to "阅读",
    MarkdownEditorMode.SPLIT to "双栏",
)

private val example = """
    # 林间观察手记

    > 雨停以后，溪水的声音比平时更近。

    ## 清晨 · 山径
    在 **银杏树** 下发现一枚 *浅绿色* 的叶芽。
    用 `macro` 模式拍照，记录 [观察地点](https://example.org)。

    ## 下一次出发
    - [x] 整理 ~~上周~~ 今天的照片
    - [ ] 带上手绘地图和铅笔

    ```kotlin
    val weather = "雨后初晴"
    ```
""".trimIndent()

@Composable
fun App() {
    val state = rememberMarkdownEditorState("field-notes", example)
    LaunchedEffect(state) {
        state.completionProvider = CompletionProvider { request ->
            val names = if (request.trigger == "@") listOf("小林", "观察员") else listOf("林间观察手记", "溪流记录")
            names.filter { it.contains(request.query) }.map {
                CompletionItem(it, if (request.trigger == "@") "@$it " else "[[$it]]")
            }
        }
    }
    var dark by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(MarkdownEditorMode.LIVE_PREVIEW) }
    val reading = mode == MarkdownEditorMode.READING
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("示例 · 仅在内存中编辑") }
    val host = remember {
        object : MarkdownImageHost {
            private val images = mutableMapOf<String, ImageBitmap>()
            override suspend fun storeImages(images: List<ImageBitmap>) = images.map {
                val id = this.images.size + 1
                val uri = "demo://image/$id"
                this.images[uri] = it
                MarkdownResource("图片 $id", uri, true)
            }
            override fun onImageImport(result: ImportResult) {
                message = if (result == ImportResult.INSERTED) "图片已插入 · 仅在内存中" else "图片未插入 · $result"
            }
            override suspend fun loadImage(resource: MarkdownResource) = images[resource.uri]
            override fun open(resource: MarkdownResource) {
                message = "资源 · " + resource.label
            }
        }
    }
    var enabled by remember { mutableStateOf(true) }
    val theme = if (dark) MarkdownTheme.Dark else MarkdownTheme.Light
    val ink = theme.colors
    val paper = if (dark) Color(0xFF172127) else Color(0xFFFFFEFB)
    val rail = if (dark) Color(0xFF101A20) else Color(0xFFF0F4F1)
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        ProvideMarkdownTheme(theme) {
            Column(Modifier.fillMaxSize().background(rail).safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("M↓", color = Color.White, fontWeight = FontWeight.Bold,
                        modifier = Modifier.background(Color(0xFF006D65), RoundedCornerShape(7.dp)).padding(6.dp))
                    val width = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width
                    if (width > with(androidx.compose.ui.platform.LocalDensity.current) { 600.dp.roundToPx() }) {
                        Text("  手记.md", Modifier.weight(1f), maxLines = 1, color = ink.text, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.weight(3f).horizontalScroll(rememberScrollState())) {
                        for ((item, title) in modes) {
                            val selected = item == mode
                            TextButton(
                                onClick = {
                                    if (state.search.visible) state.search.close()
                                    mode = item
                                },
                                enabled = state.composition == null && !state.editingTable,
                                modifier = Modifier.background(
                                    if (selected) ink.accent.copy(alpha = 0.12f) else Color.Transparent,
                                    RoundedCornerShape(8.dp),
                                ),
                            ) { Text(title, color = if (selected) ink.accent else ink.muted) }
                        }
                        if (!reading) {
                            TextButton(enabled = state.composition == null && !state.editingTable, onClick = { enabled = !enabled }) {
                                Text(if (enabled) "无样式" else "高亮", color = ink.accent)
                            }
                            TextButton(enabled = state.canEdit && !state.editingTable, onClick = {
                                scope.launch {
                                    val result = state.importResources {
                                        listOf(MarkdownResource("观察表.csv", "demo://sheet"))
                                    }
                                    message = if (result == ImportResult.INSERTED) "已插入示例附件" else "未插入附件"
                                }
                            }) { Text("示例附件", color = ink.accent) }
                        } else {
                            TextButton(onClick = { state.outlineVisible = !state.outlineVisible }) { Text("大纲", color = ink.accent) }
                            TextButton(onClick = { state.search.open() }) { Text("查找", color = ink.accent) }
                        }
                    }
                    TextButton(onClick = { dark = !dark }) { Text(if (dark) "浅色" else "深色", color = ink.accent) }
                }
                if (!reading) Box(Modifier.fillMaxWidth().background(paper), contentAlignment = Alignment.Center) {
                    MarkdownToolbar(state, Modifier.widthIn(max = 820.dp).fillMaxWidth().padding(horizontal = 12.dp), ink)
                }
                HorizontalDivider(color = ink.muted.copy(alpha = 0.18f))
                Box(Modifier.fillMaxWidth().weight(1f).background(paper), contentAlignment = Alignment.TopCenter) {
                    MarkdownEditor(
                        state, Modifier.widthIn(max = if (mode == MarkdownEditorMode.SPLIT) 1640.dp else 820.dp).fillMaxSize().padding(horizontal = if (reading) 20.dp else 12.dp, vertical = 20.dp),
                        colors = ink, syntaxHighlighting = enabled,
                        mode = mode, resourceHost = host,
                    )
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 9.dp)) {
                    val status = when {
                        state.editingTable -> "表格草稿 · 应用后写入正文"
                        state.composition != null -> "正在组词"
                        !reading && !state.selection.collapsed -> {
                            val selected = state.selection
                            val count = remember(state.markdown, selected) {
                                val text = state.markdown
                                (selected.min until selected.max).count { !text[it].isLowSurrogate() }
                            }
                            "已选 $count 个字符"
                        }
                        !reading && state.largeDocument -> "大文档 · 分段编辑"
                        !reading && state.limitedHighlighting -> "大文档 · 光标附近高亮"
                        else -> message
                    }
                    Text(status, Modifier.weight(1f), maxLines = 1, color = ink.muted, fontSize = 12.sp)
                    val lines = remember(state.markdown) { state.markdown.count { it == '\n' } + 1 }
                    Text("$lines 行   ·   ${modes[mode]}", color = ink.muted, fontSize = 12.sp)
                }
            }
        }
    }
}
