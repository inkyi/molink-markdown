package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*

enum class MarkdownCommand {
    BOLD, ITALIC, STRIKE, CODE, LINK,
    H1, H2, H3, H4, H5, H6, QUOTE, BULLET, NUMBER, TASK, INDENT, OUTDENT,
}

fun EditContext.format(command: MarkdownCommand): EditTransaction? = when (command) {
    MarkdownCommand.BOLD -> wrap("**")
    MarkdownCommand.ITALIC -> wrap("*")
    MarkdownCommand.STRIKE -> wrap("~~")
    MarkdownCommand.CODE -> wrap("`")
    MarkdownCommand.LINK -> {
        val label = text.substring(selection.start, selection.end)
        val url = selection.start + label.length + 3
        replace(selection.start, selection.end, "[$label](https://)", EditorSelection(url, url + 8))
    }
    else -> formatLines(command)
}

private fun EditContext.wrap(requested: String): EditTransaction {
    val a = selection.start
    val b = selection.end
    val body = text.substring(a, b)
    // 代码内容已有反引号时，外层分隔符必须比内部最长的一串更长。
    val marker = if (requested == "`" && '`' in body) {
        "`".repeat(1 + Regex("`+").findAll(body).maxOf { it.value.length })
    } else requested
    val n = marker.length
    fun selected(start: Int, end: Int) =
        if (selection.anchor > selection.head) EditorSelection(end, start) else EditorSelection(start, end)
    // 单星号不能把现有粗体的一半当作斜体标记。
    fun paired(start: Int, end: Int): Boolean {
        if (start < 0 || end > text.length || end - start < n * 2) return false
        if (!text.startsWith(marker, start) || !text.startsWith(marker, end - n)) return false
        if (start > 0 && text[start - 1] == '\\') return false
        if (end - start == n * 2 && selection.collapsed) return true
        if (marker == "*" && (text.getOrNull(start - 1) == '*' || text.getOrNull(end) == '*')) {
            return start >= 2 && text[start - 2] == '*' && text.getOrNull(end + 1) == '*'
        }
        return marker != "*" || !text.startsWith("**", start)
    }
    // 选中多个独立节点时，不能只删掉首尾两个不相配的标记。
    fun wholeNode(): Boolean {
        if (!body.startsWith(requested) || !body.endsWith(requested)) return false
        val kind = when (requested) {
            "**" -> SyntaxKind.BOLD
            "*" -> SyntaxKind.ITALIC
            "~~" -> SyntaxKind.STRIKE
            else -> SyntaxKind.CODE
        }
        return parseMarkdown(document.copy(text = body)).spans.any {
            it.kind == kind && it.range == SourceRange(0, body.length) && it.markers.size == 2 &&
                it.markers.first().endExclusive == requested.length
        }
    }
    return when {
        paired(a - n, b + n) -> replace(a - n, b + n, body, selected(a - n, b - n))
        wholeNode() -> {
            val width = requested.length
            replace(a, b, body.substring(width, body.length - width), selected(a, b - 2 * width))
        }
        else -> replace(a, b, marker + body + marker, selected(a + n, b + n))
    }
}

internal fun String.lineStart(at: Int) = if (at == 0) 0 else lastIndexOf('\n', at - 1) + 1

internal val listPrefix = Regex("""^(?:[-+*]|[0-9]{1,9}[.)])[ \t]+(?:\[[ xX]\][ \t]+)?""")
private val heading = Regex("""^#{1,6}[ \t]+""")
private val quote = Regex("""^>[ \t]?""")
private val indentation = Regex("""^(?:\t| {1,4})""")

private fun EditContext.formatLines(command: MarkdownCommand): EditTransaction? {
    val start = text.lineStart(selection.start)
    // 选区刚好结束于下一行开头时，不修改下一行。
    val last = if (selection.collapsed) selection.end else selection.end - 1
    val end = text.indexOf('\n', last).let { if (it < 0) text.length else it }
    val lines = text.substring(start, end).split('\n')
    val prefixes = mutableListOf<Pair<TextChange, Boolean>>()
    var offset = start
    var number = 1
    for (line in lines) {
        if (lines.size == 1 || line.isNotBlank()) {
            val spaces = line.takeWhile { it == ' ' || it == '\t' }.length
            val body = line.drop(spaces)
            val (old, next) = when (command) {
                MarkdownCommand.INDENT -> "" to "    "
                MarkdownCommand.OUTDENT -> indentation.find(line)?.value.orEmpty() to ""
                MarkdownCommand.QUOTE -> quote.find(body)?.value.orEmpty() to "> "
                MarkdownCommand.BULLET, MarkdownCommand.TASK, MarkdownCommand.NUMBER -> {
                    val prefix = listPrefix.find(body)?.value.orEmpty()
                    val replacement = when (command) {
                        MarkdownCommand.TASK -> "- [ ] "
                        MarkdownCommand.NUMBER -> "${number++}. "
                        else -> "- "
                    }
                    prefix to replacement
                }
                else -> heading.find(body)?.value.orEmpty() to "#".repeat(command.name.last().digitToInt()) + " "
            }
            val at = offset + if (command == MarkdownCommand.OUTDENT) 0 else spaces
            val toggle = when (command) {
                MarkdownCommand.TASK -> '[' in old
                MarkdownCommand.BULLET -> old.firstOrNull() in listOf('-', '+', '*') && '[' !in old
                MarkdownCommand.NUMBER -> old.firstOrNull()?.isDigit() == true && '[' !in old
                MarkdownCommand.QUOTE -> old.isNotEmpty()
                else -> old == next
            }
            if (old.isNotEmpty() || next.isNotEmpty()) {
                prefixes.add(TextChange(at, at + old.length, next) to toggle)
            }
        }
        offset += line.length + 1
    }
    // 所有行都已设置时才整体取消。混合选区保留已有任务的勾选状态。
    val remove = prefixes.all { it.second }
    val edits = prefixes.mapNotNull { (change, matches) ->
        when {
            remove -> change.copy(replacement = "")
            matches && command != MarkdownCommand.NUMBER -> null
            else -> change
        }
    }
    if (edits.isEmpty()) return null
    fun map(position: Int): Int {
        var delta = 0
        for (change in edits) {
            if (position < change.start) break
            if (position <= change.end) return change.start + delta + change.replacement.length
            delta += change.replacement.length - (change.end - change.start)
        }
        return position + delta
    }
    return EditTransaction(this, edits, EditorSelection(map(selection.anchor), map(selection.head)))
}
