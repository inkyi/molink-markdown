package com.inkyi.markdown.compose

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.inkyi.markdown.parser.*

internal data class ImageSlot(val offset: Int, val ref: MarkdownResource, val width: Int?) {
    val space = "\n".repeat(width?.let { it / 10 + 1 } ?: 4)
}

@Composable
internal fun ImageSizes(state: MarkdownEditorState, syntax: MarkdownSyntax, colors: MarkdownColors) {
    Row {
        for (width in listOf(25, 50, 75, 100, null)) {
            val title = width?.let { "$it%" } ?: "默认"
            Tool(title, "图片宽度$title", colors, state.canEdit) {
                state.context().resizeImage(syntax, width)?.let { state.applyTransaction(it) }
                state.focusEditor()
            }
        }
    }
}

// 同一行的多张图按源码顺序排列。预留空间只存在于输出坐标。
internal fun MarkdownSyntax.imageSlots(caret: TextRange?): List<ImageSlot> {
    if (spans.size > DENSE_SPAN_LIMIT || spans.none { it.resource?.image == true }) return emptyList()
    val folds = FoldMap(spans, caret, null)
    return spans.mapNotNull { span ->
        val ref = span.resource?.takeIf { it.image } ?: return@mapNotNull null
        val lineEnd = source.text.indexOf('\n', span.range.endExclusive).let { if (it < 0) source.text.length else it }
        ImageSlot(folds.offset(lineEnd), ref, span.widthPercent)
    }
}

@Composable
internal fun InlineImages(slots: List<ImageSlot>, layout: TextLayoutResult, scroll: Int, viewport: Int, host: MarkdownResourceHost) {
    val text = layout.layoutInput.text.text
    var added = 0
    for ((index, slot) in slots.withIndex()) {
        val at = slot.offset + added
        added += slot.space.length
        if (!text.startsWith(slot.space, at)) continue
        val top = layout.getCursorRect(at + 1).top.toInt() - scroll
        val height = layout.getCursorRect(at + slot.space.length).bottom.toInt() - scroll - top
        if (top >= viewport || top + height <= 0 || height <= 0) continue
        key(slot.ref, index) {
            Box(Modifier.offset { IntOffset(0, top) }.height(with(androidx.compose.ui.platform.LocalDensity.current) {
                height.toDp()
            }).padding(vertical = 4.dp)) {
                ResourceImage(slot.ref, host, slot.width)
            }
        }
    }
}
