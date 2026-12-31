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

// 用户点击期间只发起一次读取。旧浏览器缺少 read 时仍可用 readText。
private fun readFormats(success: (String, String) -> Unit, failure: () -> Unit): Unit =
    js("""Promise.resolve().then(() => {
        const api = navigator.clipboard;
        if (!api.read) return api.readText().then(text => success(text, ''));
        return api.read().then(items => {
            const item = items.find(x => x.types.includes('text/plain') || x.types.includes('text/html'));
            const get = type => item && item.types.includes(type)
                ? item.getType(type).then(blob => blob.text()) : Promise.resolve('');
            return Promise.all([get('text/plain'), get('text/html').catch(() => '')])
                .then(values => success(values[0], values[1]));
        });
    }).catch(() => failure())""")

internal actual suspend fun Clipboard.readSmart(): PasteContent = suspendCancellableCoroutine { cont ->
    readFormats({ plain, html -> cont.resume(PasteContent(plain, html.ifEmpty { null })) },
        { cont.resumeWithException(IllegalStateException("剪贴板不可用")) })
}
