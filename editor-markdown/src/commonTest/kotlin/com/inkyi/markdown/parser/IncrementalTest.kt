package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*
import kotlin.test.*

class IncrementalTest {
    @Test fun sameAsFullTree() {
        val initial = "# 标题\n\n" + "中文 **abc**\n\n".repeat(3000) +
            "```kt\nval x = 12\n```\n\n## 后\n\n| a |\n| --- |\n| b |"
        var tree = parseMarkdown(DocumentSnapshot("test", 0, initial))
        for ((a, b) in listOf("abc" to "中文 [链接](demo://x)", "12" to "123\n// 中文", "中文 **" to "正文 **")) {
            val next = tree.source.edit(tree.source.text.replaceFirst(a, b))
            tree = assertNotNull(tree.updateBlock(next))
            assertEquals(parseMarkdown(next), tree)
        }
        for (value in listOf("## 新标题", "~~~", "两行\n新行")) {
            assertNull(tree.updateBlock(tree.source.edit(tree.source.text.replaceFirst("正文", value))))
        }
        assertNull(tree.updateBlock(tree.source.edit(tree.source.text.replace("val", "```\nval"))))
    }

    @Test fun typeOpeningFence() {
        var tree = parseMarkdown(DocumentSnapshot("test", 0, "```"))
        for (ch in "kotlin\nval a = 1\n```") {
            val next = tree.source.edit(tree.source.text + ch)
            tree = tree.updateBlock(next) ?: parseMarkdown(next)
            assertEquals(parseMarkdown(next), tree, next.text)
        }
    }
}
