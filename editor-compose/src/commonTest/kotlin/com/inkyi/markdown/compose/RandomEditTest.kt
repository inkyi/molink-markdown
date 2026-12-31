package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.EditTransaction
import com.inkyi.markdown.core.EditorSelection
import com.inkyi.markdown.core.TextChange
import kotlin.random.Random
import kotlin.test.*

class RandomEditTest {
    private data class Frame(val text: String, val selection: TextRange)

    private val pieces = listOf("", "中文", "🌿", "\r\n", "**甲**", "\t", "a", "| 乙 |", "~~~\n", "e\u0301")

    // 参考模型直接在字符串上选取完整字符边界，避免从组合换行或代理对中间切开。
    private fun boundaries(text: String) = (0..text.length).filter {
        it == 0 || it == text.length || (!text[it].isLowSurrogate() && !(text[it - 1] == '\r' && text[it] == '\n'))
    }

    @Test fun seededTransactionsRoundTrip() {
        for (seed in listOf(1, 42, 20261231, 71239, 8675309, 314159)) {
            val trace = mutableListOf<String>()
            try {
                exercise(Random(seed), trace)
            } catch (failure: Throwable) {
                throw AssertionError("seed=$seed\n" + trace.joinToString("\n"), failure)
            }
        }
    }

    private fun exercise(random: Random, trace: MutableList<String>) {
        val initial = "# **标题**\r\n| 甲 | 🌱 |\r\n| --- | --- |\r\n~~~\n代码\n~~~"
        val state = MarkdownEditorState("random", initial)
        val history = mutableListOf(Frame(initial, TextRange.Zero))
        fun verify(frame: Frame) {
            assertEquals(frame.text, state.markdown)
            assertEquals(frame.selection, state.selection)
        }
        repeat(48) { step ->
            val source = history.last().text
            val points = boundaries(source)
            val cuts = List(4) { points.random(random) }.sorted()
            val changes = mutableListOf(TextChange(cuts[0], cuts[1], pieces.random(random)))
            if (step % 2 == 0 && cuts[2] > cuts[0]) {
                changes.add(TextChange(cuts[2], cuts[3], pieces.random(random)))
            }
            // 按原始坐标从右向左拼接，与生产代码的升序缓冲区实现独立。
            var expected = source
            for (change in changes.asReversed()) {
                expected = expected.replaceRange(change.start, change.end, change.replacement)
            }
            val next = boundaries(expected)
            val selection = TextRange(next.random(random), next.random(random))
            val frame = Frame(expected, selection)
            trace.add("$step $changes -> $selection")
            val edit = EditTransaction(state.context(), changes.reversed(), EditorSelection(selection.start, selection.end))
            assertEquals(expected, edit.resolve(state.context()))
            assertEquals(expected != source, state.applyTransaction(edit))
            if (expected != source) history.add(frame)
            assertFalse(state.applyTransaction(edit))
            verify(history.last())
        }
        for (i in history.lastIndex downTo 1) {
            trace.add("undo $i")
            assertTrue(state.undo())
            verify(history[i - 1])
        }
        assertFalse(state.canUndo)
        for (i in 1..history.lastIndex) {
            trace.add("redo $i")
            assertTrue(state.redo())
            verify(history[i])
        }
        assertFalse(state.canRedo)
    }
}
