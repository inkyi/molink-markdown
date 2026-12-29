package com.inkyi.markdown.compose

import androidx.compose.ui.platform.*
import java.awt.datatransfer.StringSelection

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal actual suspend fun Clipboard.copyPlain(text: String) = setClipEntry(ClipEntry(StringSelection(text)))

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal actual suspend fun Clipboard.readPlain(): String? {
    val data = getClipEntry()?.nativeClipEntry as? java.awt.datatransfer.Transferable ?: return null
    val flavor = java.awt.datatransfer.DataFlavor.stringFlavor
    return if (data.isDataFlavorSupported(flavor)) data.getTransferData(flavor) as? String else null
}
