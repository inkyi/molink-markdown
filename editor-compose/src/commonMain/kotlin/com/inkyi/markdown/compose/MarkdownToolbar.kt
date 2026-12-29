package com.inkyi.markdown.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkyi.markdown.parser.MarkdownCommand
import com.inkyi.markdown.parser.MarkdownCommand.*

private val groups = listOf(
    listOf(H1, H2, H3),
    listOf(BOLD, ITALIC, STRIKE, CODE, LINK),
    listOf(QUOTE, BULLET, NUMBER, TASK),
    listOf(OUTDENT, INDENT),
)

private fun MarkdownCommand.label() = when (this) {
    BOLD -> "加粗"
    ITALIC -> "斜体"
    STRIKE -> "删除线"
    CODE -> "行内代码"
    LINK -> "链接"
    QUOTE -> "引用"
    BULLET -> "无序列表"
    NUMBER -> "有序列表"
    TASK -> "任务列表"
    OUTDENT -> "减少缩进"
    INDENT -> "增加缩进"
    else -> "${name.last()} 级标题"
}

private fun MarkdownCommand.symbol() = when (this) {
    BOLD -> "B"
    ITALIC -> "I"
    STRIKE -> "S"
    CODE -> "</>"
    LINK -> "链接"
    QUOTE -> "引用"
    BULLET -> "• 列表"
    NUMBER -> "1. 列表"
    TASK -> "任务"
    OUTDENT -> "←"
    INDENT -> "→"
    else -> name
}

/** 与编辑器共享同一个状态，窄屏可横向滚动。 */
@Composable
fun MarkdownToolbar(
    state: MarkdownEditorState,
    modifier: Modifier = Modifier,
    colors: MarkdownColors = MarkdownColors(),
    readOnly: Boolean = false,
) {
    val editable = !readOnly && state.canEdit && state.tableBase == null
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tool("↶", "撤销", colors, editable && state.canUndo) { state.undo(); state.focusEditor() }
        Tool("↷", "重做", colors, editable && state.canRedo) { state.redo(); state.focusEditor() }
        Tool("查找", "查找和替换", colors, state.composition == null && state.tableBase == null, active = state.search.visible) {
            if (state.search.visible) state.search.close() else state.search.open()
        }
        Tool("表格", "编辑表格", colors, editable, active = state.editingTable) { state.tableBase = state.context() }
        Tool("大纲", "标题大纲", colors, state.composition == null && state.tableBase == null, active = state.outlineVisible) {
            state.outlineVisible = !state.outlineVisible
        }
        for (group in groups) {
            Spacer(Modifier.padding(horizontal = 5.dp).size(1.dp, 16.dp).background(colors.muted.copy(alpha = 0.3f)))
            for (command in group) {
                Tool(command.symbol(), command.label(), colors, editable, command) {
                    state.execute(command)
                    state.focusEditor()
                }
            }
        }
        ClipboardTools(state, colors, editable)
    }
}

@Composable
internal fun Tool(
    text: String,
    label: String,
    colors: MarkdownColors,
    enabled: Boolean,
    command: MarkdownCommand? = null,
    active: Boolean = false,
    feedback: String? = null,
    onClick: () -> Unit,
) {
    val width = LocalWindowInfo.current.containerSize.width
    val size = if (width in 1..with(LocalDensity.current) { 600.dp.roundToPx() }) 48.dp else 34.dp
    val interaction = remember { MutableInteractionSource() }
    val hover by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val fill = when {
        pressed && enabled -> 0.24f
        active -> 0.16f
        enabled && (hover || focused) -> 0.09f
        else -> 0f
    }
    Box(
        Modifier.clip(RoundedCornerShape(6.dp))
            .background(colors.accent.copy(alpha = fill))
            .semantics { contentDescription = label; if (active) selected = true }
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .sizeIn(minWidth = size, minHeight = size).padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        // 提示使用独立浮层，避免按钮宽度变化挤动窄屏上的相邻操作。
        if (feedback != null) Popup(alignment = Alignment.BottomCenter,
            offset = IntOffset(0, with(LocalDensity.current) { 32.dp.roundToPx() })) {
            BasicText(feedback, Modifier.background(colors.text, RoundedCornerShape(6.dp))
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = 10.dp, vertical = 6.dp),
                style = TextStyle(if (colors.text.luminance() > 0.45f) Color.Black else Color.White, 12.sp))
        } else if (enabled && hover && !pressed && label != text) {
            var visible by remember(label) { mutableStateOf(false) }
            LaunchedEffect(label) { delay(500); visible = true }
            if (visible) Popup(alignment = Alignment.BottomCenter,
                offset = IntOffset(0, with(LocalDensity.current) { 33.dp.roundToPx() })) {
                val foreground = if (colors.text.luminance() > 0.45f) Color.Black else Color.White
                BasicText(label, Modifier.background(colors.text, RoundedCornerShape(5.dp))
                    .padding(horizontal = 9.dp, vertical = 5.dp), style = TextStyle(foreground, 12.sp))
            }
        }
        BasicText(
            text,
            style = TextStyle(
                color = if (active) colors.accent else if (enabled) colors.text else colors.muted.copy(alpha = 0.45f),
                fontSize = if (text.length == 1) 17.sp else 13.sp,
                fontWeight = if (command == BOLD) FontWeight.Bold else FontWeight.Medium,
                fontStyle = if (command == ITALIC) FontStyle.Italic else FontStyle.Normal,
                textDecoration = if (command == STRIKE) TextDecoration.LineThrough else TextDecoration.None,
            ),
        )
    }
}
