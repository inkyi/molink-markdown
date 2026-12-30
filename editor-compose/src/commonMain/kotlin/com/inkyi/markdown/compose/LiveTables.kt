package com.inkyi.markdown.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.*
import com.inkyi.markdown.core.SourceRange
import com.inkyi.markdown.parser.*
import kotlin.math.roundToInt

internal data class LiveTable(val range: SourceRange, val table: MarkdownTable, val start: Int, val end: Int)

internal fun MarkdownSyntax.visibleTables(text: String, selection: TextRange?, ime: TextRange?,
    begin: Int = 0, end: Int = text.length, change: PageDelta? = null): Map<SourceRange, MarkdownTable> {
    if (tables.isEmpty()) return emptyMap()
    val delta = text.length - source.text.length
    val edits = change ?: PageDelta(source.text, text)
    // 等待异步解析时只保留修改区域之外、行边界仍完整的表格。
    return buildMap {
        for ((old, table) in tables) {
            val range = when {
                old.endExclusive <= edits.prefix -> old
                old.start >= edits.suffix -> SourceRange(old.start + delta, old.endExclusive + delta)
                else -> continue
            }
            if (range.start < begin || range.endExclusive > end) continue
            if (range.start > 0 && text[range.start - 1] != '\n') continue
            if (range.endExclusive < text.length && text[range.endExclusive] !in "\r\n") continue
            fun touches(r: TextRange?) = r != null && r.min <= range.endExclusive && r.max >= range.start
            if (!touches(selection) && !touches(ime)) put(range, table)
        }
    }
}

internal fun Map<SourceRange, MarkdownTable>.positionTables(offset: (Int) -> Int) =
    map { (range, table) -> LiveTable(range, table, offset(range.start), offset(range.endExclusive)) }

internal fun List<ImageSlot>.outsideTables(tables: Map<SourceRange, MarkdownTable>) =
    if (tables.isEmpty()) this else filterNot { image ->
        tables.keys.any { image.range.start in it.start until it.endExclusive }
    }

// 逐行占位，保留换行和折叠后的 UTF-16 长度，后续图片与样式无需二次偏移。
internal fun TextFieldBuffer.reserveTable(table: LiveTable) {
    var start = table.start
    for (i in start..table.end) {
        if (i == table.end || charAt(i) == '\n') {
            if (i > start) replace(start, i, "\u200B".repeat(i - start))
            start = i + 1
        }
    }
}

@Composable
internal fun LiveTables(tables: List<LiveTable>, layout: TextLayoutResult,
    state: MarkdownEditorState, syntax: MarkdownSyntax, colors: MarkdownColors, locked: Boolean,
    editorScroll: ScrollState? = null) {
    val scroll = editorScroll?.value ?: 0
    val viewport = editorScroll?.viewportSize ?: layout.size.height
    // 普通模式下网格与输入框互为兄弟节点，命中表格时共享正文的纵向滚动状态。
    // 分页模式已有父级 LazyColumn 处理纵向滚动。
    val vertical = if (editorScroll == null) Modifier
        else Modifier.scrollable(editorScroll, Orientation.Vertical, reverseDirection = true)
    val text = layout.layoutInput.text.text
    val density = LocalDensity.current
    val editable = !locked && state.markdown == syntax.source.text
    for ((range, table, start, end) in tables) {
        if (end > text.length || text.getOrNull(start) != '\u200B' || text.getOrNull(end - 1) != '\u200B') continue
        val top = layout.getCursorRect(start).top.roundToInt() - scroll
        val bottom = layout.getCursorRect(end - 1).bottom.roundToInt() - scroll
        if (top >= viewport || bottom <= 0 || bottom <= top) continue
        key(range.start) {
            val height = with(density) { (bottom - top).toDp() }
            val label = LocalMarkdownLanguage.current.text("编辑表格", "Edit table")
            // 表格按正文占位高度排版，外层编辑区负责滚动和裁剪，避免长表被压进一屏。
            Row(
                Modifier.offset { IntOffset(0, top) }
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .height(height)
                    .then(vertical)
                    .horizontalScroll(rememberScrollState()),
            ) {
                for ((j, mark) in table.separators.withIndex()) {
                    Column(Modifier.width(IntrinsicSize.Max).fillMaxHeight()) {
                        for ((i, row) in table.rows.withIndex()) {
                            val edit = if (!editable) Modifier else Modifier.clickable(enabled = state.canEdit, onClickLabel = label) {
                                if (state.canEdit && state.markdown == syntax.source.text && !state.editingTable) {
                                    val base = state.context()
                                    state.tableCells = TableCells(TableDraft(base, range, table)).apply { select(i, j) }
                                    state.tableBase = base
                                }
                            }
                            Box(Modifier.weight(1f).widthIn(min = 112.dp).fillMaxWidth().then(edit)
                                .cellFrame(i, colors).padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart) {
                                BasicText(row[j].replace("\\|", "|"), Modifier.fillMaxWidth(), softWrap = false,
                                    style = cellStyle(i, colors).copy(textAlign = cellAlignment(mark)))
                            }
                        }
                    }
                }
            }
        }
    }
}
