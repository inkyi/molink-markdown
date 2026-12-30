package com.inkyi.markdown.sample

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.inkyi.markdown.compose.*

/** 完全由示例提供的模板、图标和控件，不需要在组件中注册业务命令。 */
internal fun sampleToolbar(ui: MarkdownLanguage, notify: (String) -> Unit) = listOf(
    MarkdownToolbarGroup(
        id = "templates",
        position = MarkdownToolbarPosition.AfterNavigation,
        onRejected = { notify(ui.text("正文或选区已变化，未插入", "Document or selection changed")) },
        onError = { notify(ui.text("操作失败", "Action failed")) },
    ) {
        val templates = listOf(
            ui.text("待办", "Task") to "- [ ] ",
            ui.text("引用", "Quote") to "> ",
            ui.text("小标题", "Subheading") to "### ",
        )
        var current by remember { mutableIntStateOf(0) }
        val (title, prefix) = templates[current]

        // 自绘图标使用工具栏传入的颜色，自动跟随主题和禁用状态。
        Button(ui.text("插入模板 · $title", "Insert template · $title"), icon = { tint ->
            Canvas(Modifier.size(18.dp)) {
                val stroke = 1.8.dp.toPx()
                for (y in listOf(0.2f, 0.5f, 0.8f)) {
                    drawLine(tint, Offset(0f, size.height * y), Offset(size.width * 0.52f, size.height * y), stroke)
                }
                drawLine(tint, Offset(size.width * 0.64f, center.y), Offset(size.width, center.y), stroke)
                drawLine(tint, Offset(size.width * 0.82f, size.height * 0.32f),
                    Offset(size.width * 0.82f, size.height * 0.68f), stroke)
            }
        }) {
            replace(selection.start, selection.start, prefix)
        }

        // 菜单只切换宿主状态，返回 null 不修改正文。
        Menu("$title ▾", items = templates.mapIndexed { index, (name, _) ->
            MarkdownMenuItem(name, selected = current == index) {
                current = index
                null
            }
        })

        // 直接使用 Compose 控件。选中文字才显示，通过 execute 复用事务和只读保护。
        if (!state.selection.collapsed) {
            BasicText("Aa", Modifier.semantics {
                contentDescription = ui.text("选区转大写", "Uppercase selection")
            }.clickable(enabled = enabled, role = Role.Button) {
                execute {
                    val value = text.substring(selection.start, selection.end)
                    if (value == value.uppercase()) null else replace(selection.start, selection.end, value.uppercase())
                }
            }.padding(9.dp), style = TextStyle(color = if (enabled) colors.accent else colors.muted))
        }
    },
)
