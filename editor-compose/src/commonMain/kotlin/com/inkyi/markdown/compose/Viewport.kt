package com.inkyi.markdown.compose

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.*
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*


internal const val VIEWPORT_THRESHOLD = 32768

/** 以换行优先分段，超长单行也有界。分界不切开 CRLF 或 UTF-16 代理对。 */
internal fun viewportPages(text: String): List<Int> = buildList {
    add(0)
    var lines = 0
    var at = 0
    while (at < text.length) {
        val ch = text[at++]
        if (ch == '\n') lines++
        if (lines < 24 && at - last() < 1536) continue
        if (at < text.length && (ch.isHighSurrogate() || ch == '\r')) continue
        add(at)
        lines = 0
    }
}

internal fun List<Int>.pageAt(offset: Int) = binarySearch(offset).let { if (it < 0) -it - 2 else it }

@Composable
internal fun ViewportEditor(
    state: MarkdownEditorState,
    colors: MarkdownColors,
    locked: Boolean,
    focus: FocusRequester,
    onFocus: (Boolean) -> Unit,
) {
    val text = state.markdown
    val pages = remember(text) { viewportPages(text) }
    val cursor = state.selection
    val ime = state.composition
    val startOffset = minOf(cursor.min, ime?.min ?: cursor.min)
    val endOffset = maxOf(cursor.max, ime?.max ?: cursor.max)
    val first = (pages.pageAt(startOffset) - 1).coerceAtLeast(0)
    val last = (pages.pageAt(endOffset) + 1).coerceAtMost(pages.lastIndex)
    val list = rememberLazyListState(first)
    val style = TextStyle(color = colors.text, fontSize = 17.sp, lineHeight = 29.sp)
    var hasFocus by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf(false) }
    val scroll = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val begin = pages[first]
    val limit = pages.getOrNull(last + 1) ?: text.length
    val end = if (last + 1 < pages.size && text[limit - 1] == '\n') limit - 1 else limit
    var previousPage by remember { mutableIntStateOf(first) }
    SideEffect {
        if (previousPage != first) {
            list.requestScrollToItem(first)
            if (hasFocus) request = true
            previousPage = first
        }
    }
    LaunchedEffect(first, cursor, request, layout) {
        // 避免在组合应用期间同步触发 LazyColumn 的二次测量。
        if (list.layoutInfo.visibleItemsInfo.none { it.index == first && it.key == "active" }) {
            list.requestScrollToItem(first)
        }
        withFrameNanos { }
        if (request) {
            withFrameNanos { }
            focus.requestFocus()
            request = false
        }
        val result = layout ?: return@LaunchedEffect
        if (result.layoutInput.text.length == end - begin) {
            scroll.bringIntoView(result.getCursorRect((cursor.end - begin).coerceIn(0, end - begin)))
        }
    }

    val leftEdge by rememberUpdatedState(begin)
    val rightEdge by rememberUpdatedState(end)
    val priorLength by rememberUpdatedState(text.length)
    val drag = remember(list) { ViewportSelection(list) }
    LazyColumn(Modifier.fillMaxSize().then(drag.gestures(state) { request = true }), state = list) {
        items(pages.size - (last - first), key = { if (it == first) "active" else "block-$it" }) { index ->
            if (index == first) {
                val container = androidx.compose.ui.layout.LocalPinnableContainer.current
                DisposableEffect(container) {
                    val handle = container?.pin()
                    onDispose { handle?.release() }
                }
                BasicTextField(
                    state = state.inputState,
                    modifier = Modifier.fillMaxWidth().then(drag.page("active", begin, layout, colors.accent))
                        .focusRequester(focus)
                        .onFocusChanged {
                            hasFocus = it.isFocused
                            onFocus(it.isFocused)
                        }
                        .bringIntoViewRequester(scroll)
                        .onPreviewKeyEvent { event ->
                            state.handleShortcut(event) || state.crossEdge(event, begin, end)
                        },
                    inputTransformation = remember(state) {
                        InputTransformation {
                            // 变换边缘可能映射到一整段隐藏正文，禁止用户输入碰到视口外的原文。
                            val left = minOf(leftEdge, originalSelection.min)
                            val right = maxOf(rightEdge, originalSelection.max).coerceAtMost(originalText.length)
                            val tail = originalText.length - right
                            val result = asCharSequence().toString()
                            val original = originalText.toString()
                            if (length < left + tail || !result.regionMatches(0, original, 0, left) ||
                                !result.regionMatches(length - tail, original, right, tail)
                            ) revertAllChanges()
                        }.then(state.listInput())
                    },
                    textStyle = style,
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accent),
                    readOnly = locked,
                    onTextLayout = { get -> layout = get() },
                    outputTransformation = remember(state) {
                        OutputTransformation {
                            val left = minOf(leftEdge, selection.min, length, state.composition?.min ?: length)
                            val right = maxOf(selection.max, state.composition?.max ?: 0, rightEdge + length - priorLength).coerceIn(left, length)
                            if (right < length) delete(right, length)
                            if (left > 0) delete(0, left)
                            if (state.search.visible) {
                                for (hit in state.search.matches) {
                                    if (hit.start >= right) break
                                    if (hit.start >= left && hit.endExclusive <= right) {
                                        addStyle(SpanStyle(background = androidx.compose.ui.graphics.Color(0x66F5B628)),
                                            hit.start - left, hit.endExclusive - left)
                                    }
                                }
                            }
                        }
                    },
                )
            } else {
                val page = if (index < first) index else index + last - first
                val offset = pages[page]
                val stop = pages.getOrNull(page + 1) ?: text.length
                val part = text.substring(offset, stop).removeSuffix("\n")
                var measured by remember { mutableStateOf<TextLayoutResult?>(null) }
                BasicText(
                    part, style = style, onTextLayout = { measured = it },
                    modifier = Modifier.fillMaxWidth().then(drag.page("block-$index", offset, measured, colors.accent))
                        .pointerInput(offset, part) {
                        detectTapGestures { point ->
                            if (state.composition == null) {
                                val pos = offset + (measured?.getOffsetForPosition(point) ?: 0)
                                state.inputState.edit { selection = TextRange(pos) }
                                request = true
                            }
                        }
                    },
                )
            }
        }
    }
}

private fun MarkdownEditorState.crossEdge(event: KeyEvent, begin: Int, end: Int): Boolean {
    if (event.type != KeyEventType.KeyDown || composition != null || !selection.collapsed) return false
    val at = selection.end
    val next = when {
        at == begin && begin > 0 && event.key == Key.DirectionLeft -> begin - 1
        at == end && end < markdown.length && event.key == Key.DirectionRight -> end + 1
        else -> return false
    }
    inputState.edit { selection = if (event.isShiftPressed) TextRange(at, next) else TextRange(next) }
    return true
}
