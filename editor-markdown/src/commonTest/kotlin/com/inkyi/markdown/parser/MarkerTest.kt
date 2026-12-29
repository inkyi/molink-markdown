package com.inkyi.markdown.parser

import com.inkyi.markdown.core.DocumentSnapshot
import kotlin.test.*

class MarkerTest {
    private fun folded(text: String): String {
        val syntax = parseMarkdown(DocumentSnapshot("test", 0, text))
        return syntax.spans.flatMap { it.markers }.sortedByDescending { it.start }
            .fold(text) { result, marker -> result.removeRange(marker.start, marker.endExclusive) }
    }

    @Test
    fun nestedAndUnicode() {
        assertEquals("中文🌿 和 值 旧", folded("***中文🌿*** 和 ``值`` ~~旧~~"))
        assertEquals("标题\n\n见 这里", folded("## 标题\n\n见 [**这里**](https://a.com)"))
        assertEquals("多层", folded("__多*层*__"))
    }

    @Test
    fun preserveIncompleteOrStructuralText() {
        for (text in listOf("**未完成", "\\*中文\\*", "[](/url)", "#", "![图](a)", "```\n**字**\n```")) {
            assertEquals(text, folded(text))
        }
    }
}
