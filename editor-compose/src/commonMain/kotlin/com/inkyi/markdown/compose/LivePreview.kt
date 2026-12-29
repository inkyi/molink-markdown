package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.SourceRange
import com.inkyi.markdown.parser.MarkdownSyntax
import com.inkyi.markdown.parser.SyntaxSpan
import com.inkyi.markdown.parser.updateBlock

enum class MarkdownEditorMode { SOURCE, LIVE_PREVIEW, READING, SPLIT }

// 复用未改变的整行和当前行未改变的任务前缀。
internal fun MarkdownSyntax.unchangedSpans(text: CharSequence): List<SyntaxSpan> {
    val old = source.text
    if (text.contentEquals(old)) return spans
    val limit = minOf(old.length, text.length)
    var prefix = 0
    var i = 0
    while (i < limit && old[i] == text[i]) {
        if (old[i++] == '\n') prefix = i
    }
    var suffix = old.length
    var n = 0
    while (n < limit - prefix && old[old.lastIndex - n] == text[text.lastIndex - n]) {
        if (old[old.lastIndex - n] == '\n') suffix = old.length - n
        n++
    }
    val delta = text.length - old.length
    fun shift(range: SourceRange) = SourceRange(range.start + delta, range.endExclusive + delta)
    return spans.mapNotNull {
        when {
            it.range.endExclusive <= prefix -> it
            it.range.endExclusive < i && (it.markers.isNotEmpty() ||
                it.kind == com.inkyi.markdown.parser.SyntaxKind.TASK) -> it
            it.range.start >= suffix -> it.copy(range = shift(it.range), markers = it.markers.map(::shift))
            else -> null
        }
    }
}

internal class FoldMap(
    spans: List<SyntaxSpan>,
    selection: TextRange?,
    composition: TextRange?,
) {
    // 端点也展开，避免光标紧贴隐藏标记时误删。
    private fun SourceRange.touches(other: TextRange?) =
        other != null && other.min <= endExclusive && other.max >= start

    val hidden = spans.asSequence()
        .filterNot { it.range.touches(selection) || it.range.touches(composition) }
        .flatMap { it.markers.asSequence() }
        .sortedBy { it.start }
        .toList()

    private val removed = IntArray(hidden.size + 1).apply {
        hidden.forEachIndexed { index, range -> this[index + 1] = this[index] + range.endExclusive - range.start }
    }

    // 样式区间使用输出坐标，光标和选区映射交给 Compose 的输出变换。
    fun offset(source: Int): Int {
        var low = 0
        var high = hidden.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (hidden[mid].endExclusive <= source) low = mid + 1 else high = mid
        }
        return minOf(source, hidden.getOrNull(low)?.start ?: source) - removed[low]
    }
}

// Compose 为每次 addStyle 和 delete 跟踪变更。密集文档不能把数万个范围逐个放进入口缓冲区。
internal const val DENSE_SPAN_LIMIT = 1024
private const val WINDOW = 160

internal fun MarkdownSyntax.editorSpans(text: CharSequence, caret: Int): List<SyntaxSpan> {
    if (spans.any { it.fenceBody != null } && !text.contentEquals(source.text)) {
        val updated = updateBlock(source.edit(text.toString()), fencesOnly = true)
        if (updated != null) return updated.editorSpans(updated.source.text, caret)
    }
    if (spans.size <= DENSE_SPAN_LIMIT) return unchangedSpans(text)
    // 仅定位光标附近的样式，正文和阅读视图保留完整内容。
    val hit = spans.binarySearchBy(caret) { it.range.start }
    val center = if (hit < 0) -hit - 1 else hit
    val first = (center - WINDOW / 2).coerceIn(0, spans.size - WINDOW)
    val part = spans.subList(first, first + WINDOW)
    if (text.length != source.text.length) return emptyList()
    if (!text.contentEquals(source.text)) return emptyList()
    // 词法窗口可能从代码块中间开始。保留外层等宽字体和背景。
    val outer = spans.subList(0, first).lastOrNull {
        it.fenceBody != null && it.range.endExclusive > part.first().range.start
    }
    return if (outer == null) part else listOf(outer) + part.dropLast(1)
}
