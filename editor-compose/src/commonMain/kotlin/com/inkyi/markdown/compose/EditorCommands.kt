package com.inkyi.markdown.compose

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.parser.MarkdownCommand
import com.inkyi.markdown.parser.continueList
import com.inkyi.markdown.parser.format

fun MarkdownEditorState.execute(command: MarkdownCommand): Boolean {
    if (!canEdit) return false
    return context().format(command, latestSyntax)?.let(::applyTransaction) ?: false
}

// 在输入事务中处理单个换行，硬件回车与软键盘共用规则，多行粘贴保持原样。
internal fun MarkdownEditorState.listInput(enabled: Boolean = true) = InputTransformation {
    if (!enabled) return@InputTransformation
    if (!canEdit || !originalSelection.collapsed || length != originalText.length + 1) return@InputTransformation
    val at = originalSelection.start
    if (selection != TextRange(at + 1) || charAt(at) != '\n') return@InputTransformation
    // Desktop IME 有时上报整段替换，逐段比对确保只新增了一个换行。
    val before = originalText.toString()
    val after = asCharSequence().toString()
    if (!after.regionMatches(0, before, 0, at) ||
        !after.regionMatches(at + 1, before, at, before.length - at)
    ) return@InputTransformation
    val edit = continueList(before, at, fenceCache) ?: return@InputTransformation
    replace(edit.start, edit.end + 1, edit.replacement)
    selection = TextRange(edit.start + edit.replacement.length)
}
