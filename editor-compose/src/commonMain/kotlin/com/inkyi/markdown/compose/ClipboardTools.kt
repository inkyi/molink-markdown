package com.inkyi.markdown.compose

import androidx.compose.runtime.*
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.*

internal expect suspend fun Clipboard.readPlain(): String?

internal enum class ClipCommand(val icon: ToolbarIcon) {
    COPY(ToolbarIcon.Copy), CUT(ToolbarIcon.Cut), PASTE(ToolbarIcon.Paste),
}

internal enum class ClipStatus(val label: MarkdownToolbarText) {
    DONE(MarkdownToolbarText.Done), EMPTY(MarkdownToolbarText.Empty), STALE(MarkdownToolbarText.Stale),
    BLOCKED(MarkdownToolbarText.Blocked), FAILED(MarkdownToolbarText.Failed),
}

// 剪切必须等系统确认写入成功。权限弹窗期间的编辑、选区变化或卸载都使旧请求失效。
internal suspend fun MarkdownEditorState.transfer(
    command: ClipCommand,
    read: suspend () -> String?,
    write: suspend (String) -> Unit,
    valid: () -> Boolean = { true },
): ClipStatus {
    if (composition != null || editingTable || command != ClipCommand.COPY && !canEdit) return ClipStatus.BLOCKED
    val base = context()
    val generation = mountGeneration
    val range = base.selection
    val replacement = try {
        if (command == ClipCommand.PASTE) {
            val text = read()
            currentCoroutineContext().ensureActive()
            if (!valid()) return ClipStatus.STALE
            text?.takeIf { it.isNotEmpty() } ?: return ClipStatus.EMPTY
        } else {
            if (range.collapsed) return ClipStatus.EMPTY
            write(base.text.substring(range.start, range.end))
            if (command == ClipCommand.COPY) return ClipStatus.DONE
            ""
        }
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        return ClipStatus.FAILED
    }
    currentCoroutineContext().ensureActive()
    if (command == ClipCommand.CUT && !valid()) return ClipStatus.STALE
    if (generation != mountGeneration || !canEdit || search.visible) return ClipStatus.STALE
    val edit = base.replace(range.start, range.end, replacement)
    if (replacement.length == range.end - range.start &&
        base.text.regionMatches(range.start, replacement, 0, replacement.length)
    ) {
        // 同文粘贴只移动光标，不新增撤销项。仍需验证原始选区与版本。
        if (edit.resolve(context()) == null) return ClipStatus.STALE
        inputState.edit { selection = androidx.compose.ui.text.TextRange(range.end) }
    } else if (!applyTransaction(edit)) return ClipStatus.STALE
    return ClipStatus.DONE
}

@Composable
internal fun ClipboardTools(state: MarkdownEditorState, colors: MarkdownColors, editable: Boolean) {
    val clipboard = LocalClipboard.current
    val smart = LocalMarkdownSmartPaste.current
    val latest by rememberUpdatedState(smart)
    val allowed by rememberUpdatedState(editable)
    val scope = rememberCoroutineScope()
    var pending by remember(state) { mutableStateOf<ClipCommand?>(null) }
    var feedback by remember(state) { mutableStateOf<Pair<ClipCommand, ClipStatus>?>(null) }
    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(1500)
            feedback = null
        }
    }
    val labels = LocalMarkdownToolbarLabels.current
    for (command in ClipCommand.entries) {
        val enabled = pending == null && state.composition == null && !state.search.visible && !state.editingTable &&
            (editable || command == ClipCommand.COPY) && (!state.selection.collapsed || command == ClipCommand.PASTE)
        val message = feedback?.takeIf { it.first == command }?.second?.label?.let(labels)
        IconTool(command.icon, colors, enabled, feedback = message) {
            if (pending != null) return@IconTool
            pending = command
            feedback = null
            // Web 读取剪贴板需要保留本次点击的用户激活状态。
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    val status = if (command == ClipCommand.PASTE && smart != null) {
                        state.smartTransfer(smart, { clipboard.readSmart() }) { latest === smart && allowed }
                    } else state.transfer(command, { clipboard.readPlain() }, { clipboard.copyPlain(it) }) { allowed }
                    feedback = command to status
                    if (status == ClipStatus.DONE && command != ClipCommand.COPY) state.focusEditor()
                } finally {
                    pending = null
                }
            }
        }
    }
}
