package com.inkyi.markdown.compose

import androidx.compose.runtime.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class StoredMarkdown(val markdown: String, val version: String)

interface MarkdownStore {
    suspend fun load(id: String): StoredMarkdown

    /** 原子比较版本并保存，冲突返回 null，存储失败抛出异常。 */
    suspend fun save(id: String, markdown: String, expectedVersion: String): String?
}

/** 在 UI 线程调用。存储实现负责调度阻塞 IO。 */
@Stable
class DocumentSession private constructor(val id: String, private val store: MarkdownStore, initial: StoredMarkdown) {
    companion object {
        suspend fun load(id: String, store: MarkdownStore) = DocumentSession(id, store, store.load(id))
    }

    var editor by mutableStateOf(MarkdownEditorState(id, initial.markdown))
        private set
    private var saved by mutableStateOf(initial)
    var busy by mutableStateOf(false)
        private set
    val closed get() = editor.retired
    val dirty get() = editor.markdown != saved.markdown || pending
    private val pending get() = editor.pendingInput || editor.editingTable

    private suspend inline fun exclusive(action: () -> Boolean): Boolean {
        if (closed || busy || pending) return false
        busy = true
        return try { action() } finally { busy = false }
    }

    /** 用户明确接受被中断的组词后，才将候选正文作为普通修改处理。 */
    fun acceptInterruptedDraft(): Boolean {
        if (busy || closed || editor.composition != null || editor.interruptedDraft != editor.markdown) return false
        editor.acceptDraft()
        return true
    }

    suspend fun refresh(): Boolean = exclusive {
        if (dirty) return@exclusive false
        val next = store.load(id)
        currentCoroutineContext().ensureActive()
        if (dirty) return@exclusive false
        editor.retired = true
        saved = next
        editor = MarkdownEditorState(id, next.markdown)
        true
    }

    /** 保存期间仍可输入。只有最新内容已落盘才返回 true。 */
    suspend fun save(): Boolean = exclusive {
        if (dirty) {
            val text = editor.markdown
            val version = store.save(id, text, saved.version) ?: return@exclusive false
            saved = StoredMarkdown(text, version)
        }
        !dirty
    }

    suspend fun close(): Boolean {
        if (closed) return true
        if (!save()) return false
        currentCoroutineContext().ensureActive()
        editor.retired = true
        return true
    }
}
