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
internal class PageCuts(val text: String, val starts: List<Int>)

private class PageCache {
    var previous: PageCuts? = null
}

internal fun viewportPages(text: String, previous: PageCuts? = null, source: PageSource? = null, caret: Int = -1): List<Int> = buildList {
    // 分页跟随上帧正文，不等待异步解析。只有差异的两个版本都匹配时才能直接复用语法的差异。
    val old = previous
    val change = old?.let {
        if (source != null && it.text == source.syntax.source.text && source.text == text) source.change
        else PageDelta(it.text, text, caret)
    }
    val delta = text.length - (old?.text?.length ?: text.length)
    if (old != null && change != null) {
        val first = old.starts.pageAt((change.prefix - 1).coerceAtLeast(0))
        addAll(old.starts.subList(0, first + 1))
    } else add(0)
    var lines = 0
    var at = last()
    while (at < text.length) {
        val ch = text[at++]
        if (ch == '\n') lines++
        if (lines < 24 && at - last() < 1536) continue
        if (at < text.length && (ch.isHighSurrogate() || ch == '\r')) continue
        add(at)
        if (old != null && change != null && at - delta >= change.suffix) {
            val aligned = old.starts.binarySearch(at - delta)
            if (aligned >= 0) {
                for (i in aligned + 1..old.starts.lastIndex) add(old.starts[i] + delta)
                break
            }
        }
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
    syntax: com.inkyi.markdown.parser.MarkdownSyntax?,
    live: Boolean,
    host: MarkdownResourceHost?,
    onFocus: (Boolean) -> Unit,
) {
    val smartLists = LocalMarkdownOptions.current.smartLists
    val text = state.markdown
    val index = remember(syntax) { syntax?.let(::PageIndex) }
    val source = remember(index, text) { index?.let { PageSource(it, text, state.selection.end) } }
    val cache = remember { PageCache() }
    val rawPages = remember(text) { viewportPages(text, cache.previous, source, state.selection.end) }
    SideEffect { cache.previous = PageCuts(text, rawPages) }
    val hidden = state.hiddenSections()
    val sections = remember(rawPages, hidden, text.length) { sectionPages(rawPages, hidden, text.length) }
    val pages = sections.starts
    val cursor = state.selection
    val ime = state.composition
    val startOffset = minOf(cursor.min, ime?.min ?: cursor.min)
    val endOffset = maxOf(cursor.max, ime?.max ?: cursor.max)
    // 原生选区始终保留全文坐标。宽选区只让活动端进入输入框排版，其余段各自绘制选中背景。
    val wide = ime == null && pages.pageAt(endOffset) - pages.pageAt(startOffset) > 2
    val leftPage = pages.pageAt(if (wide) cursor.end else startOffset)
    val rightPage = pages.pageAt(if (wide) cursor.end else endOffset)
    val first = if (leftPage - 1 in sections.gaps) leftPage else (leftPage - 1).coerceAtLeast(0)
    val last = if (rightPage in sections.gaps) rightPage else (rightPage + 1).coerceAtMost(pages.lastIndex)
    val list = rememberLazyListState(first)
    val style = LocalMarkdownTheme.current.body(colors)
    var hasFocus by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf(false) }
    val scroll = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val begin = pages[first]
    val limit = sections.stop(last)
    val end = if ((limit < text.length || last < pages.lastIndex) && text[limit - 1] == '\n') text.edgeStep(limit, false) else limit
    val hasTables = live && source?.syntax?.tables?.isNotEmpty() == true
    val hasVisuals = hasTables || (live && host != null && index?.hasImages == true)
    val visualCaret = cursor.takeIf { hasVisuals && (hasFocus && !locked || !it.collapsed) }
    val visualIme = ime.takeIf { hasVisuals }
    val active = remember(source, begin, end, live, host, colors, visualCaret, visualIme) {
        source?.page(begin, end, live, host != null, colors, visualCaret, visualIme)
    }
    val latest by rememberUpdatedState(active)
    var restoreRange by remember { mutableStateOf<Pair<String, TextRange>?>(null) }
    var previousPage by remember { mutableIntStateOf(first) }
    SideEffect {
        if (previousPage != first) {
            list.requestScrollToItem(first)
            if (hasFocus || request) {
                // LazyColumn 搬移输入框时的暂时失焦会把选区折叠到活动端。
                if (wide && hasFocus) restoreRange = text to cursor
                request = true
            }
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
            val saved = restoreRange
            restoreRange = null
            if (saved != null && state.composition == null && state.markdown == saved.first &&
                state.selection == TextRange(saved.second.end)
            ) state.inputState.edit { selection = saved.second }
            request = false
        }
        val result = layout ?: return@LaunchedEffect
        if (result.layoutInput.text.length == (active?.output?.length ?: (end - begin))) {
            val pos = (cursor.end - begin).coerceIn(0, end - begin)
            scroll.bringIntoView(result.getCursorRect(active?.display(pos, true) ?: pos))
        }
    }

    val windowed by rememberUpdatedState(wide)
    val leftEdge by rememberUpdatedState(begin)
    val rightEdge by rememberUpdatedState(end)
    val priorLength by rememberUpdatedState(text.length)
    val drag = remember(list) { ViewportSelection(list) }
    LazyColumn(Modifier.fillMaxSize().then(if (state.editingTable) Modifier else drag.gestures(state) { request = true }), state = list) {
        items(pages.size - (last - first), key = { if (it == first) "active" else "block-$it" }) { index ->
            if (index == first) {
                val container = androidx.compose.ui.layout.LocalPinnableContainer.current
                DisposableEffect(container) {
                    val handle = container?.pin()
                    onDispose { handle?.release() }
                }
                Box(Modifier.fillMaxWidth()) {
                    PageControls(active, layout, state, colors, locked, live, host, false)
                    BasicTextField(
                        state = state.inputState,
                        modifier = Modifier.fillMaxWidth().then(drag.page("active", begin, layout, colors.accent, active))
                            .focusRequester(focus)
                            .onFocusChanged {
                                hasFocus = it.isFocused
                                onFocus(it.isFocused)
                            }
                            .bringIntoViewRequester(scroll)
                            .onPreviewKeyEvent { event ->
                                state.handleShortcut(event, active?.slots.orEmpty()) || state.crossEdge(event, begin, end)
                            },
                        inputTransformation = remember(state, smartLists) {
                            InputTransformation {
                                // 变换边缘可能映射到一整段隐藏正文，禁止用户输入碰到视口外的原文。
                                // Android IME 将光标设在输出边界时，删除映射可能返回整段隐藏文字。
                                if (changes.changeCount == 0 && !selection.collapsed && selection != originalSelection) {
                                    if (selection.min == rightEdge && selection.max == length && rightEdge > 0) {
                                        selection = TextRange(rightEdge)
                                    } else if (selection.min == 0 && selection.max == leftEdge && leftEdge < length) {
                                        selection = TextRange(leftEdge)
                                    }
                                }
                                val left = minOf(leftEdge, originalSelection.min)
                                val right = maxOf(rightEdge, originalSelection.max).coerceAtMost(originalText.length)
                                // 常规按键只检查 Compose 已记录的变更。平台上报整段替换时再比对隐藏区。
                                if ((0 until changes.changeCount).all {
                                        val range = changes.getOriginalRange(it)
                                        range.min >= left && range.max <= right
                                    }) return@InputTransformation
                                val tail = originalText.length - right
                                val result = asCharSequence().toString()
                                val original = originalText.toString()
                                if (length < left + tail || !result.regionMatches(0, original, 0, left) ||
                                    !result.regionMatches(length - tail, original, right, tail)
                                ) revertAllChanges()
                            }.then(state.listInput(smartLists))
                        },
                        textStyle = style,
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accent),
                        enabled = !state.editingTable, readOnly = locked,
                        onTextLayout = { get -> layout = get() },
                        outputTransformation = remember(state) {
                            OutputTransformation {
                                // 选区跳转和大范围替换可能先触发输出变换，下一帧才更新分段边界。
                                val imeRange = state.composition
                                val distant = selection.end < leftEdge - 8192 || selection.end > rightEdge + 8192
                                val local = imeRange == null && (windowed || selection.length > 8192 || distant)
                                val left = if (local) leftEdge.coerceIn(0, length)
                                    else minOf(leftEdge, selection.min, imeRange?.min ?: length)
                                val right = if (local) rightEdge.coerceIn(left, length)
                                    else maxOf(selection.max, imeRange?.max ?: 0, rightEdge + length - priorLength).coerceIn(left, length)
                                if (right < length) delete(right, length)
                                if (left > 0) delete(0, left)
                                if (latest != null && !state.search.visible && left == leftEdge && right == rightEdge && length == right - left &&
                                    priorLength == state.markdown.length && asCharSequence().toString().regionMatches(0, state.markdown, left, length)
                                ) latest?.applyTo(this)
                                if (state.search.visible) {
                                    for (hit in state.search.matchesIn(left, right)) {
                                        addStyle(SpanStyle(background = androidx.compose.ui.graphics.Color(0x66F5B628)),
                                            hit.start - left, hit.endExclusive - left)
                                    }
                                }
                            }
                        },
                    )
                    PageControls(active, layout, state, colors, locked, live, host, true)
                }
            } else {
                val page = if (index < first) index else index + last - first
                val offset = pages[page]
                val stop = sections.stop(page)
                val part = text.substring(offset, stop).removeSuffix("\n")
                var measured by remember { mutableStateOf<TextLayoutResult?>(null) }
                val visual = remember(source, offset, part, live, host, colors, visualCaret, visualIme) {
                    source?.page(offset, offset + part.length, live, host != null, colors, visualCaret, visualIme)
                }
                Box(Modifier.fillMaxWidth()) {
                    PageControls(visual, measured, state, colors, locked, live, host, false)
                    BasicText(
                        visual?.output ?: AnnotatedString(part), style = style, onTextLayout = { measured = it },
                        modifier = Modifier.fillMaxWidth().then(drag.page("block-$index", offset, measured, colors.accent, visual, cursor.takeIf { wide }))
                            .pointerInput(offset, part, visual) {
                            detectTapGestures { point ->
                                if (state.canNavigate) {
                                    val at = measured?.getOffsetForPosition(point) ?: 0
                                    val pos = offset + (visual?.source(at) ?: at).coerceIn(0, part.length)
                                    state.inputState.edit { selection = TextRange(pos) }
                                    request = true
                                }
                            }
                        },
                    )
                    PageControls(visual, measured, state, colors, locked, live, host, true)
                }
            }
        }
    }
}

// 编辑窗口切换时跨过完整的代理对或 CRLF，避免选区落在中间。
internal fun String.edgeStep(at: Int, forward: Boolean): Int {
    val step = if (forward) 1 else -1
    val next = at + step
    if (next <= 0 || next >= length) return next.coerceIn(0, length)
    val left = this[next - 1]
    val right = this[next]
    val split = left.isHighSurrogate() && right.isLowSurrogate() || left == '\r' && right == '\n'
    return if (split) next + step else next
}

private fun MarkdownEditorState.crossEdge(event: KeyEvent, begin: Int, end: Int): Boolean {
    if (event.type != KeyEventType.KeyDown || composition != null || !selection.collapsed) return false
    val at = selection.end
    val next = when {
        at == begin && begin > 0 && event.key == Key.DirectionLeft -> markdown.edgeStep(at, forward = false)
        at == end && end < markdown.length && event.key == Key.DirectionRight -> markdown.edgeStep(at, forward = true)
        else -> return false
    }
    inputState.edit { selection = if (event.isShiftPressed) TextRange(at, next) else TextRange(next) }
    return true
}

@Composable
internal expect fun ViewportInput(content: @Composable () -> Unit)
