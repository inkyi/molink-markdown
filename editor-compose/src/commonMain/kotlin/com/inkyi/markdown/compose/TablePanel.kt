package com.inkyi.markdown.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.*
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.inkyi.markdown.core.EditContext
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.*

internal class TableCells(val draft: TableDraft) {
    var rows by mutableStateOf(draft.table.rows.map { row -> row.map { TextFieldState(it) } })
    var marks by mutableStateOf(draft.table.separators)
    var row by mutableIntStateOf(0)
        private set
    var column by mutableIntStateOf(0)
        private set

    fun select(i: Int, j: Int) {
        row = i
        column = j
    }

    fun insertRow(at: Int, duplicate: Boolean = false) {
        if (at !in 1..rows.size) return
        val cells = rows[row].map { TextFieldState(if (duplicate) it.text.toString() else "") }
        rows = rows.toMutableList().apply { add(at, cells) }
        row = at
    }

    fun deleteRow() {
        if (row == 0) return
        rows = rows.filterIndexed { i, _ -> i != row }
        row = row.coerceAtMost(rows.lastIndex)
    }

    fun insertColumn(at: Int) {
        rows = rows.map { it.toMutableList().apply { add(at, TextFieldState()) } }
        marks = marks.toMutableList().apply { add(at, "---") }
        column = at
    }

    fun deleteColumn() {
        if (marks.size == 1) return
        rows = rows.map { it.toMutableList().apply { removeAt(column) } }
        marks = marks.toMutableList().apply { removeAt(column) }
        column = column.coerceAtMost(marks.lastIndex)
    }

    fun moveRow(step: Int) {
        val next = row + step
        if (row == 0 || next !in 1..rows.lastIndex) return
        rows = rows.toMutableList().apply { add(next, removeAt(row)) }
        row = next
    }

    fun moveColumn(step: Int) {
        val next = column + step
        if (next !in marks.indices) return
        rows = rows.map { it.toMutableList().apply { add(next, removeAt(column)) } }
        marks = marks.toMutableList().apply { add(next, removeAt(column)) }
        column = next
    }

    fun align(mark: String) {
        marks = marks.toMutableList().apply { set(column, mark) }
    }
}

@Composable
internal fun TablePanel(state: MarkdownEditorState, base: EditContext, colors: MarkdownColors, close: (TableDraft?, MarkdownTable?) -> Unit) {
    var failed by remember(base) { mutableStateOf(false) }
    val cells by produceState(state.tableCells, base) {
        if (value != null) return@produceState
        try {
            val entry = withContext(Dispatchers.Default) {
                parseMarkdown(base.document) { ensureActive() }.tables.entries.firstOrNull {
                    base.selection.end in it.key.start..it.key.endExclusive
                }
            }
            val draft = TableDraft(base, entry?.key, entry?.value ?: MarkdownTable())
            value = TableCells(draft).also { state.tableCells = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    val model = cells
    if (model == null) {
        BasicText(if (failed) "读取表格失败" else "正在读取表格…", style = TextStyle(colors.muted))
        Tool("取消", "取消表格", colors, true) { close(null, null) }
        return
    }
    val active = model.draft
    val rows = model.rows
    val marks = model.marks
    val stale = base.document != state.context().document || base.selection != state.context().selection
    if (stale) BasicText("正文已变化，请取消后重新打开表格", style = TextStyle(colors.code))
    val ready = !stale && rows.none { row -> row.any { it.composition != null } }
    val r = model.row
    val c = model.column
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        Tool("＋行", "添加行", colors, ready) { model.insertRow(rows.size) }
        Tool("−行", "删除当前行", colors, ready && r > 0) { model.deleteRow() }
        Tool("＋列", "添加列", colors, ready) { model.insertColumn(marks.size) }
        Tool("−列", "删除当前列", colors, ready && marks.size > 1) { model.deleteColumn() }
        Tool("取消", "取消表格", colors, true) { close(null, null) }
        Tool("应用", "应用表格", colors, ready) {
            close(active, MarkdownTable(rows.map { row -> row.map { it.text.toString() } }, marks))
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        Tool("上插行", "上方插入行", colors, ready && r > 0) { model.insertRow(r) }
        Tool("下插行", "下方插入行", colors, ready) { model.insertRow(r + 1) }
        Tool("复制行", "复制当前行", colors, ready) { model.insertRow(r + 1, true) }
        Tool("行↑", "上移行", colors, ready && r > 1) { model.moveRow(-1) }
        Tool("行↓", "下移行", colors, ready && r in 1 until rows.lastIndex) { model.moveRow(1) }
        Tool("左插列", "左侧插入列", colors, ready) { model.insertColumn(c) }
        Tool("右插列", "右侧插入列", colors, ready) { model.insertColumn(c + 1) }
        Tool("列←", "左移列", colors, ready && c > 0) { model.moveColumn(-1) }
        Tool("列→", "右移列", colors, ready && c < marks.lastIndex) { model.moveColumn(1) }
        for ((label, mark) in listOf("左对齐" to ":---", "居中" to ":---:", "右对齐" to "---:")) {
            Tool(label, label, colors, ready && marks[c] != mark) { model.align(mark) }
        }
    }
    val horizontal = rememberScrollState()
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows.size) { i ->
            Row(Modifier.horizontalScroll(horizontal)) {
                for ((j, field) in rows[i].withIndex()) key(field) {
                    val selected = i == r && j == c
                    val cell = if (selected) Modifier.border(1.dp, colors.accent) else Modifier
                    BasicTextField(field, cell.cell(i, colors).onFocusChanged {
                        if (it.isFocused) model.select(i, j)
                    }, lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = cellStyle(i, colors), cursorBrush = SolidColor(colors.accent))
                }
            }
        }
    }
}

@Composable
internal fun TableView(table: MarkdownTable, colors: MarkdownColors) {
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        for ((i, row) in table.rows.withIndex()) {
            Row {
                for ((j, cell) in row.withIndex()) {
                    val mark = table.separators[j]
                    val align = when {
                        !mark.endsWith(':') -> TextAlign.Start
                        mark.startsWith(':') -> TextAlign.Center
                        else -> TextAlign.End
                    }
                    BasicText(cell.replace("\\|", "|"), Modifier.cell(i, colors), style = cellStyle(i, colors).copy(textAlign = align))
                }
            }
        }
    }
}

private fun cellStyle(i: Int, colors: MarkdownColors) =
    TextStyle(colors.text, 15.sp, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal)

private fun Modifier.cell(i: Int, colors: MarkdownColors) =
    width(156.dp).heightIn(min = 42.dp).border(0.5.dp, colors.muted.copy(alpha = 0.38f))
        .background(colors.accent.copy(alpha = if (i == 0) 0.10f else 0.02f)).padding(10.dp)
