package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*

data class MarkdownTable(
    val rows: List<List<String>> = listOf(listOf("", ""), listOf("", "")),
    val separators: List<String> = listOf("---", "---"),
) {
    fun render(newline: String = "\n"): String {
        require(rows.isNotEmpty() && separators.isNotEmpty() && rows.all { it.size == separators.size })
        // 直接写入最终缓冲区，避免为每个单元格、整行和所有行的副本分配临时字符串。
        return buildString {
            fun line(row: List<String>) {
                append("| ")
                row.forEachIndexed { i, cell ->
                    if (i != 0) append(" | ")
                    var escaped = false
                    for (ch in cell.trim()) {
                        if (ch == '|' && !escaped) append('\\')
                        append(if (ch == '\n' || ch == '\r') ' ' else ch)
                        escaped = ch == '\\' && !escaped
                    }
                }
                append(" |")
            }
            rows.forEachIndexed { i, row ->
                if (i > 0) append(newline)
                line(row)
                if (i == 0) {
                    append(newline)
                    line(separators)
                }
            }
        }
    }
}

private val separator = Regex(":?-+:?")

fun parseTable(raw: String): MarkdownTable? {
    val rows = raw.trimEnd('\r', '\n').lines().map { line ->
        val content = line.trim()
        val cells = mutableListOf<String>()
        var escaped = false
        var start = if (content.startsWith('|')) 1 else 0
        for (i in start until content.length) {
            val ch = content[i]
            if (ch == '|' && !escaped) {
                cells.add(content.substring(start, i).trim())
                start = i + 1
            }
            escaped = ch == '\\' && !escaped
        }
        if (start < content.length) cells.add(content.substring(start).trim())
        cells
    }.toMutableList()
    if (rows.size < 2) return null
    val marks = rows.removeAt(1)
    if (marks.isEmpty() || marks.any { !separator.matches(it) } || rows.any { it.size != marks.size }) return null
    return MarkdownTable(rows, marks)
}

class TableDraft(val base: EditContext, val range: SourceRange?, val table: MarkdownTable) {
    fun apply(value: MarkdownTable): EditTransaction {
        val nl = if ("\r\n" in base.text) "\r\n" else "\n"
        val at = range?.start ?: base.selection.end
        val end = range?.endExclusive ?: at
        val before = if (range == null && at > 0 && base.text[at - 1] != '\n') nl + nl else ""
        val after = if (range == null && end < base.text.length && base.text[end] !in "\r\n") nl + nl else ""
        return base.replace(at, end, before + value.render(nl) + after)
    }
}
