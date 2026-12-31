package com.inkyi.markdown.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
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
                            val model = state.tableCells?.takeIf { editable && it.inline && it.draft.range == range }
                            val active = model != null && model.row == i && model.column == j
                            val edit = when {
                                active -> Modifier.border(1.dp, colors.accent)
                                !editable -> Modifier
                                else -> Modifier.clickable(enabled = state.canEdit || model != null, onClickLabel = label) {
                                    if (model != null) {
                                        if (!model.rows[model.row][model.column].composing) model.select(i, j)
                                    } else if (state.canEdit && state.markdown == syntax.source.text) {
                                        val base = state.context()
                                        state.tableCells = TableCells(TableDraft(base, range, table)).apply {
                                            inline = true
                                            select(i, j)
                                        }
                                        state.tableBase = base
                                    }
                                }
                            }
                            Box(Modifier.weight(1f).widthIn(min = 112.dp).fillMaxWidth().then(edit)
                                .cellFrame(i, colors).padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart) {
                                if (model != null && active) {
                                    InlineTableField(state, model, colors, i, j)
                                } else BasicText((model?.rows?.get(i)?.get(j)?.text ?: row[j]).tableDisplayText(), Modifier.fillMaxWidth(), softWrap = false,
                                    style = cellStyle(i, colors).copy(textAlign = cellAlignment(mark)))
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun MarkdownEditorState.finishInline(model: TableCells, apply: Boolean): Boolean {
    if (tableCells !== model || tableBase !== model.draft.base) return false
    if (apply) {
        if (model.rows.any { row -> row.any { it.composing } }) return false
        val value = MarkdownTable(model.rows.map { row -> row.map { it.text } }, model.marks)
        // 未改动时保留原有的空格、分隔符和换行。
        if (value != model.draft.table && !applyTable(model.draft, value)) return false
    }
    tableCells = null
    tableBase = null
    return true
}

@Composable
private fun InlineTableField(state: MarkdownEditorState, model: TableCells, colors: MarkdownColors, i: Int, j: Int) {
    val field = model.rows[i][j].field()
    val focus = remember { FocusRequester() }
    BasicTextField(field, Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent {
        if (it.type != KeyEventType.KeyDown || field.composition != null) return@onPreviewKeyEvent false
        when (it.key) {
            Key.Tab -> model.moveCell(if (it.isShiftPressed) -1 else 1)
            Key.Enter, Key.NumPadEnter -> state.finishInline(model, true)
            Key.Escape -> state.finishInline(model, false)
            else -> return@onPreviewKeyEvent false
        }
        true
    }, lineLimits = TextFieldLineLimits.SingleLine, textStyle = cellStyle(i, colors),
        cursorBrush = SolidColor(colors.accent))
    LaunchedEffect(field) { focus.requestFocus() }
}

@Composable
internal fun InlineTableActions(state: MarkdownEditorState, model: TableCells, colors: MarkdownColors) {
    val ui = LocalMarkdownLanguage.current
    val ready = !model.rows[model.row][model.column].composing
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        val grid = ui.text("网格编辑", "Edit grid")
        Tool(grid, grid, colors, ready) { model.inline = false }
        Tool(ui.text("取消", "Cancel"), ui.text("取消表格", "Cancel table edit"), colors, true) {
            state.finishInline(model, false)
        }
        Tool(ui.text("应用", "Apply"), ui.text("应用表格", "Apply table"), colors, ready) {
            state.finishInline(model, true)
        }
    }
}
