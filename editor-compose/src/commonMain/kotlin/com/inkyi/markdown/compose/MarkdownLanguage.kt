package com.inkyi.markdown.compose

import androidx.compose.runtime.*
import com.inkyi.markdown.parser.MarkdownTable

enum class MarkdownLanguage {
    Chinese, English;

    fun text(chinese: String, english: String) = if (this == English) english else chinese

    internal fun newTable() = if (this == Chinese) MarkdownTable()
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
