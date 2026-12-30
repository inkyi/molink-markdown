@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.inkyi.markdown.compose

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.khronos.webgl.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import kotlinx.browser.document
import kotlinx.coroutines.suspendCancellableCoroutine
import org.w3c.dom.*
import org.w3c.dom.events.Event
import org.w3c.files.*
import kotlin.coroutines.*

private fun clipboard(event: Event): DataTransfer? = js("event.clipboardData")

private suspend fun File.decode(budget: ImagePixelBudget) = suspendCancellableCoroutine<ArrayBuffer> { cont ->
    val reader = FileReader()
    reader.onload = { cont.resume(reader.result as ArrayBuffer) }
    reader.onerror = { cont.resumeWithException(IllegalArgumentException("图片读取失败")) }
    cont.invokeOnCancellation { reader.abort() }
    reader.readAsArrayBuffer(this)
}.let { buffer ->
    val bytes = Int8Array(buffer)
    val data = Data.makeFromBytes(ByteArray(bytes.length) { bytes[it] })
    try {
        val codec = Codec.makeFromData(data)
        try {
            // 读取头部后先校验尺寸，再分配完整像素。
            val size = codec.size
            budget.reserve(size.x, size.y)
            val pixels = org.jetbrains.skia.Bitmap()
            try {
                check(pixels.allocPixels(codec.imageInfo))
                codec.readPixels(pixels)
                pixels.asComposeImageBitmap()
            } catch (failure: Throwable) {
                pixels.close()
                throw failure
            }
        } finally {
            codec.close()
        }
    } finally {
        data.close()
    }
}

@Composable
internal actual fun platformImages(focused: Boolean, receive: ReceiveImages): Modifier {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val density = LocalDensity.current.density
    val active by rememberUpdatedState(focused)
    val latest by rememberUpdatedState(receive)
    DisposableEffect(density) {
        val listener: (Event) -> Unit = handler@{ event ->
            if (event.defaultPrevented) return@handler
            val files = when (event) {
                is DragEvent -> {
                    if (!bounds.contains(Offset(event.clientX * density, event.clientY * density))) return@handler
                    val data = event.dataTransfer ?: return@handler
                    if (event.type == "dragover") {
                        if ((0 until data.items.length).any { data.items[it]?.type?.startsWith("image/") == true }) event.preventDefault()
                        return@handler
                    }
                    data.files
                }
                else -> if (active && event.type == "paste") clipboard(event)?.files else null
            } ?: return@handler
            val images = (0 until files.length).mapNotNull { files[it] }
            if (images.isEmpty() || images.any { !it.type.startsWith("image/") }) return@handler
            event.preventDefault()
            event.stopImmediatePropagation()
            latest { limits ->
                require(images.size <= limits.maxImagesPerBatch && images.all { it.size.toDouble() <= limits.maxImageBytes })
                val budget = ImagePixelBudget(limits)
                images.map { it.decode(budget) }
            }
        }
        val names = listOf("paste", "dragover", "drop")
        names.forEach { document.addEventListener(it, listener, true) }
        onDispose { names.forEach { document.removeEventListener(it, listener, true) } }
    }
    return Modifier.onGloballyPositioned { bounds = it.boundsInWindow() }
}
