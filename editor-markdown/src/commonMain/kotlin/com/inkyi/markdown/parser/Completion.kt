package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*

data class CompletionQuery(val trigger: String, val query: String, val start: Int)
data class CompletionItem(val label: String, val markdown: String, val caret: Int = markdown.length)

fun interface CompletionProvider {
    suspend fun suggest(query: CompletionQuery): List<CompletionItem>
}

private val token = Regex("""(?:^|\s)(/|@|\[\[)([\w\u0080-\uFFFF-]{0,48})$""")

fun EditContext.completionQuery(): CompletionQuery? {
    if (!selection.collapsed) return null
    val end = selection.end
    val match = token.find(text.substring((end - 52).coerceAtLeast(0), end)) ?: return null
    val trigger = match.groupValues[1]
    val query = match.groupValues[2]
    val start = end - trigger.length - query.length
    val line = text.lastIndexOf('\n', start) + 1
    val prefix = text.substring(line, start)
    if (trigger == "/" && prefix.isNotBlank()) return null
    if (prefix.startsWith("    ") || prefix.startsWith('\t') || prefix.count { it == '`' } % 2 != 0 || text.inFence(line)) return null
    return CompletionQuery(trigger, query, start)
}

fun EditContext.complete(item: CompletionItem): EditTransaction? {
    val token = completionQuery() ?: return null
    if (item.caret !in 0..item.markdown.length) return null
    return replace(token.start, selection.end, item.markdown, EditorSelection(token.start + item.caret))
}

private val commands = listOf(
    CompletionItem("h1 一级标题", "# "),
    CompletionItem("h2 二级标题", "## "),
    CompletionItem("h3 三级标题", "### "),
    CompletionItem("task 任务", "- [ ] "),
    CompletionItem("list 无序列表", "- "),
    CompletionItem("number 有序列表", "1. "),
    CompletionItem("quote 引用", "> "),
    CompletionItem("code 代码块", "```\n\n```", 4),
    CompletionItem("table 表格", MarkdownTable().render(), 2),
    CompletionItem("link 链接", "[]()", 1),
    CompletionItem("rule 分隔线", "---\n"),
)

fun CompletionQuery.commands(): List<CompletionItem> =
    if (trigger == "/") commands.filter { it.label.contains(query, ignoreCase = true) } else emptyList()
