package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*
import kotlin.test.*

class LanguageTest {
    @Test
    fun fencedTokensRespectStringsAndComments() {
        for ((language, code, word) in listOf(
            Triple("kt", "val x = \"val\" // val", "val"),
            Triple("java", "int x = 1; /* int */", "int"),
            Triple("SQL", "SELECT 'SELECT' -- select", "SELECT"),
            Triple("json", "{\"true\": true}", "true"),
        )) {
            val text = "前🌿\n\n~~~$language\n$code\n~~~\n\n$word"
            val syntax = parseMarkdown(DocumentSnapshot("A", 0, text))
            val keys = syntax.spans.filter { it.kind == SyntaxKind.KEYWORD }
            assertEquals(word, keys.single().range.let { text.substring(it.start, it.endExclusive) })
            assertTrue(syntax.spans.any { it.kind == SyntaxKind.STRING || it.kind == SyntaxKind.COMMENT })
        }
    }

    @Test
    fun mixedResourcesRoundTrip() {
        val ctx = EditContext(Any(), DocumentSnapshot("A", 0, ""), EditorSelection(0))
        val items = listOf(MarkdownResource("花[1]", "demo://img/1", true), MarkdownResource("表", "demo://doc/2"))
        val text = ctx.insertResources(items)!!.resolve(ctx)!!
        assertEquals(items, parseMarkdown(ctx.document.edit(text)).spans.mapNotNull { it.resource })
        assertNull(ctx.insertResources(listOf(MarkdownResource("x", "blob:local"))))
        assertNull(ctx.insertResources(listOf(MarkdownResource("x", "demo://a>\n"))))
    }
}
