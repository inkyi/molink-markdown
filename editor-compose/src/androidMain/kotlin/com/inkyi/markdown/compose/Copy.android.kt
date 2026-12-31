package com.inkyi.markdown.compose

import android.content.ClipData
import androidx.compose.ui.platform.*

internal actual suspend fun Clipboard.copyPlain(text: String) = setClipEntry(ClipEntry(ClipData.newPlainText("code", text)))

internal actual suspend fun Clipboard.readPlain(): String? {
    val clip = getClipEntry()?.clipData ?: return null
    // 不主动打开 URI，也不把图片路径当作正文插入。
    return (0 until clip.itemCount).map { clip.getItemAt(it).text?.toString() ?: return null }
        .takeIf { it.isNotEmpty() }?.joinToString("\n")
}

internal actual suspend fun Clipboard.readSmart(): PasteContent {
    val clip = getClipEntry()?.clipData ?: return PasteContent(null, null)
    if (clip.itemCount == 1) {
        val item = clip.getItemAt(0)
        return PasteContent(item.text?.toString(), item.htmlText)
    }
    val text = (0 until clip.itemCount).map {
        clip.getItemAt(it).text?.toString() ?: return PasteContent(null, null)
    }
    return PasteContent(text.joinToString("\n"), null)
}
