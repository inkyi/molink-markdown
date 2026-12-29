package com.inkyi.markdown.compose

import android.content.ClipData
import androidx.compose.ui.platform.*

internal actual suspend fun Clipboard.copyPlain(text: String) = setClipEntry(ClipEntry(ClipData.newPlainText("code", text)))
