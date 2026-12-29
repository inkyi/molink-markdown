package com.inkyi.markdown.core

import kotlin.test.*

class DocumentTest {
    @Test
    fun revisionTracksOnlyChanges() {
        val first = DocumentSnapshot("A", 0, "中文🌿")
        assertSame(first, first.edit(first.text))
        assertEquals(DocumentSnapshot("A", 1, ""), first.edit(""))
    }

    @Test
    fun rejectInvalidRanges() {
        assertFailsWith<IllegalArgumentException> { SourceRange(-1, 0) }
        assertFailsWith<IllegalArgumentException> { SourceRange(3, 2) }
    }
}
