package com.inkyi.markdown.compose

import androidx.compose.ui.platform.*
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal actual suspend fun Clipboard.copyPlain(text: String) = setClipEntry(ClipEntry(StringSelection(text)))

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal actual suspend fun Clipboard.readPlain(): String? {
    val data = getClipEntry()?.nativeClipEntry as? Transferable ?: return null
    return withContext(Dispatchers.IO) { data.plainText() }
}

// 部分原生应用只提供带字符集的文本流。禁止将 HTML、文件或图片隐式转换为正文。
internal fun Transferable.plainText(): String? {
    if (isDataFlavorSupported(DataFlavor.stringFlavor)) return getTransferData(DataFlavor.stringFlavor) as? String
    val plain = transferDataFlavors.filter { it.isMimeTypeEqual("text/plain") }
    val flavor = DataFlavor.selectBestTextFlavor(plain.toTypedArray()) ?: return null
    return flavor.getReaderForText(this).use { it.readText() }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal actual suspend fun Clipboard.readSmart(): PasteContent {
    val data = getClipEntry()?.nativeClipEntry as? Transferable ?: return PasteContent(null, null)
    return withContext(Dispatchers.IO) { data.richText() }
}

internal fun Transferable.richText(): PasteContent {
    // 同一次剪贴板快照中分别取两种表示，避免权限或格式变化时混用不同内容。
    val flavor = DataFlavor.selectBestTextFlavor(transferDataFlavors.filter { it.isMimeTypeEqual("text/html") }.toTypedArray())
    val html = try {
        flavor?.getReaderForText(this)?.use { it.readText() }
    } catch (_: java.io.IOException) { null }
    return PasteContent(plainText(), html)
}
