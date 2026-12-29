package com.inkyi.markdown.compose

import androidx.compose.ui.platform.*
import java.awt.datatransfer.StringSelection

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal actual suspend fun Clipboard.copyPlain(text: String) = setClipEntry(ClipEntry(StringSelection(text)))
