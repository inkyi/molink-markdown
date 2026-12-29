package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*

val fenceLanguages = listOf("", "kotlin", "java", "sql", "json")

fun MarkdownSyntax.codeText(block: SyntaxSpan): String {
    val range = requireNotNull(block.fenceBody)
    return source.text.substring(range.start, range.endExclusive)
}

fun EditContext.changeLanguage(syntax: MarkdownSyntax, block: SyntaxSpan, language: String): EditTransaction? {
    if (syntax.source != document || language !in fenceLanguages || block.fenceBody == null ||
        block !in syntax.spans || block.language == language) return null
    val at = block.range.start
    var pos = at
    while (pos < block.range.endExclusive && text[pos] == ' ') pos++
    val marker = text.getOrNull(pos) ?: return null
    if (marker != '`' && marker != '~') return null
    val begin = pos
    while (pos < block.range.endExclusive && text[pos] == marker) pos++
    if (pos - begin < 3) return null
    while (pos < block.range.endExclusive && text[pos] in " \t") pos++
    val end = pos + block.language.length
    if (!text.startsWith(block.language, pos)) return null
    // 带参数时显式使用 text，避免参数变成新的语言名。
    val value = if (language.isEmpty() && text.substring(end, block.fenceBody.start).isNotBlank()) "text" else language
    fun map(offset: Int) = when {
        offset < pos -> offset
        offset >= end -> offset + value.length - (end - pos)
        else -> pos + value.length
    }
    return replace(pos, end, value, EditorSelection(map(selection.anchor), map(selection.head)))
}
