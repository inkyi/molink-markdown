package com.inkyi.markdown.parser

import com.inkyi.markdown.core.DocumentSnapshot
import kotlin.test.*

class MarkdownSyntaxTest {
    private fun spans(text: String) = parseMarkdown(DocumentSnapshot("A", 1, text)).spans.map {
        it.kind to text.substring(it.range.start, it.range.endExclusive)
    }

    @Test
    fun exactOffsetsWithChineseAndEmoji() {
        val actual = spans("🌿中文 **加粗** *斜体* ~~删除~~ [链接](molink-contact://1)")
        assertEquals(listOf(
            SyntaxKind.BOLD to "**加粗**",
            SyntaxKind.ITALIC to "*斜体*",
            SyntaxKind.STRIKE to "~~删除~~",
            SyntaxKind.LINK to "[链接](molink-contact://1)",
        ), actual)
    }

    @Test
    fun codeIsLiteral() {
        assertEquals(listOf(SyntaxKind.CODE, SyntaxKind.CODE),
            spans("`**x**`\n\n```\n# 标题\n```").map { it.first })
    }

    @Test
    fun structuralSpans() {
        assertEquals(listOf(SyntaxKind.TITLE, SyntaxKind.HEADING, SyntaxKind.QUOTE),
            spans("# 标题\n\n## 二级\n\n> 引用").map { it.first })
    }

    @Test
    fun unfinishedInputRetainsOriginalText() {
        for (text in listOf("", "a\r\n\r\n", "**", "[未完成](", "```kt\n中文")) {
            val source = DocumentSnapshot("B", 3, text)
            assertSame(source, parseMarkdown(source).source)
            spans(text)
        }
    }
}
