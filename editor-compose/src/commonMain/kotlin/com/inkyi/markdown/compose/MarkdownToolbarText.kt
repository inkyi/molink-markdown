package com.inkyi.markdown.compose

import androidx.compose.runtime.staticCompositionLocalOf

/** 主工具栏的悬停提示、无障碍名称与操作反馈共用这些键。 */
enum class MarkdownToolbarText(val chinese: String, val english: String) {
    Undo("撤销", "Undo"),
    Redo("重做", "Redo"),
    Find("查找和替换", "Find and replace"),
    Table("编辑表格", "Edit table"),
    Outline("标题大纲", "Document outline"),
    Heading1("1 级标题", "Heading 1"),
    Heading2("2 级标题", "Heading 2"),
    Heading3("3 级标题", "Heading 3"),
    Bold("加粗", "Bold"),
    Italic("斜体", "Italic"),
    Strike("删除线", "Strikethrough"),
    Code("行内代码", "Inline code"),
    Link("链接", "Link"),
    Quote("引用", "Block quote"),
    Bullet("无序列表", "Bulleted list"),
    Number("有序列表", "Numbered list"),
    Task("任务列表", "Task list"),
    Outdent("减少缩进", "Decrease indent"),
    Indent("增加缩进", "Increase indent"),
    Copy("复制", "Copy"),
    Cut("剪切", "Cut"),
    Paste("粘贴纯文本", "Paste as plain text"),
    Done("完成", "Done"),
    Empty("没有文本", "No text available"),
    Stale("选区已变化", "Selection changed"),
    Blocked("不可用", "Unavailable"),
    Failed("剪贴板不可用", "Clipboard unavailable"),
    Insert("插入", "Insert"),
    InsertImage("插入图片", "Insert image"),
    InsertAttachment("插入附件", "Insert attachment"),
}

/** 宿主可按当前语言提供内置文案或应用自己的资源映射。 */
val LocalMarkdownToolbarLabels = staticCompositionLocalOf<(MarkdownToolbarText) -> String> {
    { it.chinese }
}
