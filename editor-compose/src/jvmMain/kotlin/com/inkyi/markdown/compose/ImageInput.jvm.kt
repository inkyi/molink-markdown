package com.inkyi.markdown.compose

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draganddrop.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import java.awt.Toolkit
import java.awt.datatransfer.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.*

internal fun Transferable.images(): (suspend (EditorLimits) -> List<ImageBitmap>)? = runCatching {
    when {
        isDataFlavorSupported(DataFlavor.javaFileListFlavor) -> {
            val files = (getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>()
            if (files.isEmpty() || files.any { it.extension.lowercase() !in setOf("jpg", "jpeg", "png", "gif", "bmp") }) return null
            val decode: suspend (EditorLimits) -> List<ImageBitmap> = { limits ->
                withContext(Dispatchers.IO) {
                    require(files.size <= limits.maxImagesPerBatch)
                    val budget = ImagePixelBudget(limits)
                    files.map { file ->
                        require(file.isFile && file.length() in 1..limits.maxImageBytes.toLong())
                        javax.imageio.stream.FileImageInputStream(file).use { stream ->
                            val reader = ImageIO.getImageReaders(stream).next()
                            try {
                                reader.input = stream
                                budget.reserve(reader.getWidth(0), reader.getHeight(0))
                                reader.read(0).toComposeImageBitmap()
                            } finally {
                                reader.dispose()
                            }
                        }
                    }
                }
            }
            decode
        }
        isDataFlavorSupported(DataFlavor.imageFlavor) -> {
            val image = getTransferData(DataFlavor.imageFlavor) as java.awt.Image
            val decode: suspend (EditorLimits) -> List<ImageBitmap> = { limits ->
                withContext(Dispatchers.Default) {
                    val w = image.getWidth(null)
                    val h = image.getHeight(null)
                    ImagePixelBudget(limits).reserve(w, h)
                    val copy = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
                    val g = copy.createGraphics()
                    try { check(g.drawImage(image, 0, 0, null)) } finally { g.dispose() }
                    listOf(copy.toComposeImageBitmap())
                }
            }
            decode
        }
        else -> null
    }
}.getOrNull()

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun platformImages(focused: Boolean, receive: ReceiveImages): Modifier {
    val latest by rememberUpdatedState(receive)
    val target = remember {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                latest(event.awtTransferable.images() ?: return false)
                return true
            }
        }
    }
    return Modifier.onPreviewKeyEvent {
        if (!focused || it.type != KeyEventType.KeyDown || it.key != Key.V || it.isShiftPressed ||
            !(it.isCtrlPressed || it.isMetaPressed)) return@onPreviewKeyEvent false
        val content = runCatching { Toolkit.getDefaultToolkit().systemClipboard.getContents(null) }.getOrNull()
        latest(content?.images() ?: return@onPreviewKeyEvent false)
        true
    }.dragAndDropTarget({ event ->
        val data = event.awtTransferable
        data.isDataFlavorSupported(DataFlavor.imageFlavor) || data.isDataFlavorSupported(DataFlavor.javaFileListFlavor)
    }, target)
}
