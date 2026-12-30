package com.inkyi.markdown.compose

import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import com.inkyi.markdown.parser.*

@Immutable
data class MarkdownColors(
    val text: Color = Color(0xFF222D38),
    val accent: Color = Color(0xFF006D65),
    val muted: Color = Color(0xFF64717F),
    val code: Color = Color(0xFF933C28),
    val codeBackground: Color = Color(0xFFF7EFE8),
)

internal fun TextFieldBuffer.highlight(
    syntax: MarkdownSyntax,
    colors: MarkdownColors,
    mode: MarkdownEditorMode = MarkdownEditorMode.SOURCE,
    composition: TextRange? = null,
    showCaret: Boolean = true,
    slots: List<ImageSlot> = emptyList(),
    tables: List<LiveTable> = emptyList(),
) {
    val spans = syntax.editorSpans(asCharSequence(), selection.end)
    val folds = if (mode == MarkdownEditorMode.LIVE_PREVIEW && syntax.spans.size <= DENSE_SPAN_LIMIT) {
        FoldMap(spans, selection.takeUnless { !showCaret && it.collapsed }, composition)
    } else null
    folds?.hidden?.asReversed()?.forEach { delete(it.start, it.endExclusive) }
    reserveImages(slots)
    tables.forEach { reserveTable(it) }
    val offsets = ImageOffsets(slots)
    fun displayOffset(value: Int, ending: Boolean) = offsets.display(folds?.offset(value) ?: value, ending)
    // 在其他段组词时保留未改变的任务框，不让列表在源码和控件间跳动。
    val tasks = folds != null &&
        spans.count { it.kind == SyntaxKind.TASK } == syntax.spans.count { it.kind == SyntaxKind.TASK } &&
        (composition == null || spans.none { it.kind == SyntaxKind.TASK &&
            it.range.start < composition.max && it.range.endExclusive > composition.min })
    for (span in spans) {
        val (kind, range) = span
        if (tables.any { range.start >= it.range.start && range.endExclusive <= it.range.endExclusive }) continue
        if (kind == SyntaxKind.TASK && !tasks) continue
        if (kind != SyntaxKind.CODE && composition != null && range.start < composition.max && range.endExclusive > composition.min) continue
        val start = displayOffset(range.start, false)
        val end = displayOffset(range.endExclusive, true)
        if (start >= end) continue
        if (kind == SyntaxKind.TASK) {
            if (start >= 2 && charAt(start - 2) in "-*+" && charAt(start - 1) == ' ') {
                addStyle(SpanStyle(color = Color.Transparent), start - 2, start)
            }
            if (charAt(start + 1) != ' ') {
                val last = asCharSequence().indexOf('\n', end).let { if (it < 0) length else it }
                if (last > end) addStyle(SpanStyle(color = colors.muted), end, last)
            }
        }
        val style = span.style(colors)
        addStyle(style, start, end)
    }
}

internal fun SyntaxSpan.style(colors: MarkdownColors): SpanStyle = when (kind) {
    SyntaxKind.LIST_MARK -> SpanStyle(colors.accent, fontWeight = FontWeight.Medium)
    SyntaxKind.RULE -> SpanStyle(colors.muted, letterSpacing = 0.15.em)
    SyntaxKind.TITLE -> SpanStyle(colors.accent, 1.55.em, fontWeight = FontWeight.Bold)
    SyntaxKind.HEADING -> SpanStyle(if (headingLevel > 3) colors.text else colors.accent,
        when (headingLevel) {
            3 -> 1.12.em
            4 -> 1.06.em
            5, 6 -> 1.em
            else -> 1.2.em
        }, fontWeight = if (headingLevel == 6) FontWeight.Medium else FontWeight.Bold)
    SyntaxKind.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
    SyntaxKind.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
    SyntaxKind.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
    SyntaxKind.LINK -> SpanStyle(colors.accent, textDecoration = TextDecoration.Underline)
    SyntaxKind.CODE -> SpanStyle(colors.text, fontFamily = FontFamily.Monospace, background = colors.codeBackground)
    SyntaxKind.TASK -> taskStyle
    SyntaxKind.QUOTE -> SpanStyle(colors.muted, background = colors.accent.copy(alpha = 0.055f))
    SyntaxKind.KEYWORD -> SpanStyle(colors.accent, fontWeight = FontWeight.Bold)
    SyntaxKind.STRING -> SpanStyle(colors.code)
    SyntaxKind.NUMBER -> SpanStyle(colors.text, fontWeight = FontWeight.Bold)
    SyntaxKind.COMMENT -> SpanStyle(colors.muted, fontStyle = FontStyle.Italic)
}
