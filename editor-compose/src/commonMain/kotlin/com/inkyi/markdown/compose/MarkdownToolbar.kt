package com.inkyi.markdown.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.hoverable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkyi.markdown.compose.ToolbarIcon.*

private val groups = listOf(
    listOf(Heading1, Heading2, Heading3),
    listOf(Bold, Italic, Strike, Code, Link),
    listOf(Quote, Bullet, Number, Task),
    listOf(Outdent, Indent),
)

@Composable
internal fun Divider(colors: MarkdownColors) {
    Spacer(Modifier.padding(horizontal = 4.dp).size(1.dp, 16.dp).background(
        colors.muted.copy(alpha = 0.3f)))
}

/** 与编辑器共享同一个状态，窄屏可横向滚动。 */
@Composable
fun MarkdownToolbar(
    state: MarkdownEditorState,
    modifier: Modifier = Modifier,
    colors: MarkdownColors = LocalMarkdownTheme.current.colors,
    readOnly: Boolean = false,
) {
    val options = LocalMarkdownOptions.current
    val editable = !readOnly && state.canEdit
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExtensionGroups(MarkdownToolbarPosition.Start, state, colors, readOnly)
        IconTool(Undo, colors, editable && state.canUndo) { state.undo(); state.focusEditor() }
        IconTool(Redo, colors, editable && state.canRedo) { state.redo(); state.focusEditor() }
        IconTool(Find, colors, state.canNavigate, active = state.search.visible) {
            if (state.search.visible) state.search.close() else state.search.open()
        }
        IconTool(Table, colors, editable, active = state.editingTable) { state.tableBase = state.context() }
        key(state) { ResourceTools(state, colors, editable) }
        IconTool(Outline, colors, state.canNavigate, active = state.outlineVisible) {
            state.outlineVisible = !state.outlineVisible
        }
        ExtensionGroups(MarkdownToolbarPosition.AfterNavigation, state, colors, readOnly)
        for (group in groups) {
            if (group.all { it.label in options.hiddenTools }) continue
            Divider(colors)
            for (icon in group) {
                IconTool(icon, colors, editable) {
                    state.execute(checkNotNull(icon.command))
                    state.focusEditor()
                }
            }
        }
        ExtensionGroups(MarkdownToolbarPosition.AfterFormatting, state, colors, readOnly)
        if (ClipCommand.entries.any { it.icon.label !in options.hiddenTools }) {
            Divider(colors)
            key(state) { ClipboardTools(state, colors, editable) }
        }
        for (tool in options.extraTools) {
            Tool(tool.symbol, tool.description, colors, editable) {
                if (state.canEdit) {
                    tool.transaction(state.context())?.let(state::applyTransaction)
                    state.focusEditor()
                }
            }
        }
        ExtensionGroups(MarkdownToolbarPosition.End, state, colors, readOnly)
    }
}

@Composable
internal fun IconTool(
    icon: ToolbarIcon,
    colors: MarkdownColors,
    enabled: Boolean,
    active: Boolean = false,
    feedback: String? = null,
    onClick: () -> Unit,
) {
    if (icon.label in LocalMarkdownOptions.current.hiddenTools) return
    val label = if (icon == Paste && LocalMarkdownSmartPaste.current != null)
        LocalMarkdownLanguage.current.text("智能粘贴", "Smart paste")
    else LocalMarkdownToolbarLabels.current(icon.label).ifBlank { icon.label.chinese }
    Tool(null, label, colors, enabled, icon, active, feedback, onClick = onClick)
}

@Composable
internal fun Tool(
    text: String?,
    label: String,
    colors: MarkdownColors,
    enabled: Boolean,
    icon: ToolbarIcon? = null,
    active: Boolean = false,
    feedback: String? = null,
    glyph: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val hasIcon = icon != null || glyph != null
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
            .then(if (focused && enabled) Modifier.border(1.dp, colors.accent, RoundedCornerShape(6.dp)) else Modifier)
            .background(colors.accent.copy(alpha = fill))
            .semantics { contentDescription = label; if (active) selected = true }
            .then(if (!enabled && hasIcon) Modifier.hoverable(interaction) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (hasIcon && text == null) Modifier.size(size)
                else Modifier.sizeIn(minWidth = size, minHeight = size).padding(horizontal = 7.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // 提示使用独立浮层，避免按钮宽度变化挤动窄屏上的相邻操作。
        if (feedback != null) Popup(alignment = Alignment.BottomCenter,
            offset = IntOffset(0, with(LocalDensity.current) { 32.dp.roundToPx() })) {
            BasicText(feedback, Modifier.background(colors.text, RoundedCornerShape(6.dp))
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = 10.dp, vertical = 6.dp),
                style = TextStyle(if (colors.text.luminance() > 0.45f) Color.Black else Color.White, 12.sp))
        } else if (!pressed && (hasIcon && text == null && (hover || focused) || enabled && hover && label != text)) {
            var visible by remember(label) { mutableStateOf(false) }
            LaunchedEffect(label) { delay(500); visible = true }
            if (visible) Popup(alignment = Alignment.BottomCenter,
                offset = IntOffset(0, with(LocalDensity.current) { 33.dp.roundToPx() })) {
                val foreground = if (colors.text.luminance() > 0.45f) Color.Black else Color.White
                BasicText(label, Modifier.background(colors.text, RoundedCornerShape(5.dp))
                    .padding(horizontal = 9.dp, vertical = 5.dp), style = TextStyle(foreground, 12.sp))
            }
        }
        val tint = when {
            active -> colors.accent
            enabled -> colors.text
            else -> colors.muted.copy(alpha = 0.45f)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            glyph?.invoke(tint)
            if (icon != null) ToolbarGlyph(icon, tint)
            if (text != null) BasicText(
                text,
                style = TextStyle(tint, if (text.length == 1) 17.sp else 13.sp, fontWeight = FontWeight.Medium),
            )
        }
    }
}
