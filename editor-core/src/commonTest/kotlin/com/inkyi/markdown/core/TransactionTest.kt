package com.inkyi.markdown.core

import kotlin.test.*

class TransactionTest {
    private val doc = DocumentSnapshot("A", 3, "a🌿b")
    private val base = EditContext(Any(), doc, EditorSelection(4, 0))

    @Test
    fun multiRangeUsesOriginalCoordinates() {
        val edit = EditTransaction(base, listOf(TextChange(3, 4, "末"), TextChange(0, 1, "开头")), EditorSelection(5))
        assertEquals("开头🌿末", edit.resolve(base))
        assertNull(edit.resolve(EditContext(Any(), doc, base.selection)))
        assertNull(edit.resolve(EditContext(base.session, doc.copy(revision = 4), base.selection)))
        assertNull(edit.resolve(EditContext(base.session, doc, EditorSelection(0))))
    }

    @Test
    fun invalidTransactionsAreRejected() {
        assertNull(base.replace(2, 3, "").resolve(base))
        assertNull(base.replace(0, 0, "🌿", EditorSelection(1)).resolve(base))
        assertNull(base.replace(-1, 0, "").resolve(base))
        assertNull(base.replace(1, 8, "").resolve(base))
        for (start in listOf(0, 1)) {
            val changes = listOf(TextChange(0, 3, "a"), TextChange(start, start, "b"))
            assertNull(EditTransaction(base, changes, EditorSelection(0)).resolve(base))
        }
    }
}
