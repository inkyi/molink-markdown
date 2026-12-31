package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.SourceRange
import com.inkyi.markdown.parser.MarkdownSyntax

// 仅折叠独立标题块，引用、列表或代码内部的标记不能截断其外层块。
internal fun MarkdownSyntax.sections(): Map<Int, SourceRange> {
    val ends = blocks.associate { it.start to it.endExclusive }
    val result = mutableMapOf<Int, SourceRange>()
    val next = IntArray(7) { source.text.length }
    for (heading in headings.asReversed()) {
        val end = ends[heading.offset] ?: continue
        val body = source.text.indexOf('\n', end - 1).let { if (it < 0) source.text.length else it + 1 }
        val stop = next[heading.level]
        if (body < stop && (body until stop).any { !source.text[it].isWhitespace() })
            result[heading.offset] = SourceRange(body, stop)
        for (level in heading.level..6) next[level] = heading.offset
    }
    return result
}

private fun SourceRange.touches(selection: TextRange, length: Int): Boolean =
    selection.max >= start && (selection.min < endExclusive || endExclusive == length)

internal fun MarkdownEditorState.toggleSection(syntax: MarkdownSyntax, range: SourceRange): Boolean {
    if (!canNavigate || syntax.source != snapshot || syntax.source.text != markdown) return false
    if (range in collapsed) collapsed -= range
    else {
        if (range.touches(selection, markdown.length)) {
            if (!selection.collapsed) return false
            val at = markdown.lastIndexOf('\n', range.start - 1)
            inputState.edit { selection = TextRange(if (markdown.getOrNull(at - 1) == '\r') at - 1 else at) }
        }
        collapsed = (collapsed + range).sortedBy { it.start }
    }
    return true
}

internal fun MarkdownEditorState.reveal(range: TextRange) {
    if (collapsed.isEmpty()) return
    val length = markdown.length
    collapsed = collapsed.filterNot { it.touches(range, length) }
}

internal fun MarkdownEditorState.hiddenSections(): List<SourceRange> {
    if (collapsed.isEmpty()) return emptyList()
    val text = markdown
    if (text != snapshot.text) return emptyList()
    return buildList {
        for (range in collapsed) {
            if (range.start < (lastOrNull()?.endExclusive ?: 0)) continue
            if (!range.touches(selection, text.length)) add(range)
        }
    }
}

// 将隐藏区从分页索引中移除，保留每个可见段的原文终点。活动输入框不可跨过隐藏区。
internal class SectionPages(val starts: List<Int>, val gaps: Map<Int, Int>, val length: Int) {
    fun stop(index: Int) = gaps[index] ?: starts.getOrNull(index + 1) ?: length
}

internal fun sectionPages(pages: List<Int>, ranges: List<SourceRange>, length: Int): SectionPages {
    if (ranges.isEmpty()) return SectionPages(pages, emptyMap(), length)
    val starts = mutableListOf<Int>()
    val gaps = mutableMapOf<Int, Int>()
    var i = 0
    for (range in ranges) {
        while (i < pages.size && pages[i] < range.start) starts.add(pages[i++])
        gaps[starts.lastIndex] = range.start
        while (i < pages.size && pages[i] <= range.endExclusive) i++
        if (range.endExclusive < length) starts.add(range.endExclusive)
    }
    while (i < pages.size) starts.add(pages[i++])
    return SectionPages(starts, gaps, length)
}
