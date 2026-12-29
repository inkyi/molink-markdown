package com.inkyi.markdown.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.*
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.inkyi.markdown.core.EditContext
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.*

@Composable
internal fun TablePanel(state: MarkdownEditorState, base: EditContext, colors: MarkdownColors, close: (TableDraft?, MarkdownTable?) -> Unit) {
    val draft by produceState<TableDraft?>(null, base) {
        val entry = withContext(Dispatchers.Default) {
            parseMarkdown(base.document) { ensureActive() }.tables.entries.firstOrNull {
                base.selection.end in it.key.start..it.key.endExclusive
            }
        }
        value = TableDraft(base, entry?.key, entry?.value ?: MarkdownTable())
    }
    val active = draft ?: return BasicText("正在读取表格…", style = TextStyle(colors.muted))
    var rows by remember(active) { mutableStateOf(active.table.rows.map { it.map { cell -> TextFieldState(cell) } }) }
    var marks by remember(active) { mutableStateOf(active.table.separators) }
    val stale = base.document != state.context().document || base.selection != state.context().selection
    if (stale) BasicText("正文已变化，请取消后重新打开表格", style = TextStyle(colors.code))
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        Tool("＋行", "添加行", colors, true) { rows = rows + listOf(marks.map { TextFieldState() }) }
        Tool("−行", "删除末行", colors, rows.size > 1) { rows = rows.dropLast(1) }
        Tool("＋列", "添加列", colors, true) {
            rows = rows.map { it + TextFieldState() }
            marks = marks + "---"
        }
        Tool("−列", "删除末列", colors, marks.size > 1) {
            rows = rows.map { it.dropLast(1) }
            marks = marks.dropLast(1)
        }
        Tool("取消", "取消表格", colors, true) { close(null, null) }
        Tool("应用", "应用表格", colors, !stale && rows.none { row -> row.any { it.composition != null } }) {
            close(active, MarkdownTable(rows.map { row -> row.map { it.text.toString() } }, marks))
        }
    }
    val horizontal = rememberScrollState()
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows.size) { i ->
            Row(Modifier.horizontalScroll(horizontal)) {
                for (field in rows[i]) {
                    BasicTextField(field, Modifier.cell(i, colors), lineLimits = TextFieldLineLimits.SingleLine,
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
