package com.inkyi.markdown.sample

import com.inkyi.markdown.compose.MarkdownStore
import com.inkyi.markdown.compose.StoredMarkdown
import java.nio.file.*
import java.nio.file.StandardCopyOption.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 示例只管理一个文件。协作进程共用锁，版本区分文件缺失和空正文，保留换行和空白。
internal class FileStore(private val path: Path) : MarkdownStore {
    private fun read() = try {
        Files.readString(path)
    } catch (_: NoSuchFileException) {
        null
    }

    private fun version(text: String?) = if (text == null) "missing" else "file:$text"

    override suspend fun load(id: String) = withContext(Dispatchers.IO) {
        val text = read()
        StoredMarkdown(text.orEmpty(), version(text))
    }

    override suspend fun save(id: String, markdown: String, expectedVersion: String) = withContext(Dispatchers.IO) {
        val lock = path.resolveSibling("${path.fileName}.lock")
        java.nio.channels.FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            channel.lock().use {
                if (version(read()) != expectedVersion) return@withContext null
                val temp = Files.createTempFile(path.parent, "pending", ".md")
                try {
                    Files.writeString(temp, markdown)
                    Files.move(temp, path, ATOMIC_MOVE, REPLACE_EXISTING)
                } finally {
                    Files.deleteIfExists(temp)
                }
                version(markdown)
            }
        }
    }
}
