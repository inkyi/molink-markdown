package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*

enum class MarkdownCommand {
    BOLD, ITALIC, STRIKE, CODE, LINK,
    H1, H2, H3, H4, H5, H6, QUOTE, BULLET, NUMBER, TASK, INDENT, OUTDENT,
}

fun EditContext.format(command: MarkdownCommand): EditTransaction? = format(command, null)

/** 仅复用同一文档版本的解析结果。 */
fun EditContext.format(command: MarkdownCommand, syntax: MarkdownSyntax?): EditTransaction? = when (command) {
    MarkdownCommand.BOLD -> wrap("**", syntax)
    MarkdownCommand.ITALIC -> wrap("*", syntax)
    MarkdownCommand.STRIKE -> wrap("~~", syntax)
    MarkdownCommand.CODE -> wrap("`", syntax)
    MarkdownCommand.LINK -> {
        val label = text.substring(selection.start, selection.end)
        val url = selection.start + label.length + 3
        replace(selection.start, selection.end, "[$label](https://)", EditorSelection(url, url + 8))
    }
    else -> formatLines(command)
}

private fun EditContext.wrap(requested: String, syntax: MarkdownSyntax?): EditTransaction? {
    val a = selection.start
    val b = selection.end
    val body = text.substring(a, b)
    // 把首尾空白留在强调标记外，往返时保留原选区的方向和空白。
    if (requested != "`" && body.isNotBlank() && (body.first().isWhitespace() || body.last().isWhitespace())) {
        val start = a + body.takeWhile { it.isWhitespace() }.length
        val end = b - body.takeLastWhile { it.isWhitespace() }.length
        val inner = EditContext(session, document, EditorSelection(start, end)).wrap(requested, syntax) ?: return null
        var delta = 0
        val changes = mutableListOf<TextChange>()
        inner.forEachDescending {
            changes.add(it)
            delta += it.replacement.length - (it.end - it.start)
        }
        val after = if (selection.anchor > selection.head) EditorSelection(b + delta, a) else EditorSelection(a, b + delta)
        return EditTransaction(this, changes, after)
    }
    // 代码内容已有反引号时，外层分隔符必须比内部最长的一串更长。
    val marker = if (requested == "`" && '`' in body) {
        "`".repeat(1 + Regex("`+").findAll(body).maxOf { it.value.length })
    } else requested
    val code = requested == "`"
    val pad = code && (body.startsWith('`') || body.endsWith('`') ||
        body.startsWith(' ') && body.endsWith(' ') && body.any { it != ' ' })
    val left = marker + if (pad) " " else ""
    val right = if (pad) " $marker" else marker
    val n = left.length
    fun selected(start: Int, end: Int) =
        if (selection.anchor > selection.head) EditorSelection(end, start) else EditorSelection(start, end)

    val outside = a >= n && text.startsWith(left, a - n) && text.startsWith(right, b)
    val escaped = text.getOrNull(a - n - 1) == '\\'
    val starCount = if (requested.first() == '*') {
        (1..3).takeWhile { text.getOrNull(a - it) == '*' && text.getOrNull(b + it - 1) == '*' }.size
    } else 0
    // 两颗星表示粗体，三颗星同时包含粗体和斜体。折叠标记不参与命令判断。
    val paired = outside && !escaped && (selection.collapsed || requested != "*" || starCount != 2)
    fun unwrap() = replace(a - n, b + n, body, selected(a - n, b - n))
    if (paired && (selection.collapsed || marker !in body)) return unwrap()

    val adjacent = a >= requested.length && text.startsWith(requested, a - requested.length) &&
        text.startsWith(requested, b)
    val whole = body.startsWith(requested) && body.endsWith(requested)
    if (whole || adjacent && requested in body) {
        val kind = when (requested) {
            "**" -> SyntaxKind.BOLD
            "*" -> SyntaxKind.ITALIC
            "~~" -> SyntaxKind.STRIKE
            else -> SyntaxKind.CODE
        }
        // 有歧义时仅验证候选片段。超长选区没有有效快照时保守拒绝，不在输入线程解析全文。
        fun single(start: Int, end: Int): Boolean {
            val current = syntax?.takeIf { it.source == document }
            if (current == null && end - start > 4096) return false
            val spans = current?.spans ?: parseMarkdown(document.copy(text = text.substring(start, end))).spans
            val range = if (current == null) SourceRange(0, end - start) else SourceRange(start, end)
            return spans.any { it.kind == kind && it.range == range && it.fenceBody == null }
        }
        if (adjacent && requested in body) {
            if (paired && single(a - n, b + n)) return unwrap()
            return null
        }
        if (whole && body.length > 4096 && syntax?.source != document) return null
        if (whole && single(a, b)) {
            val width = if (code) body.takeWhile { it == '`' }.length else requested.length
            if (width * 2 >= body.length) return null
            val raw = body.substring(width, body.length - width)
            val content = if (code && raw.startsWith(' ') && raw.endsWith(' ') && raw.any { it != ' ' }) {
                raw.drop(1).dropLast(1)
            } else raw
            return replace(a, b, content, selected(a, a + content.length))
        }
    }
    return replace(a, b, left + body + right, selected(a + n, b + n))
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
