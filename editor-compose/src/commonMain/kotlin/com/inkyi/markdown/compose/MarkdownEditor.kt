package com.inkyi.markdown.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.input.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.inkyi.markdown.core.*
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.*

@Stable
class MarkdownEditorState(documentId: String, initialMarkdown: String) {
    var completionProvider by mutableStateOf<CompletionProvider?>(null)
    internal var completionKey: ((androidx.compose.ui.input.key.Key) -> Boolean)? = null
    var outlineVisible by mutableStateOf(false)
    internal var jump by mutableStateOf<HeadingJump?>(null)
    val editingTable: Boolean get() = tableBase != null
    internal var tableCells: TableCells? = null
    internal var tableBase by mutableStateOf<EditContext?>(null)
    val search = MarkdownSearch(this)
    internal val inputState = TextFieldState(initialMarkdown, TextRange.Zero)
    var snapshot by mutableStateOf(DocumentSnapshot(documentId, 0, initialMarkdown))
        private set
    val selection: TextRange get() = inputState.selection
    val composition: TextRange? get() = inputState.composition
    val markdown: String get() = inputState.text.toString()
    val largeDocument: Boolean get() = inputState.text.length > VIEWPORT_THRESHOLD
    var limitedHighlighting by mutableStateOf(false)
        internal set

    internal var focusEditor: () -> Unit = {}
    private val session = Any()
    internal var readOnly by mutableStateOf(false)
    internal var retired by mutableStateOf(false)
    internal val pendingInput get() = composition != null || interruptedDraft != null || composingDraft == markdown
    val canEdit: Boolean get() = !retired && !readOnly && composition == null
    val canUndo: Boolean get() = canEdit && inputState.undoState.canUndo
    val canRedo: Boolean get() = canEdit && inputState.undoState.canRedo

    fun context() = EditContext(session, snapshot.copy(text = markdown), EditorSelection(selection.start, selection.end))

    fun applyTransaction(edit: EditTransaction): Boolean {
        if (!canEdit) return false
        val current = context()
        val result = edit.resolve(current) ?: return false
        if (result == current.text) return false
        inputState.edit {
            edit.forEachDescending { replace(it.start, it.end, it.replacement) }
            selection = TextRange(edit.after.anchor, edit.after.head)
        }
        return true
    }

    fun undo(): Boolean {
        if (!canUndo) return false
        inputState.undoState.undo()
        return true
    }

    fun redo(): Boolean {
        if (!canRedo) return false
        inputState.undoState.redo()
        return true
    }

    // 输入框卸载时平台可能先清除组合范围。保留最近观察到的候选正文用于识别这种情况。
    private var composingDraft by mutableStateOf<String?>(null)
    var interruptedDraft by mutableStateOf<String?>(null)
        private set

    internal fun acceptDraft() { interruptedDraft = null }

    internal suspend fun observeInput(notify: (DocumentSnapshot) -> Unit) {
        if (composition != null) {
            composingDraft = markdown
            return
        }
        if (markdown == composingDraft) {
            // 卸载与原样确认都会清除组合范围。等待下一帧，卸载时任务会取消，由 detach 收集草稿。
            withFrameNanos { }
            if (composition != null) return
        }
        composingDraft = null
        if (markdown != interruptedDraft) publish(notify)
    }

    internal var mountGeneration = 0L
    internal fun detach(notify: (DocumentSnapshot) -> Unit) {
        mountGeneration++
        if (composition != null || markdown == composingDraft) {
            interruptedDraft = markdown
        } else if (markdown != interruptedDraft) {
            publish(notify)
        }
        composingDraft = null
    }

    internal fun publish(notify: (DocumentSnapshot) -> Unit) {
        if (retired || composition != null) return
        interruptedDraft = null
        val next = snapshot.edit(markdown)
        if (next === snapshot) return
        snapshot = next
        notify(next)
    }
}

@Composable
fun rememberMarkdownEditorState(documentId: String, initialMarkdown: String = "") =
    remember(documentId) { MarkdownEditorState(documentId, initialMarkdown) }

@Immutable
data class MarkdownColors(
    val text: Color = Color(0xFF222D38),
    val accent: Color = Color(0xFF006D65),
    val muted: Color = Color(0xFF64717F),
    val code: Color = Color(0xFF933C28),
    val codeBackground: Color = Color(0xFFF7EFE8),
)

