package com.inkyi.markdown.compose

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.inkyi.markdown.parser.*

internal const val IMAGE_SPACE = "\n\n\n\n"

internal data class ImageSlot(val offset: Int, val ref: MarkdownResource)

// 同一行的多张图按源码顺序排列。预留空间只存在于输出坐标。
internal fun MarkdownSyntax.imageSlots(caret: TextRange?): List<ImageSlot> {
    if (spans.size > DENSE_SPAN_LIMIT || spans.none { it.resource?.image == true }) return emptyList()
    val folds = FoldMap(spans, caret, null)
    return spans.mapNotNull { span ->
        val ref = span.resource?.takeIf { it.image } ?: return@mapNotNull null
        val lineEnd = source.text.indexOf('\n', span.range.endExclusive).let { if (it < 0) source.text.length else it }
        ImageSlot(folds.offset(lineEnd), ref)
    }
}

@Composable
internal fun InlineImages(slots: List<ImageSlot>, layout: TextLayoutResult, scroll: Int, viewport: Int, host: MarkdownResourceHost) {
    val text = layout.layoutInput.text.text
    for ((index, slot) in slots.withIndex()) {
        val at = slot.offset + index * IMAGE_SPACE.length
        if (!text.startsWith(IMAGE_SPACE, at)) continue
        val top = layout.getCursorRect(at + 1).top.toInt() - scroll
        val height = layout.getCursorRect(at + IMAGE_SPACE.length).bottom.toInt() - scroll - top
        if (top >= viewport || top + height <= 0 || height <= 0) continue
        key(slot.ref, index) {
            Box(Modifier.offset { IntOffset(0, top) }.height(with(androidx.compose.ui.platform.LocalDensity.current) {
                height.toDp()
            }).padding(vertical = 4.dp)) {
                ResourceImage(slot.ref, host)
            }
        }
    }
}
