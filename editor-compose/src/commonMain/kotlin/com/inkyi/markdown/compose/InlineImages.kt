package com.inkyi.markdown.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.text.input.*
import com.inkyi.markdown.core.EditContext
import com.inkyi.markdown.core.SourceRange
import kotlin.math.roundToInt
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.inkyi.markdown.parser.*

internal data class ImageSlot(
    val offset: Int,
    val ref: MarkdownResource,
    val width: Int?,
    val range: SourceRange,
    val marker: SourceRange?,
    val standalone: Boolean,
) {
    // 独占一行的图片直接复用引用行，行内图片仍排在文字下方。
    val space = "\n".repeat((width?.let { it / 10 + 1 } ?: 4) - if (standalone) 1 else 0)
}

/** 同一行可有多张图。区间结束位置不包含恰好从该位置开始的预留行。 */
internal class ImageOffsets private constructor(val slots: List<ImageSlot>) {
    companion object {
        val Empty = ImageOffsets(emptyList())
        fun of(slots: List<ImageSlot>) = if (slots.isEmpty()) Empty else ImageOffsets(slots)
    }

    private val prefix = IntArray(slots.size + 1).apply {
        slots.forEachIndexed { i, slot -> this[i + 1] = this[i] + slot.space.length }
    }

    fun display(offset: Int, ending: Boolean = false): Int {
        var low = 0
        var high = slots.size
        while (low < high) {
            val mid = (low + high) ushr 1
            val at = slots[mid].offset
            if (at < offset || !ending && at == offset) low = mid + 1 else high = mid
        }
        return offset + prefix[low]
    }
}

internal fun imageSlot(
    text: String, range: SourceRange, ref: MarkdownResource, width: Int?,
    caret: TextRange?, ime: TextRange?, limit: Int = text.length, display: (Int) -> Int,
): ImageSlot? {
    // 端点在引用外，插入完成后仍显示预览。进入引用时连同预留行一起撤掉。
    fun intersects(value: TextRange?) =
        value != null && value.min < range.endExclusive && value.max > range.start
    if (intersects(caret) || intersects(ime)) return null
    val end = range.endExclusive
    val lineEnd = text.indexOf('\n', end).let { if (it < 0) limit else minOf(it, limit) }
    val marker = if ((range.start until end).any { text[it] in "\r\n" }) null
        else SourceRange(display(range.start), display(end))
    val standalone = marker != null && (range.start == 0 || text[range.start - 1] == '\n') &&
        (end == lineEnd || end + 1 == lineEnd && text[end] == '\r')
    return ImageSlot(display(lineEnd), ref, width, range, marker, standalone)
}

// 仅替换显示缓冲区，保留原文坐标供选区、缩放和撤销使用。
internal fun TextFieldBuffer.reserveImages(slots: List<ImageSlot>) {
    for (slot in slots.asReversed()) slot.marker?.let {
        replace(it.start, it.endExclusive, "\u200B".repeat(it.endExclusive - it.start))
    }
    for (slot in slots.asReversed()) insert(slot.offset, slot.space)
}

@Composable
internal fun ImageSizes(state: MarkdownEditorState, syntax: MarkdownSyntax, colors: MarkdownColors) {
    val ui = LocalMarkdownLanguage.current
    val current = syntax.imageAt(state.selection.min, state.selection.max)?.widthPercent
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        for (width in listOf(25, 50, 75, 100, null)) {
            val title = width?.let { "$it%" } ?: ui.text("默认", "Default")
            Tool(title, ui.text("图片宽度$title", "Image width $title"), colors, state.canEdit, active = current == width) {
                state.context().resizeImage(syntax, width)?.let { state.applyTransaction(it) }
                state.focusEditor()
            }
        }
        if (current != null && current % 25 != 0) {
            BasicText("$current%", Modifier.align(Alignment.CenterVertically).padding(horizontal = 6.dp),
                style = TextStyle(colors.accent, 13.sp))
        }
    }
}

// 同一行的多张图按源码顺序排列。预留空间只存在于输出坐标。
internal fun MarkdownSyntax.imageSlots(caret: TextRange?, text: String = source.text, ime: TextRange? = null): List<ImageSlot> {
    if (spans.size > DENSE_SPAN_LIMIT || spans.none { it.resource?.image == true }) return emptyList()
    val visible = editorSpans(text, caret?.end ?: 0)
    val folds = FoldMap(visible, caret, ime)
    return visible.mapNotNull { span ->
        val ref = span.resource?.takeIf { it.image } ?: return@mapNotNull null
        imageSlot(text, span.range, ref, span.widthPercent, caret, ime, display = folds::offset)
    }
}

