package com.inkyi.markdown.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.dp
import com.inkyi.markdown.parser.*

@Composable
internal fun EditorSurface(
    state: MarkdownEditorState,
    mode: MarkdownEditorMode,
    colors: MarkdownColors,
    resourceHost: MarkdownResourceHost?,
    current: MarkdownSyntax?,
    styleEditor: Boolean,
    paged: Boolean,
    locked: Boolean,
    requester: FocusRequester,
    focusState: MutableState<Boolean>,
) {
    var focused by focusState
    val searching = state.search.visible
    val options = LocalMarkdownOptions.current
    val images = if (locked) Modifier else imageInput(state, resourceHost, focused)
    val scroll = rememberScrollState()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val live = current?.takeIf { !paged && !searching && mode == MarkdownEditorMode.LIVE_PREVIEW }
    val caret = state.selection.takeIf { focused && !locked || !it.collapsed }
    val ime = state.composition
    val text = if (live != null) state.markdown else ""
    val grids = remember(live, text, caret, ime) {
        live?.takeIf { it.spans.size <= DENSE_SPAN_LIMIT }?.visibleTables(text, caret, ime).orEmpty()
    }
    val offsets = remember(live, text, caret, ime, resourceHost != null, grids) {
        if (live == null || resourceHost == null) ImageOffsets.Empty
        else ImageOffsets.of(live.imageSlots(caret, text, ime).outsideTables(grids))
    }
    val slots = offsets.slots
    val tables = remember(live, text, caret, ime, grids, offsets) {
        if (live == null || grids.isEmpty()) emptyList() else {
            val folds = FoldMap(live.editorSpans(text, caret?.end ?: 0), caret, ime)
            grids.positionTables { at -> offsets.display(folds.offset(at), ending = true) }
        }
    }
    val latestCaret by rememberUpdatedState(caret)
    val latestIme by rememberUpdatedState(state.composition)
    val latestTables by rememberUpdatedState(tables)
    val slotText by rememberUpdatedState(if (slots.isEmpty() && tables.isEmpty()) null else state.markdown)
    // 解析结果和图片位置变化时保持同一个输出变换，避免重启平台输入会话。
    val latestSyntax by rememberUpdatedState(current)
    val latestOffsets by rememberUpdatedState(offsets)
    Box(Modifier.fillMaxSize().clipToBounds().then(images).padding(horizontal = 8.dp)) {
        if (!paged && !searching) layout?.let {
            CodePanels(it, scroll.value, scroll.viewportSize, current, state, colors, false, locked, mode == MarkdownEditorMode.LIVE_PREVIEW)
        }
        if (paged) {
            ViewportInput {
                ViewportEditor(state, colors, locked, requester, current.takeUnless { searching }, mode == MarkdownEditorMode.LIVE_PREVIEW, resourceHost) { focused = it }
            }
        } else BasicTextField(
            state = state.inputState,
            scrollState = scroll,
            onTextLayout = { result -> layout = result() },
            modifier = Modifier.fillMaxSize()
                .focusRequester(requester)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { state.handleShortcut(it, slots) },
            enabled = !state.editingTable, readOnly = locked,
            inputTransformation = remember(state, options.smartLists) { state.listInput(options.smartLists) },
            textStyle = LocalMarkdownTheme.current.body(colors),
            cursorBrush = SolidColor(colors.accent),
            outputTransformation = if (!styleEditor && !searching) null else remember(colors, mode, locked, searching) {
                OutputTransformation {
                    val display = if (searching) MarkdownEditorMode.SOURCE else mode
                    latestSyntax?.let { syntax ->
                        val valid = slotText?.contentEquals(asCharSequence()) == true &&
                            latestCaret == selection.takeIf { focused && !locked || !it.collapsed } &&
                            latestIme == state.composition
                        highlight(syntax, colors, display, state.composition, focused && !locked, if (valid) latestOffsets else ImageOffsets.Empty,
                            if (valid) latestTables else emptyList())
                    }
                    if (searching && state.composition == null) {
                        val style = SpanStyle(background = Color(0x66F5B628))
                        for (hit in state.search.matches.take(1000)) {
                            if (hit.endExclusive <= length) addStyle(style, hit.start, hit.endExclusive)
                        }
                    }
                }
            },
        )
        if (!paged && !searching) layout?.let {
            CodePanels(it, scroll.value, scroll.viewportSize, current, state, colors, true, locked, mode == MarkdownEditorMode.LIVE_PREVIEW)
        }
        if (!paged && current != null && mode == MarkdownEditorMode.LIVE_PREVIEW && !searching) layout?.let {
            if (tables.isNotEmpty()) LiveTables(tables, it, state, current, colors, locked, scroll)
            TaskControls(it, current, current.spans, state.takeUnless { locked }, colors, scroll.value, scroll.viewportSize)
        }
        if (current != null && resourceHost != null && slots.isNotEmpty()) layout?.let {
            InlineImages(slots, it, scroll.value, scroll.viewportSize, resourceHost, state, current, colors)
        }
    }
}
