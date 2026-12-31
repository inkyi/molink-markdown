package com.inkyi.markdown.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.inkyi.markdown.parser.*

internal class HeadingJump(val block: Int)

internal fun MarkdownEditorState.jumpTo(syntax: MarkdownSyntax, heading: MarkdownHeading): Boolean {
    if (!canNavigate || syntax.source != snapshot || syntax.source.text != markdown) return false
    val at = heading.offset
    val index = syntax.blocks.indexOfFirst { at >= it.start && at < it.endExclusive }
    if (index < 0) return false
    reveal(TextRange(at))
    inputState.edit { selection = TextRange(at) }
    jump = HeadingJump(index)
    outlineVisible = false
    focusEditor()
    return true
}

@Composable
internal fun Outline(state: MarkdownEditorState, syntax: MarkdownSyntax?, colors: MarkdownColors) {
    val ui = LocalMarkdownLanguage.current
    val sections = remember(syntax) { syntax?.sections().orEmpty() }
    Column(Modifier.fillMaxWidth().heightIn(max = 192.dp).background(colors.accent.copy(alpha = 0.05f))) {
        Row {
            Tool(ui.text("收起大纲", "Close outline"), ui.text("收起大纲", "Close outline"), colors, true) { state.outlineVisible = false }
            if (state.collapsed.isNotEmpty()) {
                val label = ui.text("全部展开", "Expand all")
                Tool(label, label, colors, state.canNavigate) { state.collapsed = emptyList() }
            }
            if (syntax == null || syntax.headings.isEmpty()) {
                val pending = syntax == null && state.markdown.isNotEmpty()
                BasicText(if (pending) ui.text("正在解析…", "Parsing…") else ui.text("暂无标题", "No headings"), Modifier.padding(8.dp), style = TextStyle(colors.muted))
            }
        }
        if (syntax != null) LazyColumn {
            items(syntax.headings.size) { i ->
                val item = syntax.headings[i]
                val title = item.title.ifBlank { ui.text("无标题", "Untitled") }
                Row(Modifier.padding(start = (12 * item.level).dp)) {
                    val section = sections[item.offset]
                    if (section != null) {
                        val folded = section in state.collapsed
                        val label = if (folded) ui.text("展开", "Expand") else ui.text("折叠", "Collapse")
                        Tool(if (folded) "▸" else "▾", "$label $title", colors, state.canNavigate) {
                            state.toggleSection(syntax, section)
                        }
                    }
                    BasicText("H${item.level}   $title", Modifier.fillMaxWidth().clickable {
                        state.jumpTo(syntax, item)
                    }.padding(vertical = 6.dp), style = TextStyle(colors.text, 14.sp), maxLines = 1)
                }
            }
        }
    }
}
