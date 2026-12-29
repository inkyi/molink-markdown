package com.inkyi.markdown.compose

import androidx.compose.runtime.*
import androidx.compose.foundation.text.input.*
import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.*

@Stable
class MarkdownSearch internal constructor(private val state: MarkdownEditorState) {
    var visible by mutableStateOf(false)
        private set
    var replacing by mutableStateOf(false)
        private set
    internal val findField = TextFieldState()
    internal val replaceField = TextFieldState()
    var query: String
        get() = findField.text.toString()
        set(value) { findField.setTextAndPlaceCursorAtEnd(value) }
    var replacement: String
        get() = replaceField.text.toString()
        set(value) { replaceField.setTextAndPlaceCursorAtEnd(value) }
    var matchCase by mutableStateOf(false)
    internal var request by mutableIntStateOf(0)
        private set

    val matches by derivedStateOf {
        val text = state.markdown
        val term = query
        buildList {
            if (term.isEmpty()) return@buildList
            var at = 0
            while (at <= text.length - term.length) {
                val hit = text.indexOf(term, at, ignoreCase = !matchCase)
                if (hit < 0) break
                at = hit + term.length
                add(SourceRange(hit, at))
            }
        }
    }

    val index: Int get() {
        val selected = state.selection
        val i = matches.binarySearchBy(selected.min) { it.start }
        return if (i >= 0 && matches[i].endExclusive == selected.max) i else -1
    }

    fun open(replace: Boolean = false) {
        if (state.composition != null) return
        val selection = state.selection
        if (!visible && selection.length in 1..256) {
            val text = state.markdown.substring(selection.min, selection.max)
            if ('\n' !in text) query = text
        }
        visible = true
        replacing = replace && state.canEdit
        request++
    }

    fun close() {
        visible = false
        replacing = false
        state.focusEditor()
    }

    fun next(backward: Boolean = false): Boolean {
        if (matches.isEmpty() || state.composition != null) return false
        val selected = state.selection
        val hit = if (backward) {
            matches.lastOrNull { it.endExclusive <= selected.min } ?: matches.last()
        } else {
            matches.firstOrNull { it.start >= selected.max } ?: matches.first()
        }
        state.inputState.edit { selection = TextRange(hit.start, hit.endExclusive) }
        state.focusEditor()
        return true
    }

    fun replaceCurrent(): Boolean {
        if (!state.canEdit || index < 0) return false
        val hit = matches[index]
        val applied = state.applyTransaction(state.context().replace(hit.start, hit.endExclusive, replacement))
        if (applied) next()
        return applied
    }

    fun replaceAll(): Boolean {
        if (!state.canEdit || matches.isEmpty()) return false
        val base = state.context()
        val hits = matches
        // 按原文范围顺序生成一次替换，避免大量匹配逐个移动文本缓冲区。
        val result = buildString {
            var tail = 0
            for (hit in hits) {
                append(base.text, tail, hit.start)
                append(replacement)
                tail = hit.endExclusive
            }
            append(base.text, tail, base.text.length)
        }
        val cursor = hits.first().start + replacement.length
        return state.applyTransaction(base.replace(0, base.text.length, result, EditorSelection(cursor)))
    }
}
