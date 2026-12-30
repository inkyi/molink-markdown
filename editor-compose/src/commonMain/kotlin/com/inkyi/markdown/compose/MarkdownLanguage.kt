package com.inkyi.markdown.compose

import androidx.compose.runtime.*
import com.inkyi.markdown.parser.*

enum class MarkdownLanguage {
    Chinese, English;

    fun text(chinese: String, english: String) = if (this == English) english else chinese

    internal fun command(command: SlashCommand): CompletionItem {
        val title = when (command) {
            SlashCommand.H1 -> text("一级标题", "Heading 1")
            SlashCommand.H2 -> text("二级标题", "Heading 2")
            SlashCommand.H3 -> text("三级标题", "Heading 3")
            SlashCommand.TASK -> text("任务", "")
            SlashCommand.LIST -> text("无序列表", "")
            SlashCommand.NUMBER -> text("有序列表", "")
            SlashCommand.QUOTE -> text("引用", "")
            SlashCommand.CODE -> text("代码块", "")
            SlashCommand.TABLE -> text("表格", "")
            SlashCommand.LINK -> text("链接", "")
            SlashCommand.RULE -> text("分隔线", "Horizontal line")
        }
        val body = if (command == SlashCommand.TABLE) newTable().render() else command.markdown
        return CompletionItem("${command.id} $title".trimEnd(), body, command.caret)
    }

    internal fun newTable() = if (this == Chinese) MarkdownTable(listOf(listOf("标题一", "标题二"), listOf("", "")))
        else MarkdownTable(listOf(listOf("Header 1", "Header 2"), listOf("", "")))
}

val LocalMarkdownLanguage = staticCompositionLocalOf { MarkdownLanguage.Chinese }

@Composable
fun ProvideMarkdownLanguage(language: MarkdownLanguage, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalMarkdownLanguage provides language,
        LocalMarkdownToolbarLabels provides { language.text(it.chinese, it.english) },
        content = content,
    )
}
