package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*

private val widthSuffix = Regex("""(?:^| )width=([1-9][0-9]|100)%$""")

val SyntaxSpan.widthPercent: Int?
    get() = imageTitle?.let { widthSuffix.find(it.drop(1).dropLast(1))?.groupValues?.get(1)?.toInt() }

fun MarkdownSyntax.imageAt(start: Int, end: Int) = images.firstOrNull {
    start >= it.range.start && end <= it.range.endExclusive
}

/** 使用标准图片标题的末尾标记，保持替代文本、原有标题及地址不变。 */
fun EditContext.resizeImage(syntax: MarkdownSyntax, percent: Int?, imageStart: Int? = null): EditTransaction? {
    if (syntax.source != document || (percent != null && percent !in 10..100)) return null
    val image = if (imageStart == null) syntax.imageAt(selection.start, selection.end)
        else syntax.images.firstOrNull { it.range.start == imageStart && it.resource?.image == true }
    if (image == null) return null
    if (percent == image.widthPercent) return null
    val end = image.range.endExclusive - 1
    val title = image.imageTitle
    val start = if (title == null) end else text.lastIndexOf(title, end)
    if (start <= image.range.start || text[end] != ')') return null
    val original = title?.drop(1)?.dropLast(1).orEmpty().replace(widthSuffix, "")
    val content = if (percent == null) original else original + (if (original.isEmpty()) "" else " ") + "width=$percent%"
    val value = when {
        content.isEmpty() -> ""
        title == null -> " \"$content\""
        else -> title.first() + content + title.last()
    }
    val from = if (value.isEmpty() && text[start - 1] == ' ') start - 1 else start
    // 调整预览尺寸时光标留在引用边界，避免切入源码编辑。
    val to = start + (title?.length ?: 0)
    val caret = when {
        selection.collapsed && selection.head == image.range.endExclusive ->
            image.range.endExclusive + value.length - (to - from)
        imageStart != null || selection.start == image.range.start -> image.range.start
        else -> image.range.start + 1
    }
    return replace(from, to, value, EditorSelection(caret))
}
