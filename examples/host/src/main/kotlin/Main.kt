import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.inkyi.markdown.compose.*
import com.inkyi.markdown.parser.CompletionItem
import java.nio.file.*
import java.nio.file.StandardCopyOption.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

// 示例只管理一个文件。协作进程共用锁，正文直接作为版本，保留换行和空白。
private class FileStore(val path: Path) : MarkdownStore {
    private fun read() = try {
        Files.readString(path)
    } catch (_: NoSuchFileException) {
        ""
    }

    override suspend fun load(id: String) = withContext(Dispatchers.IO) {
        val text = read()
        StoredMarkdown(text, text)
    }

    override suspend fun save(id: String, markdown: String, expectedVersion: String) = withContext(Dispatchers.IO) {
        val lock = path.resolveSibling("${path.fileName}.lock")
        java.nio.channels.FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            channel.lock().use {
                if (read() != expectedVersion) return@withContext null
                val temp = Files.createTempFile(path.parent, "pending", ".md")
                try {
                    Files.writeString(temp, markdown)
                    Files.move(temp, path, ATOMIC_MOVE, REPLACE_EXISTING)
                } finally {
                    Files.deleteIfExists(temp)
                }
                markdown
            }
        }
    }
}

private val marker = MarkdownTool("★", "插入星标") { replace(selection.start, selection.end, "★") }
private val options = MarkdownOptions(
    hiddenTools = setOf(MarkdownToolbarText.Outdent),
    extraTools = listOf(marker),
    slashCommands = listOf(CompletionItem("star 星标", "★ ")),
)

fun main(args: Array<String>) {
    if ("--check" in args) {
        runBlocking {
            val path = Files.createTempFile(Files.createDirectories(Path.of("build")), "check", ".md")
            val raw = "# 测试😀\r\n\t正文  \n"
            Files.writeString(path, raw)
            val store = FileStore(path)
            val session = DocumentSession.load("note", store)
            val editor = session.editor
            check(editor.applyTransaction(marker.transaction(editor.context())!!))
            check(session.save() && Files.readString(path) == "★$raw")
            check(session.refresh())
            check(session.editor.applyTransaction(marker.transaction(session.editor.context())!!))
            Files.writeString(path, raw)
            check(!session.close() && Files.readString(path) == raw)
            println("HOST_OK")
        }
        return
    }
    val session = runBlocking { DocumentSession.load("note", FileStore(Path.of("note.md").toAbsolutePath())) }
    application {
        val scope = rememberCoroutineScope()
        var status by remember { mutableStateOf("") }
        fun persist(exit: Boolean) {
            scope.launch {
                try {
                    if (exit && session.close()) exitApplication()
                    else if (!exit && session.save()) status = "已保存"
                    else status = "还有草稿或文件已变更，请保留窗口并检查"
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    status = "保存失败，草稿仍在窗口中"
                }
            }
        }
        Window(onCloseRequest = { persist(true) }, title = "note.md") {
            CompositionLocalProvider(LocalMarkdownOptions provides options) {
                Column(Modifier.fillMaxSize().padding(12.dp)) {
                    val editor = session.editor
                    // 仅对已确认并发布的正文启动延迟保存。写入开始后不随下一次输入取消。
                    LaunchedEffect(editor, editor.snapshot.revision) {
                        if (editor.snapshot.revision > 0) {
                            delay(800)
                            snapshotFlow { session.busy }.first { !it }
                            if (!session.closed && session.dirty) persist(false)
                        }
                    }
                    BasicText("保存   " + (if (session.dirty) "有未保存修改   " else "") + status,
                        Modifier.clickable(enabled = !session.busy) { persist(false) }.padding(6.dp))
                    if (editor.interruptedDraft != null) {
                        BasicText("确认保留中断的组词", Modifier.clickable { session.acceptInterruptedDraft() })
                    }
                    MarkdownToolbar(editor)
                    MarkdownEditor(editor, Modifier.weight(1f).fillMaxWidth(), mode = MarkdownEditorMode.LIVE_PREVIEW,
                        onMarkdownChange = { status = "" })
                }
            }
        }
    }
}
