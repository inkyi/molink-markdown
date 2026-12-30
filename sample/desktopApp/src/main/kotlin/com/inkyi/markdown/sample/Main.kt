package com.inkyi.markdown.sample

import androidx.compose.runtime.*
import androidx.compose.ui.window.*
import com.inkyi.markdown.compose.DocumentSession
import java.nio.file.Path
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

fun main(args: Array<String>) {
    require(args.isEmpty() || (args.size == 2 && args[0] == "--file")) { "Usage: [--file <path>]" }
    val path = args.getOrNull(1)?.let { Path.of(it).toAbsolutePath() }
    val session = path?.let { runBlocking { DocumentSession.load(it.fileName.toString(), FileStore(it)) } }
    application {
        if (session == null) {
            Window(onCloseRequest = ::exitApplication, title = "Molink Markdown") { App() }
        } else {
            FileWindow(session)
        }
    }
}

@Composable
private fun ApplicationScope.FileWindow(session: DocumentSession) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<SaveStatus?>(null) }
    fun persist(exit: Boolean) {
        scope.launch {
            snapshotFlow { session.busy }.first { !it }
            if (session.closed) return@launch
            try {
                if (exit) {
                    if (session.close()) exitApplication() else status = SaveStatus.Unsaved
                } else {
                    status = if (session.save()) SaveStatus.Saved else SaveStatus.Unsaved
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = SaveStatus.Failed
            }
        }
    }
    Window(onCloseRequest = { persist(true) }, title = session.id) {
        val editor = session.editor
        // 下一次输入只重置延迟，不取消已经开始的写入。
        LaunchedEffect(editor, editor.snapshot.revision) {
            status = null
            if (editor.snapshot.revision > 0) {
                delay(800)
                if (session.dirty) persist(false)
            }
        }
        FileApp(session, status) { persist(false) }
    }
}
