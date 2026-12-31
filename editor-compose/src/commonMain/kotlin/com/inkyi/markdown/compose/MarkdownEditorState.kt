package com.inkyi.markdown.compose

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.*
import com.inkyi.markdown.parser.*

@Stable
class MarkdownEditorState(documentId: String, initialMarkdown: String) {
    var completionProvider by mutableStateOf<CompletionProvider?>(null)
    internal var completionKey: ((androidx.compose.ui.input.key.Key) -> Boolean)? = null
    var outlineVisible by mutableStateOf(false)
    internal var collapsed by mutableStateOf<List<SourceRange>>(emptyList())
    internal var jump by mutableStateOf<HeadingJump?>(null)
    val editingTable: Boolean get() = tableBase != null
    internal var tableCells: TableCells? = null
    internal var tableBase by mutableStateOf<EditContext?>(null)
    internal var latestSyntax: MarkdownSyntax? = null
    internal val analysis = MarkdownAnalysisSession()
    var limits by mutableStateOf(EditorLimits())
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
    private val pendingInput get() = composition != null || interruptedDraft != null || composingDraft == markdown

    /** 宿主在保存、关闭或切换文档前检查，包含等待确认的输入法候选和表格草稿。 */
    val hasUncommittedInput: Boolean get() = pendingInput || editingTable

    private val writable get() = !retired && !readOnly && composition == null
    internal val canNavigate get() = !retired && composition == null && !editingTable
    val canEdit: Boolean get() = writable && !editingTable
    val canUndo: Boolean get() = canEdit && inputState.undoState.canUndo
    val canRedo: Boolean get() = canEdit && inputState.undoState.canRedo

    // 输入观察器可能尚未发布当前正文。事务先使用发布时的版本，避免同一正文被误判为过期。
    fun context() = EditContext(session, snapshot.edit(markdown), EditorSelection(selection.start, selection.end))

    fun applyTransaction(edit: EditTransaction): Boolean {
        if (!canEdit) return false
        return commit(edit)
    }

    internal fun applyTable(draft: TableDraft, value: MarkdownTable): Boolean {
        if (!writable || tableBase !== draft.base) return false
        // 已有表格没有变化时保留原始空白和分隔线。新建空表仍应插入。
        if (draft.range != null && value == draft.table) {
            val current = context()
            return current.document == draft.base.document && current.selection == draft.base.selection
        }
        val edit = draft.apply(value)
        return commit(edit, allowUnchanged = true)
    }

    private fun commit(edit: EditTransaction, allowUnchanged: Boolean = false): Boolean {
        val current = context()
        val result = edit.resolve(current) ?: return false
        if (result == current.text) return allowUnchanged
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

    internal var onAcceptedChange: ((DocumentSnapshot) -> Unit)? = null

    // 输入框卸载时平台可能先清除组合范围。保留最近观察到的候选正文用于识别这种情况。
    private var composingDraft by mutableStateOf<String?>(null)
    var interruptedDraft by mutableStateOf<String?>(null)
        private set

    /** 仅在用户明确接受被中断的组词后调用。宿主随后可读取 markdown 保存。 */
    fun acceptInterruptedDraft(): Boolean {
        if (retired || composition != null || interruptedDraft != markdown) return false
        publish { onAcceptedChange?.invoke(it) }
        return true
    }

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
        onAcceptedChange = null
        mountGeneration++
        latestSyntax = null
        analysis.clear()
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
        collapsed = emptyList()
        snapshot = next
        notify(next)
    }
}

@Composable
fun rememberMarkdownEditorState(documentId: String, initialMarkdown: String = "") =
    remember(documentId) { MarkdownEditorState(documentId, initialMarkdown) }
