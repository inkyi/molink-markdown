package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*

private fun SourceRange.shift(n: Int) = SourceRange(start + n, endExclusive + n)
private fun SyntaxSpan.shift(n: Int) = if (n == 0) this else copy(
    range = range.shift(n), markers = markers.map { it.shift(n) }, fenceBody = fenceBody?.shift(n),
)

/** 普通输入只更新一个块。边界有歧义时由调用方重新解析文档。 */
fun MarkdownSyntax.updateBlock(
    next: DocumentSnapshot,
    fencesOnly: Boolean = false,
    check: () -> Unit = {},
): MarkdownSyntax? {
    if (next.documentId != source.documentId) return null
    val old = source.text
    val text = next.text
    val delta = text.length - old.length
    var start = 0
    val limit = minOf(text.length, old.length)
    while (start < limit && text[start] == old[start]) start++
    if (start == limit && delta == 0) return copy(source = next)
    var end = old.length
    while (end > start && end + delta > start && old[end - 1] == text[end + delta - 1]) end--
    check()
    val index = blocks.binarySearchBy(start) { it.start }.let { if (it < 0) -it - 2 else it }
    val block = blocks.getOrNull(index) ?: return null
    if (end > block.endExclusive || block in tables) return null
    val changed = SourceRange(block.start, block.endExclusive + delta)
    val code = spans.firstOrNull { it.range == block && it.fenceBody != null }
    val body = code?.fenceBody
    val replacement = mutableListOf<SyntaxSpan>()
    if (body != null) {
        // 起始围栏尚未换行时，末尾输入仍属于语言和参数。
        if (old.getOrNull(body.start - 1) != '\n') return null
        if (start < body.start || end > body.endExclusive) return null
        val updated = SourceRange(body.start, body.endExclusive + delta)
        if (body.endExclusive < block.endExclusive && text.getOrNull(updated.endExclusive - 1) != '\n') return null
        // 编辑可能新建结束围栏，遇到可疑行交回完整解析。
        if (possibleFence.containsMatchIn(text.substring(updated.start, updated.endExclusive))) return null
        replacement += code.copy(range = changed, fenceBody = updated)
        highlightCode(text, updated, code.language, replacement, check)
    } else {
        if (fencesOnly || changed.start == changed.endExclusive || block.start == block.endExclusive) return null
        // 仅在空行隔开的普通单行段落中独立重建行内语法，避免改变相邻块解释。
        if (block.start > 0 && !old.startsWith("\n\n", block.start - 2)) return null
        if (block.endExclusive < old.length && !old.startsWith("\n\n", block.endExclusive)) return null
        val line = text.substring(changed.start, changed.endExclusive)
        if (!line.first().isLetter() || !old[block.start].isLetter() ||
            '\n' in line || '\r' in line || '\n' in old.substring(block.start, block.endExclusive) ||
            "]:" in old || "]:" in line) return null
        val parsed = parseMarkdown(next.copy(text = line), check)
        if (parsed.blocks.singleOrNull() != SourceRange(0, line.length)) return null
        replacement += parsed.spans.map { it.shift(block.start) }
    }
    val mapped = buildList {
        addAll(spans.takeWhile { it.range.start < block.start })
        addAll(replacement)
        for (span in spans) {
            check()
            if (span.range.start >= block.endExclusive) add(span.shift(delta))
        }
    }
    return MarkdownSyntax(next, mapped, blocks.mapIndexed { i, range ->
        when {
            i < index -> range
            i == index -> changed
            else -> range.shift(delta)
        }
    }, headings.map { if (it.offset < block.endExclusive) it else it.copy(offset = it.offset + delta) },
        tables.mapKeys { (range, _) -> if (range.start < block.endExclusive) range else range.shift(delta) })
}

private val possibleFence = Regex("""^[ \t]*(?:```|~~~)""", RegexOption.MULTILINE)
