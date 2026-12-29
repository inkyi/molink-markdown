package com.inkyi.markdown.compose

import androidx.compose.ui.text.TextRange
import com.inkyi.markdown.core.DocumentSnapshot
import com.inkyi.markdown.parser.*
import java.lang.management.ManagementFactory
import kotlin.test.*

class LongDocumentTest {
    private val paragraph = "## 示例\n\n写下 **重要** 观察与 `记录`，[资料](sample://ref)。\n\n"
    private fun corpus(size: Int): String {
        val bytes = paragraph.toByteArray().size
        return paragraph.repeat(size / bytes) + "x".repeat(size % bytes)
    }

    private fun measure(label: String, block: () -> Unit) {
        repeat(2) { block() }
        val times = List(11) {
            val start = System.nanoTime()
            block()
            (System.nanoTime() - start) / 1000
        }.sorted()
        println("BENCH $label p50_us=${times[5]} p95_us=${times.last()}")
    }

    @Test
    fun largeDocument() {
        val run = System.getenv("MME_BENCH") == "1"
        for (size in if (run) listOf(10240, 102400, 1048576) else listOf(10240)) {
            val source = DocumentSnapshot("bench", 0, corpus(size))
            val syntax = parseMarkdown(source)
            assertTrue(syntax.spans.isNotEmpty())
            val middle = source.text.indexOf("重要", source.text.length / 2)
            val next = source.edit(source.text.replaceRange(middle, middle, "新"))
            assertEquals(parseMarkdown(next), syntax.updateBlock(next))
            if (!run) continue
            measure("incremental/$size") {
                assertEquals(syntax.spans.size, assertNotNull(syntax.updateBlock(next)).spans.size)
            }
            measure("parse/$size") { assertEquals(syntax.spans.size, parseMarkdown(source).spans.size) }
            val edited = source.text + "字"
            measure("plan/$size") {
                val visible = syntax.unchangedSpans(edited)
                val folds = FoldMap(visible, TextRange(edited.length), null)
                assertTrue(folds.offset(edited.length) in 1..edited.length)
            }
        }
        if (run) {
            for ((label, unit) in listOf("single" to "a", "fence" to "x\n", "quotes" to "> > > x\n")) {
                val text = (if (label == "fence") "```\n" else "") + unit.repeat(102400 / unit.length)
                measure(label) { parseMarkdown(DocumentSnapshot(label, 0, text)) }
            }
            println("BENCH heap_pool_peaks=" + ManagementFactory.getMemoryPoolMXBeans().map { it.name to it.peakUsage?.used })
        }
    }
}
