package com.inkyi.markdown.compose

import androidx.compose.ui.graphics.ImageBitmap
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 解码、权限、缓存和链接打开由宿主控制。默认不读取磁盘或网络。 */
interface MarkdownResourceHost {
    suspend fun loadImage(resource: MarkdownResource): ImageBitmap?
    fun open(resource: MarkdownResource)
}

enum class ImportResult { INSERTED, CANCELLED, INVALID, STALE, BLOCKED, FAILED }

suspend fun MarkdownEditorState.importResources(importer: MarkdownResourceImporter): ImportResult =
    importWhenAvailable(importer) { true }

internal suspend fun MarkdownEditorState.importWhenAvailable(
    importer: MarkdownResourceImporter,
    available: () -> Boolean,
): ImportResult {
    if (!available() || !canEdit) return ImportResult.BLOCKED
    val original = context()
    val generation = mountGeneration
    val items = try {
        importer.importResources()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        return ImportResult.FAILED
    }
    currentCoroutineContext().ensureActive()
    if (items.isEmpty()) return ImportResult.CANCELLED
    if (!available() || generation != mountGeneration || !canEdit) return ImportResult.STALE
    val edit = original.insertResources(items) ?: return ImportResult.INVALID
    if (!applyTransaction(edit)) return ImportResult.STALE
    return ImportResult.INSERTED
}

internal inline fun deliverToHost(action: () -> Unit) {
    try {
        action()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        // 打开资源或通知失败不能撤销已经完成的正文事务。
    }
}

internal fun MarkdownResourceHost.tryOpen(resource: MarkdownResource) = deliverToHost { open(resource) }
