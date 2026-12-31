package com.inkyi.markdown.sample

import com.inkyi.markdown.compose.MarkdownEditorState
import com.inkyi.markdown.parser.*
import kotlin.test.*

class SampleMarkdownTest {
    @Test fun sampleCoversSyntaxAndOfflineResources() {
        val syntax = parseMarkdown(MarkdownEditorState("sample", sampleMarkdown).snapshot)
        assertEquals((1..6).toSet(), syntax.headings.map { it.level }.toSet())
        assertEquals(SyntaxKind.entries.toSet(), syntax.spans.map { it.kind }.toSet())
        assertEquals(setOf("kotlin", "java", "sql", "json"),
            syntax.spans.filter { it.fenceBody != null }.map { it.language }.toSet())
        assertEquals(listOf(":---", ":---", ":---:", "---:"), syntax.tables.values.single().separators)
        val resources = syntax.spans.mapNotNull { it.resource }
        assertTrue(resources.any { it.image && it.uri == "demo://sunrise" })
        assertTrue(resources.any { !it.image && it.uri == "demo://sheet" })
    }
}
