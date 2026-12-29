package com.inkyi.markdown.compose

import androidx.compose.ui.input.key.*
import com.inkyi.markdown.parser.MarkdownCommand.*

private val headingKeys = mapOf(Key.One to H1, Key.Two to H2, Key.Three to H3, Key.Four to H4, Key.Five to H5, Key.Six to H6)
private val shifted = mapOf(Key.X to STRIKE, Key.Seven to NUMBER, Key.Eight to BULLET, Key.Nine to TASK, Key.Period to QUOTE)
private val plain = mapOf(Key.B to BOLD, Key.I to ITALIC, Key.E to CODE, Key.K to LINK)

internal fun MarkdownEditorState.handleShortcut(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown || composition != null) return false
    val primary = event.isCtrlPressed || event.isMetaPressed
    val shift = event.isShiftPressed
    val alt = event.isAltPressed
    if (canEdit && !primary && !alt && !shift && completionKey?.invoke(event.key) == true) return true
    if (event.key == Key.Escape && search.visible) {
        search.close()
        return true
    }
    if (event.key == Key.F3 && search.visible) return search.next(shift)
    if (primary && !alt && (event.key == Key.F || event.key == Key.H)) {
        search.open(event.key == Key.H)
        return true
    }
    if (!canEdit) return false
    if (!primary) {
        if (event.key != Key.Tab || alt) return false
        return execute(if (shift) OUTDENT else INDENT)
    }
    when {
        !alt && event.key == Key.Z -> if (shift) redo() else undo()
        !alt && !shift && event.key == Key.Y -> redo()
        else -> {
            val command = when {
                alt && !shift -> headingKeys[event.key]
                alt -> null
                shift -> shifted[event.key]
                else -> plain[event.key]
            } ?: return false
            execute(command)
        }
    }
    // 已识别的快捷键只消费一次，避免原生输入层再次执行撤销。
    return true
}
