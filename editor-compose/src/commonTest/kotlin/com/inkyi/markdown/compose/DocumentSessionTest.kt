package com.inkyi.markdown.compose

import kotlinx.coroutines.test.runTest
import kotlin.test.*

class DocumentSessionTest {
    private class Store : MarkdownStore {
        var data = StoredMarkdown("中文😀\r\n\t**a**  \n", "1")
        var during: () -> Unit = {}
        override suspend fun load(id: String) = data.also { during() }
        override suspend fun save(id: String, markdown: String, expectedVersion: String): String? {
            during()
            if (data.version != expectedVersion) return null
            data = StoredMarkdown(markdown, (expectedVersion.toInt() + 1).toString())
            return data.version
        }
    }

    private fun MarkdownEditorState.type() = applyTransaction(context().replace(0, 0, "拼😀"))

    @Test fun preserveEditsAndRejectStaleWrites() = runTest {
        val store = Store()
        val doc = DocumentSession.load("a", store)
        val old = doc.editor
        store.during = { old.type() }
        assertFalse(doc.refresh())
        assertSame(old, doc.editor)
        assertFalse(doc.close())
        assertTrue(doc.dirty)
        store.during = { error("disk") }
        assertFailsWith<IllegalStateException> { doc.close() }
        assertFalse(doc.busy)
        store.during = {}
        store.data = store.data.copy(version = "8")
        assertFalse(doc.close())
        assertTrue(old.type())
    }

    @Test fun pendingTableAndCancellationKeepSessionOpen() = runTest {
        val store = Store()
        val doc = DocumentSession.load("a", store)
        doc.editor.tableBase = doc.editor.context()
        assertFalse(doc.close())
        assertFalse(doc.refresh())
        doc.editor.tableBase = null
        assertTrue(doc.editor.type())
        store.during = { throw kotlinx.coroutines.CancellationException() }
        assertFailsWith<kotlinx.coroutines.CancellationException> { doc.save() }
        assertFalse(doc.busy)
        assertTrue(doc.dirty)
        assertFalse(doc.closed)
    }

    @Test fun roundTripAndRetireOldEditor() = runTest {
        val store = Store()
        val doc = DocumentSession.load("a", store)
        val old = doc.editor
        val source = old.markdown
        repeat(60) {
            repeat(10) { assertTrue(old.type()) }
            repeat(10) { assertTrue(old.undo()) }
            assertEquals(source, old.markdown)
            repeat(10) { assertTrue(old.redo()) }
            repeat(10) { assertTrue(old.undo()) }
        }
        assertFalse(doc.dirty)
        assertTrue(doc.refresh())
        assertFalse(old.type())
        assertTrue(doc.editor.type())
        assertTrue(doc.close())
        assertEquals("拼😀" + source, store.data.markdown)
        assertFalse(doc.editor.type())
    }

    @Test fun refreshRetainsLimitsAndRetiresSearch() = runTest {
        val session = DocumentSession.load("a", Store())
        val previous = session.editor
        val limits = EditorLimits(maxReplacementLength = 16, maxImagesPerBatch = 1)
        previous.limits = limits
        assertTrue(session.refresh())
        assertEquals(limits, session.editor.limits)
        previous.search.open()
        assertFalse(previous.search.visible)
    }

    @Test fun closeRetriesWithLatestVersionAfterConcurrentInput() = runTest {
        val store = Store()
        val session = DocumentSession.load("a", store)
        assertTrue(session.editor.type())
        val first = session.editor.markdown
        store.during = { assertTrue(session.editor.type()) }
        assertFalse(session.close())
        assertFalse(session.closed)
        assertTrue(session.dirty)
        assertEquals(first, store.data.markdown)
        store.during = {}
        assertTrue(session.close())
        assertEquals("拼😀" + first, store.data.markdown)
        assertEquals("3", store.data.version)
        assertTrue(session.closed)
    }
}