internal fun TextFieldBuffer.highlight(
    syntax: MarkdownSyntax,
    colors: MarkdownColors,
    mode: MarkdownEditorMode = MarkdownEditorMode.SOURCE,
    composition: TextRange? = null,
    showCaret: Boolean = true,
    slots: List<ImageSlot> = emptyList(),
    tables: List<LiveTable> = emptyList(),
) {
    val spans = syntax.editorSpans(asCharSequence(), selection.end)
    val folds = if (mode == MarkdownEditorMode.LIVE_PREVIEW && syntax.spans.size <= DENSE_SPAN_LIMIT) {
        FoldMap(spans, selection.takeUnless { !showCaret && it.collapsed }, composition)
    } else null
    folds?.hidden?.asReversed()?.forEach { delete(it.start, it.endExclusive) }
    for (slot in slots.asReversed()) insert(slot.offset, slot.space)
    tables.forEach { reserveTable(it) }
    fun displayOffset(value: Int, ending: Boolean): Int {
        val pos = folds?.offset(value) ?: value
        return pos + slots.sumOf { if (it.offset < pos || !ending && it.offset == pos) it.space.length else 0 }
    }
    // 在其他段组词时保留未改变的任务框，不让列表在源码和控件间跳动。
    val tasks = folds != null &&
        spans.count { it.kind == SyntaxKind.TASK } == syntax.spans.count { it.kind == SyntaxKind.TASK } &&
        (composition == null || spans.none { it.kind == SyntaxKind.TASK &&
            it.range.start < composition.max && it.range.endExclusive > composition.min })
    for (span in spans) {
        val (kind, range) = span
        if (tables.any { range.start >= it.range.start && range.endExclusive <= it.range.endExclusive }) continue
        if (kind == SyntaxKind.TASK && !tasks) continue
        if (kind != SyntaxKind.CODE && composition != null && range.start < composition.max && range.endExclusive > composition.min) continue
        val start = displayOffset(range.start, false)
        val end = displayOffset(range.endExclusive, true)
        if (start >= end) continue
        if (kind == SyntaxKind.TASK) {
            if (start >= 2 && charAt(start - 2) in "-*+" && charAt(start - 1) == ' ') {
                addStyle(SpanStyle(color = Color.Transparent), start - 2, start)
            }
            if (charAt(start + 1) != ' ') {
                val last = asCharSequence().indexOf('\n', end).let { if (it < 0) length else it }
                if (last > end) addStyle(SpanStyle(color = colors.muted), end, last)
            }
        }
        val style = span.style(colors)
        addStyle(style, start, end)
    }
}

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
        var focused by remember { mutableStateOf(false) }
        val notify by rememberUpdatedState(onMarkdownChange)
        LaunchedEffect(state) {
            // 候选串留在输入框，确认后再发布。取消组词不会制造空版本。
            snapshotFlow { state.markdown to state.composition }
                .collect { state.observeInput(notify) }
        }
        val source = state.snapshot
        val preview = mode == MarkdownEditorMode.READING || mode == MarkdownEditorMode.SPLIT
        var paged by remember { mutableStateOf(state.largeDocument) }
        LaunchedEffect(state.largeDocument, state.composition == null) {
            if (state.composition == null && paged != state.largeDocument) {
                val restore = focused && mode != MarkdownEditorMode.READING
                paged = state.largeDocument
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
        SideEffect { state.limitedHighlighting = (current?.spans?.size ?: 0) > DENSE_SPAN_LIMIT }
        val editor: @Composable () -> Unit = {
            val images = if (locked) Modifier else imageInput(state, resourceHost, focused)
            val scroll = rememberScrollState()
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            val live = current?.takeIf { !paged && !searching && mode == MarkdownEditorMode.LIVE_PREVIEW }
            val caret = state.selection.takeIf { focused && !locked || !it.collapsed }
            val imagesInText = if (live != null && resourceHost != null) live.imageSlots(caret, state.markdown, state.composition)
                else emptyList()
            val grids = live?.takeIf { it.spans.size <= DENSE_SPAN_LIMIT }
                ?.visibleTables(state.markdown, caret, state.composition).orEmpty()
            val slots = imagesInText.outsideTables(grids)
            val tables = if (live == null || grids.isEmpty()) emptyList() else {
                val folds = FoldMap(live.editorSpans(state.markdown, caret?.end ?: 0), caret, state.composition)
                grids.positionTables { at ->
                    val pos = folds.offset(at)
                    pos + slots.sumOf { if (it.offset < pos) it.space.length else 0 }
                }
            }
            val latestCaret by rememberUpdatedState(caret)
            val latestIme by rememberUpdatedState(state.composition)
            val latestTables by rememberUpdatedState(tables)
            val slotText by rememberUpdatedState(if (slots.isEmpty() && tables.isEmpty()) null else state.markdown)
            // 解析结果和图片位置变化时保持同一个输出变换，避免重启平台输入会话。
            val latestSyntax by rememberUpdatedState(current)
            val latestSlots by rememberUpdatedState(slots)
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
                        .onPreviewKeyEvent { state.handleShortcut(it) },
                    readOnly = locked,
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
                                highlight(syntax, colors, display, state.composition, focused && !locked, if (valid) latestSlots else emptyList(),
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
                    if (tables.isNotEmpty()) LiveTables(tables, it, scroll.value, scroll.viewportSize, state, current, colors, locked)
                    TaskControls(it, current, current.spans, state.takeUnless { locked }, colors, scroll.value, scroll.viewportSize)
                }
                if (current != null && resourceHost != null && slots.isNotEmpty()) layout?.let {
                    InlineImages(slots, it, scroll.value, scroll.viewportSize, resourceHost, state, current, colors)
                }
            }
        }
        val table = state.tableBase
        Column(modifier) {
            if (table != null && !locked) {
                TablePanel(state, table, colors) { draft, value ->
                    if (draft != null && value != null) state.applyTransaction(draft.apply(value))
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
            if (state.outlineVisible) Outline(state, parsed?.takeIf { it.source == source }, colors)
            if (state.search.visible) SearchBar(state.search, colors, locked)
            val pane = Modifier.weight(1f).fillMaxWidth()
            when {
                mode == MarkdownEditorMode.SPLIT -> SplitPane(colors, pane, editor) {
                    ReadingPane(source, parsed, colors, resourceHost, Modifier.fillMaxSize(), state.jump, state.takeUnless { locked })
                }
                mode == MarkdownEditorMode.READING && !state.search.visible ->
                    ReadingPane(source, parsed, colors, resourceHost, pane, state.jump)
                else -> Box(pane) { editor() }
            }
        }
        SideEffect {
            state.focusEditor = if (table != null && !locked || mode == MarkdownEditorMode.READING && !state.search.visible) {
                {}
            } else {
                { requester.requestFocus() }
            }
        }
        DisposableEffect(state) {
            onDispose {
                state.focusEditor = {}
                state.detach(notify)
            }
        }
    }
}

internal fun SyntaxSpan.style(colors: MarkdownColors): SpanStyle = when (kind) {
    SyntaxKind.LIST_MARK -> SpanStyle(colors.accent, fontWeight = FontWeight.Medium)
    SyntaxKind.RULE -> SpanStyle(colors.muted, letterSpacing = 0.15.em)
    SyntaxKind.TITLE -> SpanStyle(colors.accent, 1.55.em, fontWeight = FontWeight.Bold)
    SyntaxKind.HEADING -> SpanStyle(if (headingLevel > 3) colors.text else colors.accent,
        when (headingLevel) {
            3 -> 1.12.em
            4 -> 1.06.em
            5, 6 -> 1.em
            else -> 1.2.em
        }, fontWeight = if (headingLevel == 6) FontWeight.Medium else FontWeight.Bold)
    SyntaxKind.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
    SyntaxKind.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
    SyntaxKind.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
    SyntaxKind.LINK -> SpanStyle(colors.accent, textDecoration = TextDecoration.Underline)
    SyntaxKind.CODE -> SpanStyle(colors.text, fontFamily = FontFamily.Monospace, background = colors.codeBackground)
    SyntaxKind.TASK -> taskStyle
    SyntaxKind.QUOTE -> SpanStyle(colors.muted, background = colors.accent.copy(alpha = 0.055f))
    SyntaxKind.KEYWORD -> SpanStyle(colors.accent, fontWeight = FontWeight.Bold)
    SyntaxKind.STRING -> SpanStyle(colors.code)
    SyntaxKind.NUMBER -> SpanStyle(colors.text, fontWeight = FontWeight.Bold)
    SyntaxKind.COMMENT -> SpanStyle(colors.muted, fontStyle = FontStyle.Italic)
}
