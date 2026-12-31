package com.inkyi.markdown.compose

import com.inkyi.markdown.bench.*
import com.inkyi.markdown.core.DocumentSnapshot
import com.inkyi.markdown.parser.*
import kotlin.test.*

class PipelineBenchmarkTest {
    @Volatile private var sink: Any? = null

    @Test fun stages() {
        if (System.getenv("MME_PIPELINE") != "1") return
        println("PERF runtime=${System.getProperty("java.runtime.version")} heap=${Runtime.getRuntime().maxMemory()}")
        for (size in sizes) {
            val source = DocumentSnapshot("doc", 0, corpus(size))
            val raw = source.text
            val at = raw.indexOf("重要", raw.length / 2)
            val next = source.edit(raw.replaceRange(at, at, "新"))
            val syntax = parseMarkdown(source)
            assertEquals(parseMarkdown(next), syntax.updateBlock(next))
            measure("copy/$size") { sink = raw.replaceRange(at, at, "新") }
            measure("parse/$size") { sink = parseMarkdown(source) }
            measure("incremental/$size") { sink = checkNotNull(syntax.updateBlock(next)) }
            val previous = PageCuts(raw, viewportPages(raw))
            measure("pages/$size") { sink = viewportPages(next.text, previous, caret = at + 1) }

            val dense = "a".repeat(size)
            val search = MarkdownEditorState("search", dense).search
            search.query = "a"
            measure("index/$size") {
                search.close()
                check(search.matches.size == size)
            }
            measure("navigate100/$size") { repeat(100) { check(search.next()) } }
            val sparse = MarkdownEditorState("sparse", dense + "A").search
            sparse.query = "A"
            sparse.matchCase = true
            measure("sparse/$size") {
                sparse.close()
                check(sparse.matches.size == 1)
            }
            val mixed = MarkdownEditorState("mixed", "区分AaAa大小写".repeat(size / 9)).search
            mixed.query = "a"
            measure("mixed/$size") {
                mixed.close()
                check(mixed.matches.size == 4 * (size / 9))
            }
        }
        val table = MarkdownTable(List(5000) { listOf("第$it 行", "乙") })
        val draft = TableDraft(MarkdownEditorState("grid", "").context(), null, table)
        measure("grid/5000") { sink = TableCells(draft) }
        measure("render/5000") { sink = table.render() }
    }
}
