package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*

data class CompletionQuery(val trigger: String, val query: String, val start: Int)
data class CompletionItem(val label: String, val markdown: String, val caret: Int = markdown.length)

fun interface CompletionProvider {
    suspend fun suggest(query: CompletionQuery): List<CompletionItem>
}

private val token = Regex("""(?:^|\s)(/|@|\[\[)([\w\u0080-\uFFFF-]{0,48})$""")

/** 每个活跃文档独立持有，在同一线程使用。一次性调用可直接使用同名顶层函数。 */
class MarkdownAnalysisSession {
    private val fences = FenceCache()

    fun continueList(text: String, caret: Int) = continueList(text, caret, fences)
    fun completionQuery(context: EditContext) = context.completionQuery(fences)
    fun complete(context: EditContext, item: CompletionItem) = context.complete(item, fences)
    fun clear() = fences.clear()
}

fun EditContext.completionQuery(): CompletionQuery? = completionQuery(null)

private fun EditContext.completionQuery(cache: FenceCache?): CompletionQuery? {
    if (!selection.collapsed) return null
    val end = selection.end
    val match = token.find(text.substring((end - 52).coerceAtLeast(0), end)) ?: return null
    val trigger = match.groupValues[1]
    val query = match.groupValues[2]
    val start = end - trigger.length - query.length
    val line = text.lastIndexOf('\n', start) + 1
    val prefix = text.substring(line, start)
    if (trigger == "/" && prefix.isNotBlank()) return null
    if (prefix.startsWith("    ") || prefix.startsWith('\t') || prefix.count { it == '`' } % 2 != 0 ||
        (cache?.contains(text, line) ?: text.inFence(line))) return null
    return CompletionQuery(trigger, query, start)
}

fun EditContext.complete(item: CompletionItem): EditTransaction? = complete(item, null)

private fun EditContext.complete(item: CompletionItem, cache: FenceCache?): EditTransaction? {
    val token = completionQuery(cache) ?: return null
    if (item.caret !in 0..item.markdown.length) return null
    return replace(token.start, selection.end, item.markdown, EditorSelection(token.start + item.caret))
}

/** 内置命令使用稳定标识，显示文案交给调用方。 */
enum class SlashCommand(val id: String, val markdown: String, val caret: Int = markdown.length) {
    H1("h1", "# "), H2("h2", "## "), H3("h3", "### "),
    TASK("task", "- [ ] "), LIST("list", "- "), NUMBER("number", "1. "),
    QUOTE("quote", "> "), CODE("code", "```\n\n```", 4),
    TABLE("table", MarkdownTable().render(), 2), LINK("link", "[]()", 1), RULE("rule", "---\n"),
}

fun CompletionQuery.commands(): List<CompletionItem> = commands { CompletionItem(it.id, it.markdown, it.caret) }

fun CompletionQuery.commands(
    present: (SlashCommand) -> CompletionItem,
): List<CompletionItem> = if (trigger == "/") {
    SlashCommand.entries.mapNotNull { command ->
        val item = present(command)
        item.takeIf { command.id.contains(query, ignoreCase = true) || it.label.contains(query, ignoreCase = true) }
    }
} else emptyList()
