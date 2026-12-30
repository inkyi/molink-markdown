@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.inkyi.markdown.compose

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import kotlinx.browser.document
import kotlinx.coroutines.suspendCancellableCoroutine
import org.w3c.dom.*
import org.w3c.dom.events.Event
import org.w3c.files.*
import kotlin.coroutines.*
import kotlin.io.encoding.Base64

private fun clipboard(event: Event): DataTransfer? = js("event.clipboardData")

private suspend fun File.decode(budget: ImagePixelBudget) = suspendCancellableCoroutine<String> { cont ->
    val reader = FileReader()
    reader.onload = { cont.resume(reader.result.toString().substringAfter(',')) }
    reader.onerror = { cont.resumeWithException(IllegalArgumentException("图片读取失败")) }
    cont.invokeOnCancellation { reader.abort() }
    reader.readAsDataURL(this)
}.let {
    val bitmap = org.jetbrains.skia.Image.makeFromEncoded(Base64.decode(it))
    budget.reserve(bitmap.width, bitmap.height)
    bitmap.toComposeImageBitmap()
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
