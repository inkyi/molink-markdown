@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.inkyi.markdown.compose

import androidx.compose.ui.platform.Clipboard
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.*

private fun write(text: String, success: () -> Unit, failure: () -> Unit): Unit =
    js("navigator.clipboard.writeText(text).then(() => success(), () => failure())")

internal actual suspend fun Clipboard.copyPlain(text: String): Unit = suspendCancellableCoroutine { cont ->
    write(text, { cont.resume(Unit) }, { cont.resumeWithException(IllegalStateException("剪贴板不可用")) })
}
