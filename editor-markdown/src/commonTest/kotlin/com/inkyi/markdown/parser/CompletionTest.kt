package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*
import kotlin.test.*

class CompletionTest {
    private fun base(text: String) = EditContext(Any(), DocumentSnapshot("doc", 0, text), EditorSelection(text.length))

    @Test fun onlyAtValidPosition() {
        for (text in listOf("https://x", "mail@abc", "    /", "~~~\n/task", "` @abc", "正文 /")) {
            assertNull(base(text).completionQuery(), text)
        }
        val ctx = base("中文\n/tas")
        val choice = ctx.completionQuery()!!.commands().single()
        assertEquals("中文\n- [ ] ", ctx.complete(choice)!!.resolve(ctx))
        assertEquals("李", base("你好 @李").completionQuery()?.query)
        assertEquals("[[", base("[[手").completionQuery()?.trigger)
    }

    @Test fun customLabelsRetainStableIdsAndNeutralTable() {
        val query = CompletionQuery("/", "tas", 0)
        assertEquals("- [ ] ", query.commands { CompletionItem("任务", it.markdown) }.single().markdown)
        val template = query.copy(query = "table").commands().single()
        assertTrue(parseTable(template.markdown)!!.rows.flatten().all { it.isEmpty() })
    }
}
