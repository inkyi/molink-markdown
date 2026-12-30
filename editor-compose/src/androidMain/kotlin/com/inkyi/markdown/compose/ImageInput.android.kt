package com.inkyi.markdown.compose

import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal actual fun platformImages(focused: Boolean, receive: ReceiveImages): Modifier {
    val resolver = LocalContext.current.contentResolver
    return Modifier.contentReceiver(ReceiveContentListener { content ->
        val data = content.clipEntry.clipData
        val uris = (0 until data.itemCount).map { data.getItemAt(it).uri ?: return@ReceiveContentListener content }
        if (uris.isEmpty() || uris.any { it.scheme != "content" ||
                runCatching { resolver.getType(it) }.getOrNull()?.startsWith("image/") != true }
        ) return@ReceiveContentListener content
        receive { limits ->
            withContext(Dispatchers.IO) {
                require(uris.size <= limits.maxImagesPerBatch)
                val budget = ImagePixelBudget(limits)
                uris.map { uri ->
                    val bytes = requireNotNull(resolver.openInputStream(uri)).use { stream ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = stream.read(buf)
                            if (n < 0) break
                            require(n <= limits.maxImageBytes - out.size())
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    }
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    budget.reserve(opts.outWidth, opts.outHeight)
                    requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)).asImageBitmap()
                }
            }
        }
        null
    })
}
