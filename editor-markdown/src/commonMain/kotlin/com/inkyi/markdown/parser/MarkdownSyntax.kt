package com.inkyi.markdown.parser

import com.inkyi.markdown.core.DocumentSnapshot
import com.inkyi.markdown.core.SourceRange
import org.intellij.markdown.MarkdownElementTypes as M
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

enum class SyntaxKind { TITLE, HEADING, BOLD, ITALIC, STRIKE, LINK, CODE, QUOTE }

data class SyntaxSpan(val kind: SyntaxKind, val range: SourceRange)

data class MarkdownSyntax(val source: DocumentSnapshot, val spans: List<SyntaxSpan>)

fun parseMarkdown(source: DocumentSnapshot, checkCancelled: () -> Unit = {}): MarkdownSyntax {
    val parser = MarkdownParser(GFMFlavourDescriptor(), cancellationToken = CancellationToken { checkCancelled() })
    val text: CharSequence = source.text
    val root = parser.buildMarkdownTreeFromString(text)
    val spans = mutableListOf<SyntaxSpan>()
    val pending = ArrayDeque<ASTNode>()
    pending.add(root)
    while (pending.isNotEmpty()) {
        checkCancelled()
        val node = pending.removeLast()
        val kind = when (node.type) {
            M.ATX_1, M.SETEXT_1 -> SyntaxKind.TITLE
            M.ATX_2, M.ATX_3, M.ATX_4, M.ATX_5, M.ATX_6, M.SETEXT_2 -> SyntaxKind.HEADING
            M.STRONG -> SyntaxKind.BOLD
            M.EMPH -> SyntaxKind.ITALIC
            GFMElementTypes.STRIKETHROUGH -> SyntaxKind.STRIKE
            M.INLINE_LINK, M.AUTOLINK, M.FULL_REFERENCE_LINK, M.SHORT_REFERENCE_LINK, M.IMAGE -> SyntaxKind.LINK
            M.CODE_SPAN, M.CODE_BLOCK, M.CODE_FENCE -> SyntaxKind.CODE
            M.BLOCK_QUOTE -> SyntaxKind.QUOTE
            else -> null
        }
        if (kind != null && node.startOffset < node.endOffset) {
            spans.add(SyntaxSpan(kind, SourceRange(node.startOffset, node.endOffset)))
        }
        // 代码中的星号和链接只作为字面内容。
        if (kind != SyntaxKind.CODE) pending.addAll(node.children.asReversed())
    }
    return MarkdownSyntax(source, spans)
}
