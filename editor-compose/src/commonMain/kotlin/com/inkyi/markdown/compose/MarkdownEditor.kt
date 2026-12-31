package com.inkyi.markdown.compose

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import com.inkyi.markdown.core.DocumentSnapshot
import com.inkyi.markdown.parser.*

@Composable
fun MarkdownEditor(
    state: MarkdownEditorState,
    modifier: Modifier = Modifier,
    colors: MarkdownColors = LocalMarkdownTheme.current.colors,
    syntaxHighlighting: Boolean = true,
    readOnly: Boolean = false,
    mode: MarkdownEditorMode = MarkdownEditorMode.SOURCE,
    resourceHost: MarkdownResourceHost? = null,
    onMarkdownChange: (DocumentSnapshot) -> Unit = {},
) {
    key(state) {
        val options = LocalMarkdownOptions.current
        val locked = state.retired || readOnly || mode == MarkdownEditorMode.READING
        SideEffect { state.readOnly = locked }
        val requester = remember { FocusRequester() }
        val focusState = remember { mutableStateOf(false) }
        val focused by focusState
        val notify by rememberUpdatedState(onMarkdownChange)
        LaunchedEffect(state) {
            // 候选串留在输入框，确认后再发布。取消组词不会制造空版本。
            snapshotFlow { state.markdown to state.composition }
                .collect { state.observeInput(notify) }
        }
        val source = state.snapshot
        val preview = mode == MarkdownEditorMode.READING || mode == MarkdownEditorMode.SPLIT
        val folding = state.collapsed.isNotEmpty()
        val hidden = if (folding) state.hiddenSections() else emptyList()
        if (folding) LaunchedEffect(state.selection, state.collapsed) { state.reveal(state.selection) }
        var paged by remember { mutableStateOf(state.largeDocument || folding) }
        // 展开后若搜索刚选中文本，暂缓卸载输入框，避免失焦折叠选区。
        val needsPages = state.largeDocument || folding || (paged && !state.selection.collapsed)
        LaunchedEffect(needsPages, state.composition == null) {
            if (state.composition == null && paged != needsPages) {
                val restore = focused && mode != MarkdownEditorMode.READING
                paged = needsPages
                withFrameNanos { }
                if (restore && !state.readOnly && !state.editingTable) requester.requestFocus()
            }
        }
        val styleEditor = syntaxHighlighting
        val parsed = rememberSyntax(source, styleEditor || preview || state.outlineVisible)
        // 代码输入期间同时保留其他行的图片占位，避免上方缩略图反复折叠造成滚动跳变。
        val current = if (!styleEditor || parsed == null) null else if (paged || state.composition != null) parsed
        else remember(parsed, state.markdown) {
            if (parsed.source.text == state.markdown || parsed.spans.none { it.fenceBody != null }) parsed
            else parsed.updateBlock(parsed.source.edit(state.markdown), fencesOnly = true) ?: parsed
        }
        val searching = state.search.visible
        SideEffect {
            state.latestSyntax = parsed
            state.limitedHighlighting = (current?.spans?.size ?: 0) > DENSE_SPAN_LIMIT
        }
        val editor: @Composable () -> Unit = {
            EditorSurface(state, mode, colors, resourceHost, current, styleEditor, paged, locked, requester, focusState)
        }
        val table = state.tableBase
        val inline = state.tableCells?.takeIf {
            table != null && it.inline && mode == MarkdownEditorMode.LIVE_PREVIEW && styleEditor && !locked
        }
        Column(modifier) {
            if (table != null && !locked && inline == null) {
                // 切换编辑模式后网格可以增删行列，不能再按原表尺寸映射草稿。
                SideEffect { state.tableCells?.inline = false }
                TablePanel(state, table, colors) { draft, value ->
                    if (draft != null && value != null && !state.applyTable(draft, value)) return@TablePanel
                    state.tableCells = null
                    state.tableBase = null
                }
                return@Column
            }
            if (options.suggestions && !locked && focused && state.composition == null && !searching && !state.outlineVisible) {
                key(state.selection, state.snapshot.revision, state.completionProvider) {
                    Suggestions(state, colors, state.completionProvider)
                }
            }
            if (!locked && !searching && state.composition == null && parsed != null && parsed.source == source &&
                parsed.imageAt(state.selection.min, state.selection.max) != null
            ) ImageSizes(state, parsed, colors)
            if (folding && !state.outlineVisible) {
                val expand = LocalMarkdownLanguage.current.text("全部展开", "Expand all")
                Tool("$expand (${state.collapsed.size})", expand, colors, state.canNavigate) { state.collapsed = emptyList() }
            }
            if (state.outlineVisible) Outline(state, parsed?.takeIf { it.source == source }, colors)
            if (state.search.visible) SearchBar(state.search, colors, locked)
            val pane = Modifier.weight(1f).fillMaxWidth()
            when {
                mode == MarkdownEditorMode.SPLIT -> SplitPane(colors, pane, editor) {
                    ReadingPane(source, parsed, colors, resourceHost, Modifier.fillMaxSize(), state.jump, state.takeUnless { locked }, hidden)
                }
                mode == MarkdownEditorMode.READING && !state.search.visible ->
                    ReadingPane(source, parsed, colors, resourceHost, pane, state.jump, hidden = hidden)
                else -> Box(pane) { editor() }
            }
            if (inline != null) InlineTableActions(state, inline, colors)
        }
        SideEffect {
            state.focusEditor = if (table != null && !locked || mode == MarkdownEditorMode.READING && !state.search.visible) {
                {}
            } else {
                { requester.requestFocus() }
            }
        }
        DisposableEffect(state) {
            state.onAcceptedChange = { notify(it) }
            onDispose {
                state.focusEditor = {}
                state.detach(notify)
            }
        }
    }
}
