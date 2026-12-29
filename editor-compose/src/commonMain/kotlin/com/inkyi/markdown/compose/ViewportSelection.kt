package com.inkyi.markdown.compose

import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.*
import kotlinx.coroutines.*

/** 拖动期间仅绘制当前视口的选区。释放后才把全局坐标交给输入框。 */
internal class ViewportSelection(private val list: LazyListState) {
    private class Page(val start: Int, val result: TextLayoutResult, val visual: PageVisual?)
    private val pages = mutableMapOf<Any, Page>()
    private var range by mutableStateOf<TextRange?>(null)

    @Composable
    fun page(key: Any, start: Int, result: TextLayoutResult?, color: Color, visual: PageVisual?, committed: TextRange? = null): Modifier {
        DisposableEffect(key, start, result, visual) {
            if (result != null) pages[key] = Page(start, result, visual)
            onDispose { pages.remove(key) }
        }
        return Modifier.drawWithContent {
            drawContent()
            val selected = range ?: committed ?: return@drawWithContent
            val layout = result ?: return@drawWithContent
            val a = maxOf(0, selected.min - start)
            val b = selected.max - start
            if (b <= 0 || a >= layout.layoutInput.text.length) return@drawWithContent
            val from = visual?.display(a) ?: a
            val to = minOf(layout.layoutInput.text.length, visual?.display(b, true) ?: b)
            if (from < to) drawPath(layout.getPathForRange(from, to), color.copy(alpha = 0.28f))
        }
    }

    private fun hit(point: Offset, starting: Boolean = false): Int? {
        val info = list.layoutInfo
        val y = point.y.coerceIn(0f, (info.viewportEndOffset - 1).coerceAtLeast(0).toFloat())
        val item = info.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }
            ?: info.visibleItemsInfo.lastOrNull() ?: return null
        val page = pages[item.key] ?: return null
        val local = Offset(point.x, y - item.offset)
        val at = page.result.getOffsetForPosition(local)
        val visual = page.visual ?: return page.start + at
        val pos = visual.source(at)
        if (starting && visual.slots.any { slot ->
            val top = page.result.getCursorRect((visual.display(slot.offset, true) + 1).coerceAtMost(page.result.layoutInput.text.length)).top
            val bottom = page.result.getCursorRect(visual.display(slot.offset).coerceAtMost(page.result.layoutInput.text.length)).bottom
            local.y in top..bottom
        }) return null
        return page.start + pos
    }

    fun gestures(state: MarkdownEditorState, focus: () -> Unit) = Modifier.pointerInput(state, this) {
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (state.composition != null) return@awaitEachGesture
                if (down.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                val anchor = hit(down.position, starting = true) ?: return@awaitEachGesture
                val text = state.markdown
                var point = down.position
                var scrolling: Job? = null
                try {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        if (state.composition != null || text != state.markdown || currentEvent.changes.size > 1) break
                        if (range == null && (change.position - down.position).getDistance() < viewConfiguration.touchSlop) {
                            if (!change.pressed) break
                            continue
                        }
                        if (down.type == PointerType.Touch && change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis) break
                        point = change.position
                        change.consume()
                        hit(point)?.let { range = TextRange(anchor, it) }
                        if (!change.pressed) {
                            range?.let { selected ->
                                if (selected.max > text.length) return@let
                                state.inputState.edit { selection = selected }
                                focus()
                            }
                            break
                        }
                        if (scrolling == null) scrolling = launch {
                            while (isActive) {
                                withFrameNanos { }
                                val edge = 28f * density
                                val speed = point.y.coerceAtMost(edge) - edge +
                                    (point.y - size.height + edge).coerceAtLeast(0f)
                                if (speed != 0f && list.scrollBy(speed.coerceIn(-edge, edge)) != 0f) {
                                    hit(point)?.let { range = TextRange(anchor, it) }
                                }
                            }
                        }
                    }
                } finally {
                    scrolling?.cancel()
                    range = null
                }
            }
        }
    }
}
