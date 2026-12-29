package com.inkyi.markdown.parser

import com.inkyi.markdown.core.TextChange

private val containers = Regex("""^(?:[ \t]*>[ \t]?)*""")
private val fence = Regex("""^[ \t]*(`{3,}|~{3,})(.*)$""")

internal fun String.inFence(before: Int): Boolean {
    var open = ""
    var i = 0
    while (i < before) {
        val end = indexOf('\n', i)
        val line = substring(i, end).trimEnd('\r')
        val marker = fence.matchEntire(line.drop(containers.find(line)!!.value.length))
        if (marker != null) {
            val run = marker.groupValues[1]
            val tail = marker.groupValues[2]
            if (open.isEmpty()) {
                if (run.first() != '`' || '`' !in tail) open = run
            } else if (run.startsWith(open) && tail.isBlank()) {
                open = ""
            }
        }
        i = end + 1
    }
    return open.isNotEmpty()
}

/** 按原文坐标返回替代一次换行的改动。普通换行交还输入组件。 */
fun continueList(text: String, caret: Int): TextChange? {
    if (caret !in 0..text.length) return null
    val start = text.lineStart(caret)
    val end = text.indexOf('\n', caret).let { if (it < 0) text.length else it }
    val line = text.substring(start, end).trimEnd('\r')
    val quote = containers.find(line)!!.value
    val indent = line.drop(quote.length).takeWhile { it == ' ' || it == '\t' }
    val lead = quote + indent
    val body = line.drop(lead.length)
    val item = listPrefix.find(body)?.value.orEmpty()
    val newline = if (text.getOrNull(end - 1) == '\r' || (end == text.length && text.getOrNull(start - 2) == '\r')) "\r\n" else "\n"
    if (item.isEmpty() && lead.isEmpty()) return null
    if (caret < start + lead.length + item.length) return null
    if (text.inFence(start)) {
        return if (indent.isEmpty() && quote.isEmpty()) null else TextChange(caret, caret, newline + lead)
    }
    if (item.isNotEmpty() && body.drop(item.length).isBlank()) {
        return TextChange(start + quote.length, start + line.length, "")
    }
    if (item.isEmpty() && body.isBlank()) {
        if (quote.isEmpty()) return null
        return TextChange(start + quote.lastIndexOf('>'), start + line.length, "")
    }
    val digits = item.takeWhile { it.isDigit() }
    val next = if (digits.isEmpty()) item else {
        val number = (digits.toInt() + 1).toString().padStart(digits.length, '0')
        if (number.length > 9) return null
        number + item.drop(digits.length)
    }
    return TextChange(caret, caret, newline + lead + next.replace("[x]", "[ ]", ignoreCase = true))
}
