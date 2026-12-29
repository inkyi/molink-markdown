package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*

fun EditContext.toggleTask(syntax: MarkdownSyntax, task: SyntaxSpan): EditTransaction? {
    if (document != syntax.source || task.kind != SyntaxKind.TASK || task !in syntax.spans) return null
    val offset = task.range.start + 1
    val replacement = when (text.substring(task.range.start, task.range.endExclusive)) {
        "[x]", "[X]" -> " "
        "[ ]" -> "x"
        else -> return null
    }
    return replace(offset, offset + 1, replacement, selection)
}
