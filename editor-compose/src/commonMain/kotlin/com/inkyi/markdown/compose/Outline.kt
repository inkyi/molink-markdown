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
    if (composition != null || syntax.source != snapshot || syntax.source.text != markdown) return false
    val at = heading.offset
    val index = syntax.blocks.indexOfFirst { at >= it.start && at < it.endExclusive }
    if (index < 0) return false
    inputState.edit { selection = TextRange(at) }
    jump = HeadingJump(index)
    outlineVisible = false
    focusEditor()
    return true
}

@Composable
internal fun Outline(state: MarkdownEditorState, syntax: MarkdownSyntax?, colors: MarkdownColors) {
    Column(Modifier.fillMaxWidth().heightIn(max = 192.dp).background(colors.accent.copy(alpha = 0.05f))) {
        Row {
            Tool("收起大纲", "收起大纲", colors, true) { state.outlineVisible = false }
            if (syntax == null || syntax.headings.isEmpty()) {
                val pending = syntax == null && state.markdown.isNotEmpty()
                BasicText(if (pending) "正在解析…" else "暂无标题", Modifier.padding(8.dp), style = TextStyle(colors.muted))
            }
        }
        if (syntax != null) LazyColumn {
            items(syntax.headings.size) { i ->
                val item = syntax.headings[i]
                BasicText("H${item.level}   ${item.title}", Modifier.fillMaxWidth().clickable {
                    state.jumpTo(syntax, item)
                }.padding(start = (12 * item.level).dp, top = 6.dp, bottom = 6.dp),
                    style = TextStyle(colors.text, 14.sp), maxLines = 1)
            }
        }
    }
}
