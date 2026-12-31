package com.inkyi.markdown.parser

import com.inkyi.markdown.core.DocumentSnapshot
import com.inkyi.markdown.core.SourceRange
import org.intellij.markdown.MarkdownElementTypes as M
import org.intellij.markdown.MarkdownTokenTypes as T
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

enum class SyntaxKind { TITLE, HEADING, BOLD, ITALIC, STRIKE, LINK, CODE, QUOTE, KEYWORD, STRING, NUMBER, COMMENT, TASK, RULE, LIST_MARK }

data class SyntaxSpan(
    val kind: SyntaxKind,
    val range: SourceRange,
    val markers: List<SourceRange> = emptyList(),
    val resource: MarkdownResource? = null,
    val fenceBody: SourceRange? = null,
    val language: String = "",
    val imageTitle: String? = null,
    val headingLevel: Int = 0,
)

data class MarkdownHeading(val level: Int, val title: String, val offset: Int)

data class MarkdownSyntax(
    val source: DocumentSnapshot,
    val spans: List<SyntaxSpan>,
    val blocks: List<SourceRange> = emptyList(),
    val headings: List<MarkdownHeading> = emptyList(),
    val tables: Map<SourceRange, MarkdownTable> = emptyMap(),
) {
    internal val images by lazy { spans.filter { it.resource?.image == true } }
}

fun parseMarkdown(source: DocumentSnapshot, checkCancelled: () -> Unit = {}): MarkdownSyntax {
    val parser = MarkdownParser(GFMFlavourDescriptor(), cancellationToken = CancellationToken { checkCancelled() })
    // GFM 分隔行不接受尾部 CR。只在解析副本中以等长空格替代，源码坐标保持不变。
    val text: CharSequence = if ('|' in source.text && "\r\n" in source.text) {
        val copy = StringBuilder(source.text)
        var pipe = false
        for (i in source.text.indices) when (source.text[i]) {
            '|' -> pipe = true
            '\n' -> {
                if (pipe && i > 0 && copy[i - 1] == '\r') copy[i - 1] = ' '
                pipe = false
            }
        }
        copy.toString()
    } else source.text
    val root = parser.buildMarkdownTreeFromString(text)
    val spans = mutableListOf<SyntaxSpan>()
    val headings = mutableListOf<MarkdownHeading>()
    val pending = ArrayDeque<ASTNode>()
    pending.add(root)
    while (pending.isNotEmpty()) {
        checkCancelled()
        val node = pending.removeLast()
        if (node.type == org.intellij.markdown.flavours.gfm.GFMTokenTypes.CHECK_BOX) {
            val at = node.startOffset
            if (at + 3 <= node.endOffset && source.text.substring(at, at + 3) in listOf("[ ]", "[x]", "[X]")) {
                spans.add(SyntaxSpan(SyntaxKind.TASK, SourceRange(at, at + 3)))
            }
        }
        val kind = when (node.type) {
            M.ATX_1, M.SETEXT_1 -> SyntaxKind.TITLE
            M.ATX_2, M.ATX_3, M.ATX_4, M.ATX_5, M.ATX_6, M.SETEXT_2 -> SyntaxKind.HEADING
            M.STRONG -> SyntaxKind.BOLD
            M.EMPH -> SyntaxKind.ITALIC
            GFMElementTypes.STRIKETHROUGH -> SyntaxKind.STRIKE
            M.INLINE_LINK, M.AUTOLINK, M.FULL_REFERENCE_LINK, M.SHORT_REFERENCE_LINK, M.IMAGE -> SyntaxKind.LINK
            M.CODE_SPAN, M.CODE_BLOCK, M.CODE_FENCE -> SyntaxKind.CODE
            M.BLOCK_QUOTE -> SyntaxKind.QUOTE
            T.HORIZONTAL_RULE -> SyntaxKind.RULE
            T.LIST_BULLET, T.LIST_NUMBER -> SyntaxKind.LIST_MARK
            else -> null
        }
        if (kind != null && node.startOffset < node.endOffset) {
            val range = SourceRange(node.startOffset, node.endOffset)
            var level = 0
            if (kind == SyntaxKind.TITLE || kind == SyntaxKind.HEADING) {
                val raw = source.text.substring(range.start, range.endExclusive).trim()
                val setext = node.type == M.SETEXT_1 || node.type == M.SETEXT_2
                level = if (setext) {
                    if (node.type == M.SETEXT_1) 1 else 2
                } else raw.takeWhile { it == '#' }.length.coerceIn(1, 6)
                val title = if (setext) raw.substringBeforeLast('\n').replace('\n', ' ')
                    else raw.drop(level).replace(Regex("""\s+#+$"""), "")
                headings.add(MarkdownHeading(level, title.trim(), range.start))
            }
            if (node.type == M.CODE_FENCE) {
                val lang = node.children.firstOrNull { it.type == T.FENCE_LANG }?.let {
                    source.text.substring(it.startOffset, it.endOffset).trim().substringBefore(' ')
                }.orEmpty()
                val end = node.children.firstOrNull { it.type == T.CODE_FENCE_END }?.startOffset ?: range.endExclusive
                val start = source.text.indexOf('\n', range.start).let { if (it in range.start until end) it + 1 else end }
                val body = SourceRange(start, end)
                spans.add(SyntaxSpan(kind, range, fenceBody = body, language = lang))
                highlightCode(source.text, body, lang, spans, checkCancelled)
            } else {
                val resource = if (kind == SyntaxKind.LINK) node.resource(source.text) else null
                val title = if (resource?.image == true) node.children.firstOrNull { it.type == M.INLINE_LINK }
                    ?.children?.firstOrNull { it.type == M.LINK_DESTINATION || it.type == M.AUTOLINK }?.let {
                        source.text.substring(it.endOffset, node.endOffset - 1).trim().takeIf { part ->
                            part.length >= 2 && part.first() in "\"'("
                        }
                    }
                    else null
                spans.add(SyntaxSpan(kind, range, node.markers(source.text), resource, imageTitle = title, headingLevel = level))
            }
        }
        // 代码中的星号和链接只作为字面内容。
        if (kind != SyntaxKind.CODE && node.type != M.IMAGE) pending.addAll(node.children.asReversed())
    }
    // 表格事务不能把末尾 CRLF 拆开。阅读块和表格索引必须用同一范围。
    fun ASTNode.blockRange(): SourceRange {
        val trim = type == GFMElementTypes.TABLE && source.text.getOrNull(endOffset - 1) == '\r' &&
            source.text.getOrNull(endOffset) == '\n'
        return SourceRange(startOffset, if (trim) endOffset - 1 else endOffset)
    }
    val blocks = root.children.filter { it.type != T.EOL && it.endOffset > it.startOffset }
        .map { it.blockRange() }
    val tables = root.children.filter { it.type == GFMElementTypes.TABLE }.mapNotNull {
        val range = it.blockRange()
        parseTable(source.text.substring(range.start, range.endExclusive))?.let { table -> range to table }
    }.toMap()
    return MarkdownSyntax(source, spans, blocks, headings, tables)
}

