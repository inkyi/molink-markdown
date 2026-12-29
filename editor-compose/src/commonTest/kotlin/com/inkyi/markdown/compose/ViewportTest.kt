package com.inkyi.markdown.compose

import kotlin.test.*

class ViewportTest {
    @Test
    fun reconstructAndFindEveryBoundary() {
        val text = "a".repeat(1535) + "🌿" + "中文\r\n".repeat(9000) + "末"
        val pages = viewportPages(text)
        assertEquals(text, pages.mapIndexed { i, start ->
            assertEquals(i, pages.pageAt(start))
            assertFalse(text[start].isLowSurrogate())
            text.substring(start, pages.getOrNull(i + 1) ?: text.length)
        }.joinToString(""))
        assertEquals(pages.lastIndex, pages.pageAt(text.length))
    }
}
