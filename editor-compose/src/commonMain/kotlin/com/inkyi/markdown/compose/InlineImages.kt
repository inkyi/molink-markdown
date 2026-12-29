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
import com.inkyi.markdown.core.EditContext
import kotlin.math.roundToInt
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.inkyi.markdown.parser.*

internal data class ImageSlot(val offset: Int, val ref: MarkdownResource, val width: Int?, val start: Int) {
    val space = "\n".repeat(width?.let { it / 10 + 1 } ?: 4)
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
        val lineEnd = text.indexOf('\n', span.range.endExclusive).let { if (it < 0) text.length else it }
        ImageSlot(folds.offset(lineEnd), ref, span.widthPercent, span.range.start)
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
        val top = layout.getCursorRect(at + 1).top.toInt() - scroll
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
    var preview by remember(slot.start) { mutableStateOf<Int?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val available = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val width = preview ?: slot.width
        val heightLimit = with(density) { 320.dp.toPx() }
        val scale = if (width == null) minOf(1f, available / bitmap.width, constraints.maxHeight.toFloat() / bitmap.height)
            else minOf(available * width / 100 / bitmap.width,
                minOf(constraints.maxHeight.toFloat(), heightLimit * width / 100) / bitmap.height)
        val w = with(density) { (bitmap.width * scale).toDp() }
        val h = with(density) { (bitmap.height * scale).toDp() }
        Box(Modifier.size(w, h)) {
            Image(bitmap, slot.ref.label, Modifier.fillMaxSize().clickable { host.tryOpen(slot.ref) })
        }
        if (state.canEdit && state.markdown == syntax.source.text) {
            val startWidth = slot.width ?: (bitmap.height * scale * 100 / heightLimit).roundToInt().coerceIn(10, 100)
            val touchSize = minOf(48.dp, maxWidth, maxHeight)
            val x = minOf(w / 2, (maxWidth - touchSize) / 2)
            val y = minOf(h / 2 - 9.dp, (maxHeight - touchSize) / 2)
            Box(Modifier.offset(x = x, y = y).size(touchSize)
                .semantics {
                    contentDescription = ui.text("拖动调整图片宽度", "Drag to resize image")
                    progressBarRangeInfo = ProgressBarRangeInfo((preview ?: startWidth).toFloat(), 10f..100f, 89)
                    setProgress { value ->
                        if (!value.isFinite()) return@setProgress false
                        val percent = value.roundToInt().coerceIn(10, 100)
                        state.context().resizeImage(syntax, percent, slot.start)?.let(state::applyTransaction) == true
                    }
                }
                .pointerHoverIcon(PointerIcon.Hand)
                .pointerInput(state, syntax.source, slot.start, available) {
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
                                base?.resizeImage(syntax, finalWidth, slot.start)?.let { state.applyTransaction(it) }
                            }
                        },
                    ) { change, delta ->
                        change.consume()
                        amount = (amount + 200 * delta / available).coerceIn(10f, 100f)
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
                BasicText("$it%", Modifier.align(Alignment.TopCenter)
                    .background(colors.accent, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
                    style = TextStyle(Color.White, 12.sp))
            }
        }
    }
}
