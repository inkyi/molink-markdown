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

// 仅可见行需要原生输入状态，滚出视口后仍保留已编辑的文本及选区。
internal class TableCell(private val original: String = "") {
    private var input: TextFieldState? = null
    val initialized get() = input != null
    val text get() = input?.text?.toString() ?: original
    val composing get() = input?.composition != null
    fun field(): TextFieldState = input ?: TextFieldState(original).also { input = it }
}

internal class TableCells(val draft: TableDraft) {
    var rows by mutableStateOf(draft.table.rows.map { row -> row.map(::TableCell) })
    var marks by mutableStateOf(draft.table.separators)
    var row by mutableIntStateOf(0)
        private set
    var column by mutableIntStateOf(0)
        private set

    var inline by mutableStateOf(false)

    fun moveCell(step: Int) {
        if (rows[row][column].composing) return
        val next = (row * marks.size + column + step).coerceIn(0, rows.size * marks.size - 1)
        select(next / marks.size, next % marks.size)
    }

    var focused by mutableStateOf<TableCell?>(null)

    fun select(i: Int, j: Int) {
        row = i
        column = j
    }

    fun insertRow(at: Int, duplicate: Boolean = false) {
        if (at !in 1..rows.size) return
        val cells = rows[row].map { TableCell(if (duplicate) it.text else "") }
        rows = rows.toMutableList().apply { add(at, cells) }
        row = at
    }

    fun deleteRow() {
        if (row == 0) return
        rows = rows.filterIndexed { i, _ -> i != row }
        row = row.coerceAtMost(rows.lastIndex)
    }

    fun insertColumn(at: Int) {
        rows = rows.map { it.toMutableList().apply { add(at, TableCell()) } }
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
    val ui = LocalMarkdownLanguage.current
    var failed by remember(base) { mutableStateOf(false) }
    val cells by produceState(state.tableCells, base) {
        if (value != null) return@produceState
        try {
            val entry = withContext(Dispatchers.Default) {
                parseMarkdown(base.document) { ensureActive() }.tables.entries.firstOrNull {
                    base.selection.end in it.key.start..it.key.endExclusive
                }
            }
            val draft = TableDraft(base, entry?.key, entry?.value ?: ui.newTable())
            value = TableCells(draft).also { state.tableCells = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    val model = cells
    if (model == null) {
        BasicText(if (failed) ui.text("读取表格失败", "Cannot load table") else ui.text("正在读取表格…", "Loading table…"), style = TextStyle(colors.muted))
        Tool(ui.text("取消", "Cancel"), ui.text("取消表格", "Cancel table edit"), colors, true) { close(null, null) }
        return
    }
    val active = model.draft
    val rows = model.rows
    val marks = model.marks
    val current = state.context()
    val stale = base.document != current.document || base.selection != current.selection
    if (stale) BasicText(ui.text("正文已变化，请取消后重新打开表格", "Document changed. Cancel and reopen the table."), style = TextStyle(colors.code))
    val ready = !stale && model.focused?.composing != true
    val r = model.row
    val c = model.column
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        Tool(ui.text("＋行", "+ Row"), ui.text("添加行", "Add row"), colors, ready) { model.insertRow(rows.size) }
        Tool(ui.text("−行", "− Row"), ui.text("删除当前行", "Delete current row"), colors, ready && r > 0) { model.deleteRow() }
        Tool(ui.text("＋列", "+ Column"), ui.text("添加列", "Add column"), colors, ready) { model.insertColumn(marks.size) }
        Tool(ui.text("−列", "− Column"), ui.text("删除当前列", "Delete current column"), colors, ready && marks.size > 1) { model.deleteColumn() }
        Tool(ui.text("取消", "Cancel"), ui.text("取消表格", "Cancel table edit"), colors, true) { close(null, null) }
        Tool(ui.text("应用", "Apply"), ui.text("应用表格", "Apply table"), colors, ready) {
            if (rows.none { row -> row.any { it.composing } }) {
                close(active, MarkdownTable(rows.map { row -> row.map { it.text } }, marks))
            }
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        Tool(ui.text("上插行", "Above"), ui.text("上方插入行", "Insert row above"), colors, ready && r > 0) { model.insertRow(r) }
        Tool(ui.text("下插行", "Below"), ui.text("下方插入行", "Insert row below"), colors, ready) { model.insertRow(r + 1) }
        Tool(ui.text("复制行", "Duplicate"), ui.text("复制当前行", "Duplicate row"), colors, ready) { model.insertRow(r + 1, true) }
        Tool(ui.text("行↑", "Row ↑"), ui.text("上移行", "Move row up"), colors, ready && r > 1) { model.moveRow(-1) }
        Tool(ui.text("行↓", "Row ↓"), ui.text("下移行", "Move row down"), colors, ready && r in 1 until rows.lastIndex) { model.moveRow(1) }
        Tool(ui.text("左插列", "Left"), ui.text("左侧插入列", "Insert column on left"), colors, ready) { model.insertColumn(c) }
        Tool(ui.text("右插列", "Right"), ui.text("右侧插入列", "Insert column on right"), colors, ready) { model.insertColumn(c + 1) }
        Tool(ui.text("列←", "Column ←"), ui.text("左移列", "Move column left"), colors, ready && c > 0) { model.moveColumn(-1) }
        Tool(ui.text("列→", "Column →"), ui.text("右移列", "Move column right"), colors, ready && c < marks.lastIndex) { model.moveColumn(1) }
        for ((label, mark) in listOf(ui.text("左对齐", "Align left") to ":---", ui.text("居中", "Center") to ":---:", ui.text("右对齐", "Align right") to "---:")) {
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
                    BasicTextField(field.field(), cell.cell(i, colors).onFocusChanged {
                        if (it.isFocused) {
                            model.focused = field
                            model.select(i, j)
                        } else if (model.focused === field) model.focused = null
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
                    BasicText(cell.tableDisplayText(), Modifier.cell(i, colors), style = cellStyle(i, colors).copy(textAlign = cellAlignment(mark)))
                }
            }
        }
    }
}

internal fun String.tableDisplayText() = replace("\\|", "|")

internal fun cellAlignment(mark: String) = when {
    !mark.endsWith(':') -> TextAlign.Start
    mark.startsWith(':') -> TextAlign.Center
    else -> TextAlign.End
}

internal fun cellStyle(i: Int, colors: MarkdownColors) =
    TextStyle(colors.text, 15.sp, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal)

private fun Modifier.cell(i: Int, colors: MarkdownColors) =
    width(156.dp).heightIn(min = 42.dp).cellFrame(i, colors).padding(10.dp)

internal fun Modifier.cellFrame(i: Int, colors: MarkdownColors) =
    border(0.5.dp, colors.muted.copy(alpha = 0.38f))
        .background(colors.accent.copy(alpha = if (i == 0) 0.10f else 0.02f))
