package com.inkyi.markdown.compose

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.inkyi.markdown.parser.MarkdownResource
import kotlinx.coroutines.*

/** 宿主按顺序存储图片，返回长期有效的资源地址。 */
interface MarkdownImageHost : MarkdownResourceHost {
    suspend fun storeImages(images: List<ImageBitmap>): List<MarkdownResource>
    fun onImageImport(result: ImportResult)
}

/** 按批次扣减像素预算，拒绝无效尺寸。 */
internal class ImagePixelBudget(limits: EditorLimits = EditorLimits()) {
    private var remaining = limits.maxTotalPixels

    fun reserve(width: Int, height: Int) {
        require(width > 0 && height > 0)
        val pixels = width.toLong() * height
        require(pixels <= remaining)
        remaining -= pixels
    }
}

internal typealias ReceiveImages = (suspend (EditorLimits) -> List<ImageBitmap>) -> Unit

@Composable
internal fun imageInput(state: MarkdownEditorState, host: MarkdownResourceHost?, focused: Boolean): Modifier {
    // 组词期间保持 Android 内容接收器挂载，导入事务仍会校验 canEdit。
    if (host !is MarkdownImageHost) return Modifier
    val scope = rememberCoroutineScope()
    return platformImages(focused && state.canEdit) { load ->
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = state.importResources {
                val limits = state.limits
                val images = load(limits)
                require(images.size in 1..limits.maxImagesPerBatch)
                val refs = host.storeImages(images)
                require(refs.size == images.size && refs.all { it.image })
                refs
            }
            deliverToHost { host.onImageImport(result) }
        }
    }
}

@Composable
internal expect fun platformImages(focused: Boolean, receive: ReceiveImages): Modifier
