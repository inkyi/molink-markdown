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

private fun modes(ui: MarkdownLanguage) = mapOf(
    MarkdownEditorMode.SOURCE to ui.text("源码", "Source"),
    MarkdownEditorMode.LIVE_PREVIEW to ui.text("即时", "Live"),
    MarkdownEditorMode.READING to ui.text("阅读", "Read"),
    MarkdownEditorMode.SPLIT to ui.text("双栏", "Split"),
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

fun sampleOptions(ui: MarkdownLanguage) = MarkdownOptions(
    extraTools = listOf(MarkdownTool("★", ui.text("插入星标", "Insert star")) {
        replace(selection.start, selection.end, "★")
    }),
    slashCommands = listOf(CompletionItem(ui.text("star 星标", "star"), "★ ")),
)

enum class SaveStatus { Saved, Unsaved, Failed }

@Composable
fun App() = SampleEditor(rememberMarkdownEditorState("field-notes", example))

@Composable
fun FileApp(session: DocumentSession, status: SaveStatus?, save: () -> Unit) {
    SampleEditor(session.editor, session.id) { ui ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(enabled = !session.busy, onClick = save) { Text(ui.text("保存", "Save")) }
            if (session.editor.interruptedDraft != null) {
                TextButton(enabled = !session.busy, onClick = { session.acceptInterruptedDraft() }) {
                    Text(ui.text("保留中断的组词", "Keep interrupted input"))
                }
            }
            Text(when {
                session.busy -> ui.text("保存中", "Saving")
                status == SaveStatus.Failed -> ui.text("保存失败，草稿仍在窗口中", "Save failed. Draft retained.")
                status == SaveStatus.Unsaved -> ui.text("尚有草稿或文件已变更，请检查", "Check pending edits or external changes.")
                session.dirty -> ui.text("未保存", "Unsaved")
                status == SaveStatus.Saved -> ui.text("已保存", "Saved")
                else -> ui.text("自动保存", "Autosave")
            }, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun SampleEditor(
    state: MarkdownEditorState,
    fileName: String? = null,
    fileControls: @Composable (MarkdownLanguage) -> Unit = {},
) {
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
    var ui by remember { mutableStateOf(MarkdownLanguage.Chinese) }
    val modes = modes(ui)
    var message by remember { mutableStateOf<String?>(null) }
    var csv by remember { mutableStateOf<String?>(null) }
    // 文件模式不写入仅在本次运行有效的内存资源引用。
    val host = remember(fileName) {
        if (fileName == null) SampleResources({ ui }, { message = it }, { csv = it }) else null
    }
    var enabled by remember { mutableStateOf(true) }
    var smartPaste by remember { mutableStateOf(false) }
    val pasteOptions = remember { MarkdownSmartPaste() }
    val theme = if (dark) MarkdownTheme.Dark else MarkdownTheme.Light
    val ink = theme.colors
    val paper = if (dark) Color(0xFF172127) else Color(0xFFFFFEFB)
    val rail = if (dark) Color(0xFF101A20) else Color(0xFFF0F4F1)
    val toolbar = remember(ui) { sampleToolbar(ui) { message = it } }
    val options = remember(ui) { sampleOptions(ui) }
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        csv?.let { content ->
            AlertDialog(
                onDismissRequest = { csv = null },
                title = { Text(ui.text("观察表.csv", "observations.csv")) },
                text = { Text(content, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) },
                confirmButton = { TextButton(onClick = { csv = null }) { Text(ui.text("关闭", "Close")) } },
            )
        }
        CompositionLocalProvider(
            LocalMarkdownOptions provides options,
            LocalMarkdownSmartPaste provides pasteOptions.takeIf { smartPaste },
            LocalMarkdownToolbarGroups provides toolbar,
        ) {
            ProvideMarkdownLanguage(ui) {
                ProvideMarkdownTheme(theme) {
                    Column(Modifier.fillMaxSize().background(rail).safeDrawingPadding().imePadding()) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("M↓", color = Color.White, fontWeight = FontWeight.Bold,
                                modifier = Modifier.background(Color(0xFF006D65), RoundedCornerShape(7.dp)).padding(6.dp))
                            val width = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width
                            if (width > with(androidx.compose.ui.platform.LocalDensity.current) { 600.dp.roundToPx() }) {
                                Text(fileName ?: ui.text("  手记.md", "  Notes.md"), Modifier.weight(1f), maxLines = 1, color = ink.text, fontWeight = FontWeight.SemiBold)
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
                                        Text(if (enabled) ui.text("无样式", "Plain") else ui.text("高亮", "Highlight"), color = ink.accent)
                                    }
                                } else {
                                    TextButton(onClick = { state.outlineVisible = !state.outlineVisible }) { Text(ui.text("大纲", "Outline"), color = ink.accent) }
                                    TextButton(onClick = { state.search.open() }) { Text(ui.text("查找", "Find"), color = ink.accent) }
                                }
                                TextButton(onClick = {
                                    message = null
                                    ui = if (ui == MarkdownLanguage.English) MarkdownLanguage.Chinese else MarkdownLanguage.English
                                }) { Text(ui.text("EN", "中文"), color = ink.accent) }
                                if (!reading) TextButton(onClick = { smartPaste = !smartPaste }) {
                                    val label = ui.text("智能粘贴", "Smart paste")
                                    Text(if (smartPaste) "✓ $label" else label, color = ink.accent)
                                }
                            }
                            TextButton(onClick = { dark = !dark }) { Text(if (dark) ui.text("浅色", "Light") else ui.text("深色", "Dark"), color = ink.accent) }
                        }
                        fileControls(ui)
                        if (!reading) Box(Modifier.fillMaxWidth().background(paper), contentAlignment = Alignment.Center) {
                            CompositionLocalProvider(LocalMarkdownResourceOptions provides (host?.options ?: MarkdownResourceOptions())) {
                                MarkdownToolbar(state, Modifier.widthIn(max = 820.dp).fillMaxWidth().padding(horizontal = 12.dp), ink)
                            }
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
                                state.editingTable -> ui.text("表格草稿 · 应用后写入正文", "Table draft · Apply to commit")
                                state.composition != null -> ui.text("正在组词", "Composing")
                                !reading && !state.selection.collapsed -> {
                                    val selected = state.selection
                                    val count = remember(state.markdown, selected) {
                                        val text = state.markdown
                                        (selected.min until selected.max).count { !text[it].isLowSurrogate() }
                                    }
                                    ui.text("已选 $count 个字符", "$count characters selected")
                                }
                                !reading && state.largeDocument -> ui.text("大文档 · 分段编辑", "Large document · Paged")
                                !reading && state.limitedHighlighting -> ui.text("大文档 · 光标附近高亮", "Large document · Local highlights")
                                else -> message ?: fileName ?: ui.text("示例 · 仅在内存中编辑", "Demo · In memory only")
                            }
                            Text(status, Modifier.weight(1f), maxLines = 1, color = ink.muted, fontSize = 12.sp)
                            val lines = remember(state.snapshot) { state.snapshot.text.count { it == '\n' } + 1 }
                            Text(ui.text("$lines 行   ·   ${modes[mode]}", "$lines lines   ·   ${modes[mode]}"), color = ink.muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
