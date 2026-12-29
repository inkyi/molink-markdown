package com.inkyi.markdown.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import com.inkyi.markdown.parser.*
import kotlin.math.roundToInt

internal val taskStyle = SpanStyle(color = Color.Transparent, fontFamily = FontFamily.Monospace, fontSize = 0.95.em)

@Composable
internal fun TaskControls(
    layout: TextLayoutResult,
    syntax: MarkdownSyntax,
    parts: List<SyntaxSpan>,
    state: MarkdownEditorState?,
    colors: MarkdownColors,
    scroll: Int = 0,
    viewport: Int = layout.size.height,
) {
    val ui = LocalMarkdownLanguage.current
    val tasks = parts.filter { it.kind == SyntaxKind.TASK }
    if (tasks.isEmpty()) return
    val text = layout.layoutInput.text
    val marks = text.spanStyles.filter { it.item == taskStyle && it.end - it.start == 3 }
    if (marks.size != tasks.size) return
    val radius = with(LocalDensity.current) { 12.dp.roundToPx() }
    // 混排时中文回退字体可能增加行底留白，任务框固定在行首的标准行高内。
    val height = LocalMarkdownTheme.current.lineHeight
    val lineHeight = with(LocalDensity.current) { height.toPx() }
    for ((index, marker) in marks.withIndex()) {
        val task = tasks[index]
        val line = layout.getLineForOffset(marker.start)
        val top = layout.getLineTop(line)
        val y = top + (if (layout.layoutInput.style.lineHeight == height) lineHeight else layout.getLineBottom(line) - top) / 2 - scroll + radius / 6
        if (y < -radius || y > viewport + radius) continue
        val bullet = marker.start >= 2 && text[marker.start - 2] in "-*+•" && text[marker.start - 1] == ' '
        val x = if (bullet) layout.getBoundingBox(marker.start - 2).left + radius
            else layout.getBoundingBox(marker.start + 1).center.x
        val checked = syntax.source.text[task.range.start + 1] != ' '
        val enabled = state?.canEdit == true && state.markdown == syntax.source.text
        Box(Modifier.offset { IntOffset(x.roundToInt() - radius, y.roundToInt() - radius) }
            .size(24.dp).semantics { contentDescription = if (checked) ui.text("取消完成", "Mark incomplete") else ui.text("完成任务", "Mark complete") }
            .toggleable(checked, enabled, role = Role.Checkbox) {
                if (state != null && state.canEdit) {
                    state.context().toggleTask(syntax, task)?.let { state.applyTransaction(it) }
                }
            }, contentAlignment = Alignment.Center) {
            val shape = RoundedCornerShape(4.dp)
            Canvas(Modifier.size(17.dp).background(if (checked) colors.accent else Color.Transparent, shape)
                .border(1.5.dp, if (checked) colors.accent else colors.muted, shape)) {
                if (checked) {
                    val ink = if (colors.accent.luminance() < 0.45f) Color.White else Color.Black
                    val middle = Offset(size.width * 0.42f, size.height * 0.70f)
                    drawLine(ink, Offset(size.width * 0.21f, size.height * 0.50f), middle, 2.dp.toPx(), StrokeCap.Round)
                    drawLine(ink, middle, Offset(size.width * 0.8f, size.height * 0.30f), 2.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}
