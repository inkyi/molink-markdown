package com.inkyi.markdown.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.*
import androidx.compose.ui.graphics.Color
import com.inkyi.markdown.core.SourceRange
import com.inkyi.markdown.parser.*

/** 解析可以滞后于输入。只投影未改变的区间，所有交互仍使用原始语法节点校验版本。 */
internal class PageIndex(val syntax: MarkdownSyntax) {
    val hasImages = syntax.spans.any { it.resource?.image == true }
    private val fences = syntax.spans.filter { it.fenceBody != null }

    fun parts(start: Int, end: Int): List<SyntaxSpan> {
        val previous = fences.binarySearchBy(start) { it.range.start }
        val outer = if (previous < 0) fences.getOrNull(-previous - 2) else null
        val spans = syntax.blockSpans(SourceRange(start, end))
        return if (outer != null && outer.range.endExclusive > start) listOf(outer) + spans else spans
    }
}

/** 光标只提供候选边界，必须核对两侧文字，不能把移动光标、撤销或多点替换误当作单次插入。 */
internal class PageDelta(old: String, text: String, caret: Int = -1) {
    val prefix: Int
    val suffix: Int

    init {
        val delta = text.length - old.length
        val start = caret - maxOf(0, delta)
        val stop = caret - delta
        if (old == text) {
            prefix = old.length
            suffix = old.length
        } else if (delta != 0 && start >= 0 && stop <= old.length &&
            old.regionMatches(0, text, 0, start) &&
            old.regionMatches(stop, text, caret, old.length - stop)
        ) {
            prefix = start
            suffix = stop
        } else {
            var left = 0
            while (left < minOf(text.length, old.length) && old[left] == text[left]) left++
            var right = old.length
            while (right > left && right + delta > left && old[right - 1] == text[right + delta - 1]) right--
            prefix = left
            suffix = right
        }
    }
}

internal class PageSource(val index: PageIndex, val text: String, caret: Int = -1) {
    val syntax = index.syntax
    private val delta = text.length - syntax.source.text.length
    val change = PageDelta(syntax.source.text, text, caret)

    fun page(begin: Int, end: Int, live: Boolean, images: Boolean, colors: MarkdownColors,
        selection: TextRange? = null, ime: TextRange? = null): PageVisual {
        val raw = text.substring(begin, end)
        val prefix = change.prefix
        val suffix = change.suffix
        val from = if (begin <= prefix) begin else maxOf(prefix, begin - delta)
        val to = if (end <= prefix) end else maxOf(suffix, end - delta)
        val parts = index.parts(from, to).mapNotNull { span ->
            val r = span.range
            val body = span.fenceBody
            val range = when {
                r.endExclusive <= prefix -> r
                r.start >= suffix -> SourceRange(r.start + delta, r.endExclusive + delta)
                body != null && body.start <= prefix && body.endExclusive >= suffix ->
                    SourceRange(r.start, r.endExclusive + delta)
                else -> return@mapNotNull null
            }
            if (range.start >= end || range.endExclusive <= begin) return@mapNotNull null
            if (body == null && (range.start < begin || range.endExclusive > end)) return@mapNotNull null
            span to range
        }
        val grids = if (live) syntax.visibleTables(text, selection, ime, begin, end, change) else emptyMap()
        val slots = if (live && images) parts.mapNotNull { (span, range) ->
            val ref = span.resource?.takeIf { it.image } ?: return@mapNotNull null
            if (grids.keys.any { range.start in it.start until it.endExclusive }) return@mapNotNull null
            imageSlot(text, range, ref, span.widthPercent, selection, ime, end) { it - begin }
        } else emptyList()
        val result = PageVisual(syntax, slots)
        result.tables = grids.positionTables { result.display(it - begin) }
        var builder = AnnotatedString.Builder()
        var pos = 0
        for (slot in slots) {
            builder.append(raw.substring(pos, slot.offset))
            builder.append(slot.space)
            pos = slot.offset
        }
        builder.append(raw.substring(pos))
        if (result.tables.isNotEmpty() || slots.isNotEmpty()) {
            val output = builder.toAnnotatedString().text.toCharArray()
            for (slot in slots) slot.marker?.let {
                output.fill('\u200B', result.display(it.start), result.display(it.endExclusive, true))
            }
            for (table in result.tables) {
                for (i in table.start until table.end) if (output[i] != '\n') output[i] = '\u200B'
            }
            builder = AnnotatedString.Builder(output.concatToString())
        }
        for ((span, range) in parts) {
            if (grids.keys.any { range.start >= it.start && range.endExclusive <= it.endExclusive }) continue
            val a = maxOf(0, range.start - begin)
            val b = minOf(raw.length, range.endExclusive - begin)
            val start = result.display(a)
            val stop = result.display(b, true)
            if (start >= stop) continue
            if (span.kind == SyntaxKind.TASK) {
                if (!live) continue
                result.tasks.add(span)
                if (a >= 2 && raw[a - 2] in "-*+" && raw[a - 1] == ' ') {
                    builder.addStyle(SpanStyle(color = Color.Transparent), start - 2, start)
                }
                if (raw[a + 1] != ' ') {
                    val line = raw.indexOf('\n', b).let { if (it < 0) raw.length else it }
                    if (line > b) builder.addStyle(SpanStyle(color = colors.muted), stop, result.display(line, true))
                }
            }
            if (span.fenceBody != null) {
                result.fences.add(PageFence(span, start, stop, range.start >= begin, range.endExclusive <= end))
            }
            builder.addStyle(span.style(colors), start, stop)
        }
        result.output = builder.toAnnotatedString()
        return result
    }
}

internal data class PageFence(val span: SyntaxSpan, val start: Int, val end: Int, val opening: Boolean, val closing: Boolean)

internal class PageVisual(val syntax: MarkdownSyntax, val slots: List<ImageSlot>) {
    var tables: List<LiveTable> = emptyList()
    val tasks = mutableListOf<SyntaxSpan>()
    val fences = mutableListOf<PageFence>()
    lateinit var output: AnnotatedString

    fun display(offset: Int, ending: Boolean = false) = offset + slots.sumOf {
        if (it.offset < offset || !ending && it.offset == offset) it.space.length else 0
    }

    fun source(offset: Int): Int {
        var pos = offset
        for (slot in slots) {
            if (pos <= slot.offset) break
            pos = maxOf(slot.offset, pos - slot.space.length)
        }
        return pos
    }

    fun applyTo(buffer: TextFieldBuffer) {
        buffer.reserveImages(slots)
        tables.forEach { buffer.reserveTable(it) }
        for (style in output.spanStyles) buffer.addStyle(style.item, style.start, style.end)
    }
}

@Composable
internal fun BoxScope.PageControls(page: PageVisual?, layout: TextLayoutResult?, state: MarkdownEditorState,
    colors: MarkdownColors, locked: Boolean, live: Boolean, host: MarkdownResourceHost?, foreground: Boolean) {
    if (layout == null || page == null || layout.layoutInput.text.text != page.output.text) return
    val syntax = page.syntax
    CodePanels(layout, 0, layout.size.height, syntax, state, colors, foreground, locked, live, page.fences)
    if (!foreground) return
    if (page.tables.isNotEmpty()) LiveTables(page.tables, layout, state, syntax, colors, locked)
    TaskControls(layout, syntax, page.tasks, state.takeUnless { locked }, colors)
    if (host != null && page.slots.isNotEmpty()) {
        InlineImages(page.slots, layout, 0, layout.size.height, host, state, syntax, colors)
    }
}
