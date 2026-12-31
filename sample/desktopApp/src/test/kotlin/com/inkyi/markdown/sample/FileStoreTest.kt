package com.inkyi.markdown.sample

import com.inkyi.markdown.compose.DocumentSession
import com.inkyi.markdown.compose.MarkdownLanguage
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class FileStoreTest {
    @Test
    fun saveRefreshAndRejectExternalChanges() = runBlocking {
        val dir = Files.createTempDirectory("markdown-sample")
        try {
            val path = dir.resolve("note.md")
            val raw = "# 测试😀\r\n\t正文  \n"
            Files.writeString(path, raw)
            val session = DocumentSession.load("note", FileStore(path))
            val marker = sampleOptions(MarkdownLanguage.Chinese).extraTools.single()
            fun insertStar() {
                val editor = session.editor
                assertTrue(editor.applyTransaction(marker.transaction(editor.context())!!))
            }
            insertStar()
            assertTrue(session.save())
            assertEquals("★$raw", Files.readString(path))
            assertTrue(session.refresh())
            assertEquals("★$raw", session.editor.markdown)
            insertStar()
            Files.writeString(path, raw)
            assertFalse(session.close())
            assertTrue(session.dirty)
            assertFalse(session.closed)
            assertEquals(raw, Files.readString(path))
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun externalCreationOrDeletionOfEmptyFileIsAConflict() = runBlocking {
        val dir = Files.createTempDirectory("markdown-empty")
        try {
            val path = dir.resolve("note.md")
            val store = FileStore(path)
            val missing = store.load("note")
            Files.createFile(path)
            val empty = store.load("note")
            assertEquals(null, store.save("note", "覆盖", missing.version))
            assertEquals("", Files.readString(path))
            Files.delete(path)
            assertEquals(null, store.save("note", "重建", empty.version))
            assertFalse(Files.exists(path))
            val version = store.save("note", "新文件", missing.version)
            assertEquals("新文件", Files.readString(path))
            assertEquals(version, store.load("note").version)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }
}
