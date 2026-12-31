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

    private var cached: SearchIndex? = null

    private fun indexFor(text: String, term: String, exact: Boolean): SearchIndex? =
        cached?.takeIf { it.text == text && it.term == term && it.exact == exact }

    private val hits: SearchIndex get() {
        val text = state.markdown
        val term = query
        val exact = matchCase
        return indexFor(text, term, exact) ?: SearchIndex(text, term, exact).also { cached = it }
    }

    val matches: List<SourceRange> get() = hits

    internal fun matchesIn(start: Int, end: Int): List<SourceRange> {
        val results = hits
        if (end - start < results.term.length) return emptyList()
        val from = results.lowerBound(start)
        val until = results.lowerBound(end - results.term.length + 1)
        return results.subList(from, until)
    }

    val exceedsReplacementLimit: Boolean get() {
        val term = query
        val growth = replacement.length - term.length
        if (term.isEmpty() || growth <= 0) return false
        val text = state.markdown
        val allowed = (maxOf(text.length, state.limits.maxReplacementLength) - text.length) / growth
        if (allowed >= text.length / term.length) return false
        val exact = matchCase
        indexFor(text, term, exact)?.let { return it.size > allowed }
        // 直接调用替换时，达到预算即可停止，无需先为全部命中分配空间。
        var offset = 0
        repeat(allowed + 1) {
            val at = text.indexOf(term, offset, ignoreCase = !exact)
            if (at < 0) return false
            offset = at + term.length
        }
        return true
    }

    val index: Int get() {
        val selected = state.selection
        val i = matches.binarySearchBy(selected.min) { it.start }
        return if (i >= 0 && matches[i].endExclusive == selected.max) i else -1
    }

    fun open(replace: Boolean = false) {
        if (!state.canNavigate) return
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
        cached = null
        visible = false
        replacing = false
        state.focusEditor()
    }

    fun next(backward: Boolean = false): Boolean {
        if (!state.canNavigate || matches.isEmpty()) return false
        val selected = state.selection
        val hits = matches
        val index = if (backward) {
            val i = hits.binarySearchBy(selected.min) { it.endExclusive }
            when {
                i >= 0 -> i
                i == -1 -> hits.lastIndex
                else -> -i - 2
            }
        } else {
            val i = hits.binarySearchBy(selected.max) { it.start }
            if (i >= 0) i else (-i - 1) % hits.size
        }
        val hit = hits[index]
        state.reveal(TextRange(hit.start, hit.endExclusive))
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
        if (!state.canEdit || exceedsReplacementLimit || matches.isEmpty()) return false
        val value = replacement
        val base = state.context()
        val results = hits
        // 按原文范围顺序生成一次替换，避免大量匹配逐个移动文本缓冲区。
        val length = base.text.length.toLong() + results.size.toLong() * (value.length - results.term.length)
        val result = buildString(length.toInt()) {
            var tail = 0
            for (i in results.indices) {
                val start = results.start(i)
                append(base.text, tail, start)
                append(value)
                tail = start + results.term.length
            }
            append(base.text, tail, base.text.length)
        }
        val cursor = results.start(0) + value.length
        return state.applyTransaction(base.replace(0, base.text.length, result, EditorSelection(cursor)))
    }
}

// 固定长度的字面量查询只需保存起点，分块增长，避免大量命中时反复复制大数组。
private class SearchIndex(val text: String, val term: String, val exact: Boolean) : AbstractList<SourceRange>() {
    private val blocks = mutableListOf<IntArray>()
    private val blockSize = (text.length / term.length.coerceAtLeast(1)).coerceIn(1, 1024)
    override val size: Int

    init {
        var count = 0
        var offset = 0
        // 全部替换会一次重建全文，不能让单个命中切开合法的代理对。
        val searchable = term.isNotEmpty() && !term.first().isLowSurrogate() && !term.last().isHighSurrogate()
        while (searchable && offset <= text.length - term.length) {
            val first = text.indexOf(term, offset, ignoreCase = !exact)
            if (first < 0) break
            // 整块连续命中只存一个起点。间隔或大小写不同的部分交给原来的字面量搜索。
            val limit = minOf(blockSize, (text.length - first) / term.length)
            var run = 1
            while (run < limit && text.startsWith(term, first + run * term.length)) run++
            offset = first + run * term.length
            if (run == limit) {
                blocks.add(intArrayOf(first))
            } else {
                val block = IntArray(limit)
                for (i in 0 until run) block[i] = first + i * term.length
                while (run < limit) {
                    val at = text.indexOf(term, offset, ignoreCase = !exact)
                    if (at < 0) break
                    block[run++] = at
                    offset = at + term.length
                }
                blocks.add(block)
            }
            count += run
            if (run < blockSize) break
        }
        size = count
    }

    fun start(i: Int): Int {
        val block = blocks[i / blockSize]
        val slot = i % blockSize
        return if (block.size == 1) block[0] + slot * term.length else block[slot]
    }

    override fun get(index: Int): SourceRange {
        if (index !in indices) throw IndexOutOfBoundsException(index.toString())
        val at = start(index)
        return SourceRange(at, at + term.length)
    }

    fun lowerBound(offset: Int): Int {
        var low = 0
        var high = size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (start(mid) < offset) low = mid + 1 else high = mid
        }
        return low
    }
}