@Composable
internal fun InlineImages(slots: List<ImageSlot>, layout: TextLayoutResult, scroll: Int, viewport: Int, host: MarkdownResourceHost,
    state: MarkdownEditorState, syntax: MarkdownSyntax, colors: MarkdownColors) {
    val text = layout.layoutInput.text.text
    var added = 0
    for ((index, slot) in slots.withIndex()) {
        val at = slot.offset + added
        added += slot.space.length
        if (!text.startsWith(slot.space, at)) continue
        val top = layout.getCursorRect(if (slot.standalone) at else at + 1).top.toInt() - scroll
        val height = layout.getCursorRect(at + slot.space.length).bottom.toInt() - scroll - top
        if (top >= viewport || top + height <= 0 || height <= 0) continue
        key(slot.ref, index) {
            Box(Modifier.offset { IntOffset(0, top) }.height(with(androidx.compose.ui.platform.LocalDensity.current) {
                height.toDp()
            }).padding(vertical = 4.dp)) {
                ResizePreview(slot, host, state, syntax, colors)
            }
        }
    }
}

// 以图片引用起点区分同一地址的多处插图，拖动期间不改正文。
@Composable
private fun ResizePreview(slot: ImageSlot, host: MarkdownResourceHost, state: MarkdownEditorState,
    syntax: MarkdownSyntax, colors: MarkdownColors) {
    val ui = LocalMarkdownLanguage.current
    val bitmap = resourceBitmap(slot.ref, host, colors) ?: return
    val density = LocalDensity.current
    var preview by remember(slot.range.start) { mutableStateOf<Int?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        val available = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val width = preview ?: slot.width
        val heightLimit = with(density) { 320.dp.toPx() }
        val scale = if (width == null) minOf(1f, available / bitmap.width, constraints.maxHeight.toFloat() / bitmap.height)
            else minOf(available * width / 100 / bitmap.width,
                minOf(constraints.maxHeight.toFloat(), heightLimit * width / 100) / bitmap.height)
        val w = with(density) { (bitmap.width * scale).toDp() }
        val h = with(density) { (bitmap.height * scale).toDp() }
        Box(Modifier.size(w, h)) {
            Image(bitmap, slot.ref.label, Modifier.fillMaxSize().clickable {
                if (state.readOnly) {
                    host.tryOpen(slot.ref)
                } else if (state.canEdit && state.markdown == syntax.source.text) {
                    // 光标放在替代文本开头，不改正文或撤销历史。
                    state.inputState.edit { selection = TextRange(slot.range.start + 2) }
                    state.focusEditor()
                }
            })
        }
        if (state.canEdit && state.markdown == syntax.source.text) {
            val startWidth = slot.width ?: (bitmap.height * scale * 100 / heightLimit).roundToInt().coerceIn(10, 100)
            val touchSize = minOf(48.dp, maxWidth, maxHeight)
            val x = (w - touchSize / 2).coerceIn(0.dp, maxWidth - touchSize)
            val y = minOf(h / 2 - 9.dp, (maxHeight - touchSize) / 2)
            Box(Modifier.offset(x = x, y = y).size(touchSize)
                .semantics {
                    contentDescription = ui.text("拖动调整图片宽度", "Drag to resize image")
                    progressBarRangeInfo = ProgressBarRangeInfo((preview ?: startWidth).toFloat(), 10f..100f, 89)
                    setProgress { value ->
                        if (!value.isFinite()) return@setProgress false
                        val percent = value.roundToInt().coerceIn(10, 100)
                        state.context().resizeImage(syntax, percent, slot.range.start)?.let(state::applyTransaction) == true
                    }
                }
                .pointerHoverIcon(PointerIcon.Hand)
                .pointerInput(state, syntax.source, slot.range.start, available) {
                    var amount = 0f
                    var base: EditContext? = null
                    detectHorizontalDragGestures(
                        onDragStart = {
                            base = state.context()
                            amount = startWidth.toFloat()
                        },
                        onDragCancel = { preview = null },
                        onDragEnd = {
                            val finalWidth = preview
                            preview = null
                            if (finalWidth != null) {
                                base?.resizeImage(syntax, finalWidth, slot.range.start)?.let { state.applyTransaction(it) }
                            }
                        },
                    ) { change, delta ->
                        change.consume()
                        amount = (amount + 100 * delta / available).coerceIn(10f, 100f)
                        preview = amount.roundToInt()
                    }
                }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(15.dp).background(colors.accent, RoundedCornerShape(4.dp))
                    .border(1.dp, Color.White, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(9.dp)) {
                        drawLine(Color.White, Offset(0f, size.height), Offset(size.width, 0f), 1.5.dp.toPx())
                    }
                }
            }
            preview?.let {
                BasicText("$it%", Modifier.align(Alignment.TopStart)
                    .background(colors.accent, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
                    style = TextStyle(Color.White, 12.sp))
            }
        }
    }
}
