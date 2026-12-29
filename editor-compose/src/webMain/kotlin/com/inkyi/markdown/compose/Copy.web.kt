@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.inkyi.markdown.compose

import androidx.compose.ui.platform.Clipboard
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.*

private fun write(text: String, success: () -> Unit, failure: () -> Unit): Unit =
    js("Promise.resolve().then(() => navigator.clipboard.writeText(text)).then(() => success(), () => failure())")

internal actual suspend fun Clipboard.copyPlain(text: String): Unit = suspendCancellableCoroutine { cont ->
    write(text, { cont.resume(Unit) }, { cont.resumeWithException(IllegalStateException("剪贴板不可用")) })
}

private fun read(success: (String) -> Unit, failure: () -> Unit): Unit =
    js("Promise.resolve().then(() => navigator.clipboard.readText()).then(text => success(text), () => failure())")

internal actual suspend fun Clipboard.readPlain(): String? = suspendCancellableCoroutine { cont ->
    read({ cont.resume(it) }, { cont.resumeWithException(IllegalStateException("剪贴板不可用")) })
}
