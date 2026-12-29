package com.inkyi.markdown.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.*

internal expect suspend fun Clipboard.copyPlain(text: String)

@Composable
internal fun CodeActions(
    syntax: MarkdownSyntax,
    block: SyntaxSpan,
    colors: MarkdownColors,
    editor: MarkdownEditorState? = null,
    spread: Boolean = false,
    copyEnabled: Boolean = true,
) {
    val ui = LocalMarkdownLanguage.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var message by remember(block.range.start) { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val editable = editor?.canEdit == true && editor.markdown == syntax.source.text
    val language = block.language.ifEmpty { ui.text("纯文本", "Plain text") }
    Row(if (spread) Modifier.fillMaxWidth() else Modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box {
            CodeButton(language.take(12) + if (editor != null) " ▾" else "", ui.text("代码语言", "Code language"), colors, editable) { menu = true }
            if (menu && editable) Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, with(LocalDensity.current) { 27.dp.roundToPx() }),
                onDismissRequest = { menu = false },
                properties = PopupProperties(focusable = true),
            ) {
                val paper = if (colors.text.luminance() < 0.5f) Color.White else Color(0xFF26333B)
                Column(Modifier.background(paper, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.muted.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                    .padding(5.dp).verticalScroll(rememberScrollState())) {
                    for (lang in fenceLanguages) {
                        val label = lang.ifEmpty { ui.text("纯文本", "Plain text") }
                        Tool(label, ui.text("选择$label", "Select $label"), colors, true) {
                            menu = false
                            editor.context().changeLanguage(syntax, block, lang)?.let { editor.applyTransaction(it) }
                            editor.focusEditor()
                        }
                    }
                }
            }
        }
        if (spread) Spacer(Modifier.weight(1f))
        CodeButton(message.ifEmpty { ui.text("复制", "Copy") }, ui.text("复制代码", "Copy code"), colors, copyEnabled && message.isEmpty() && editor?.composition == null) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                message = try {
                    clipboard.copyPlain(syntax.codeText(block))
                    ui.text("已复制", "Copied")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    ui.text("失败", "Failed")
                }
                delay(1400)
                message = ""
            }
        }
    }
}

@Composable
private fun CodeButton(text: String, label: String, colors: MarkdownColors, enabled: Boolean, click: () -> Unit) {
    BasicText(text, Modifier.background(colors.accent.copy(alpha = 0.09f), RoundedCornerShape(5.dp))
        .semantics { contentDescription = label }
        .clickable(enabled = enabled, role = Role.Button, onClick = click)
        .padding(horizontal = 8.dp, vertical = 3.dp),
        style = TextStyle(colors.accent, 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
}

// 直接读取实际排版中的代码样式位置，折叠和图片预留行已经包含在显示坐标中。
@Composable
internal fun BoxScope.CodePanels(layout: TextLayoutResult, scroll: Int, viewport: Int, syntax: MarkdownSyntax?,
    state: MarkdownEditorState, colors: MarkdownColors, controls: Boolean, locked: Boolean, live: Boolean, page: List<PageFence>? = null) {
    val text = layout.layoutInput.text
    val styled = remember(text) {
        text.spanStyles.filter {
            it.item.fontFamily == FontFamily.Monospace &&
                (text.text.startsWith("```", it.start) || text.text.startsWith("~~~", it.start)) &&
                text.text.indexOf('\n', it.start) in it.start until it.end
        }
    }
    val blocks = if (page == null) remember(syntax) { syntax?.spans?.filter { it.fenceBody != null }.orEmpty() }
        else page.map { it.span }
    val fences = page?.map { it.start until it.end } ?: styled.map { it.start until it.end }
    if (fences.isEmpty()) return
    val density = LocalDensity.current
    for ((index, fence) in fences.withIndex()) {
        val line = layout.getLineForOffset(fence.first)
        val top = layout.getLineTop(line) - scroll
        val bottom = layout.getLineBottom(layout.getLineForOffset(fence.last)) - scroll
        if (bottom <= 0 || top >= viewport) continue
        if (!controls) {
            Canvas(Modifier.matchParentSize()) {
                val inset = 8.dp.toPx()
                val rect = Size(size.width + 2 * inset, bottom - top)
                drawRoundRect(colors.codeBackground, Offset(-inset, top), rect, CornerRadius(inset))
                drawRoundRect(colors.code.copy(alpha = 0.16f), Offset(-inset, top), rect, CornerRadius(inset),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
        } else if (syntax != null && blocks.size == fences.size) {
            if (page?.get(index)?.opening == false) continue
            val block = blocks[index]
            val divider = layout.getLineBottom(line) - scroll
            Canvas(Modifier.matchParentSize()) {
                drawLine(colors.accent.copy(alpha = 0.22f), Offset(0f, divider), Offset(size.width, divider))
            }
            val body = block.fenceBody ?: continue
            val hide = live && (locked || state.selection.min >= body.start || state.selection.max < block.range.start)
            if (!hide && layout.size.width - layout.getLineRight(line) < with(density) { 165.dp.toPx() }) continue
            if (live && page?.get(index)?.closing != false && body.endExclusive < block.range.endExclusive &&
                (locked || state.selection.max < body.endExclusive || state.selection.min > block.range.endExclusive)) {
                val last = layout.getLineForOffset(fence.last)
                val y = layout.getLineTop(last) - scroll
                val right = layout.getLineRight(last)
                if (last > line && layout.getLineLeft(last) == 0f) {
                    Box(Modifier.offset { IntOffset(0, y.toInt()) }
                        .size(with(density) { right.toDp() }, with(density) { (bottom - y).toDp() })
                        .background(colors.codeBackground))
                }
            }
            val header = if (hide) Modifier.fillMaxWidth().background(colors.codeBackground)
                .padding(start = 7.dp) else Modifier
            Box(Modifier.align(Alignment.TopEnd).offset { IntOffset(0, top.toInt()) }
                .height(with(density) { (layout.getLineBottom(line) - layout.getLineTop(line)).toDp() })
                .then(header).padding(end = 7.dp), contentAlignment = Alignment.CenterEnd) {
                CodeActions(syntax, block, colors, state.takeUnless { locked }, hide,
                    copyEnabled = syntax.source.text == state.markdown && state.composition == null)
            }
        }
    }
}
