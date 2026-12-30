package com.inkyi.markdown.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*

@Composable
internal fun SearchBar(search: MarkdownSearch, colors: MarkdownColors, readOnly: Boolean) {
    val ui = LocalMarkdownLanguage.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(search.request) { focus.requestFocus() }
    val style = TextStyle(colors.text, 14.sp)
    @Composable fun action(text: String, enabled: Boolean = true, click: () -> Unit) {
        BasicText(text, Modifier.clickable(enabled = enabled, role = Role.Button, onClick = click).padding(8.dp),
            style = style.copy(color = if (enabled) colors.accent else colors.muted.copy(alpha = 0.6f)))
    }
    @Composable fun field(label: String, state: TextFieldState, modifier: Modifier) {
        BasicTextField(state, modifier.semantics { contentDescription = label }
            .background(colors.muted.copy(alpha = 0.1f)).padding(8.dp),
            textStyle = style, lineLimits = TextFieldLineLimits.SingleLine, cursorBrush = SolidColor(colors.accent),
            decorator = { input ->
                Box {
                    if (state.text.isEmpty()) BasicText(label, style = style.copy(color = colors.muted))
                    input()
                }
            })
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).onPreviewKeyEvent {
        when {
            it.type != KeyEventType.KeyDown || search.findField.composition != null || search.replaceField.composition != null -> false
            it.key == Key.Escape -> { search.close(); true }
            it.key == Key.Enter || it.key == Key.F3 -> search.next(it.isShiftPressed)
            else -> false
        }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            field(ui.text("查找", "Find"), search.findField, Modifier.weight(1f).focusRequester(focus))
            BasicText(" ${search.index + 1}/${search.matches.size}", style = style)
            action(if (search.matchCase) ui.text("区分", "Case") else "Aa") { search.matchCase = !search.matchCase }
            action("↑") { search.next(true) }
            action("↓") { search.next() }
            if (!readOnly) action(if (search.replacing) ui.text("收起", "Hide") else ui.text("替换", "Replace")) { search.open(!search.replacing) }
            action("×") { search.close() }
        }
        if (search.replacing && !readOnly) {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                field(ui.text("替换为", "Replace with"), search.replaceField, Modifier.weight(1f))
                action(ui.text("替换当前", "Replace"), search.index >= 0) { search.replaceCurrent() }
                val limited = search.exceedsReplacementLimit
                val label = if (limited) ui.text("替换结果过长", "Result too large") else ui.text("全部替换", "Replace all")
                action(label, search.matches.isNotEmpty() && !limited) { search.replaceAll() }
            }
        }
    }
}