// 仅为已配对且仍有可见正文的语法生成折叠范围。绝不跨行折叠。
private fun ASTNode.markers(text: String): List<SourceRange> {
    val start = startOffset
    val end = endOffset
    val (left, right) = when (type) {
        M.STRONG, GFMElementTypes.STRIKETHROUGH -> 2 to 2
        M.EMPH -> 1 to 1
        M.CODE_SPAN -> {
            var n = 0
            while (start + n < end && text[start + n] == '`') n++
            if (n == 0) return emptyList()
            n to n
        }
        M.ATX_1, M.ATX_2, M.ATX_3, M.ATX_4, M.ATX_5, M.ATX_6 -> {
            var i = start
            while (i < end && text[i] == '#') i++
            if (i == start) return emptyList()
            while (i < end && (text[i] == ' ' || text[i] == '\t')) i++
            i - start to 0
        }
        M.INLINE_LINK -> {
            val label = children.firstOrNull { it.type == M.LINK_TEXT } ?: return emptyList()
            if (label.startOffset != start || text[start] != '[' || text[label.endOffset - 1] != ']') return emptyList()
            1 to (end - label.endOffset + 1)
        }
        else -> return emptyList()
    }
    if (left + right >= end - start || (start until end).any { text[it] == '\n' || text[it] == '\r' }) {
        return emptyList()
    }
    return buildList {
        add(SourceRange(start, start + left))
        if (right > 0) add(SourceRange(end - right, end))
    }
}
