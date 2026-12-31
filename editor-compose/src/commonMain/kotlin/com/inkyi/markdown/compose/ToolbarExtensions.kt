package com.inkyi.markdown.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import com.inkyi.markdown.core.EditContext
import com.inkyi.markdown.core.EditTransaction
import kotlinx.coroutines.*

enum class MarkdownToolbarPosition { Start, AfterNavigation, AfterFormatting, End }

/** 同一位置按列表顺序展示。分组 ID 在一个工具栏中必须唯一。 */
class MarkdownToolbarGroup(
    val id: String,
    val position: MarkdownToolbarPosition = MarkdownToolbarPosition.End,
    val separated: Boolean = true,
    val onError: (Exception) -> Unit = {},
    val onRejected: () -> Unit = {},
    val content: @Composable MarkdownToolbarScope.() -> Unit,
)

val LocalMarkdownToolbarGroups = compositionLocalOf<List<MarkdownToolbarGroup>> { emptyList() }

class MarkdownMenuItem(
    val label: String,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val icon: (@Composable (Color) -> Unit)? = null,
    val onClick: suspend EditContext.() -> EditTransaction?,
)

/** 每组同时执行一个操作。返回 null 表示取消或只执行宿主操作。 */
@Stable
class MarkdownToolbarScope internal constructor(
    val state: MarkdownEditorState,
    private val scope: CoroutineScope,
    private val group: State<MarkdownToolbarGroup>,
    private val readOnly: State<Boolean>,
    private val palette: State<MarkdownColors>,
) {
    val colors get() = palette.value
    var busy by mutableStateOf(false)
        private set
    private val editable get() = !readOnly.value && state.canEdit
    val enabled get() = editable && !busy

    fun execute(action: suspend EditContext.() -> EditTransaction?) {
        if (!enabled || !scope.isActive) return
        val base = state.context()
        val generation = state.mountGeneration
        busy = true
        scope.launch {
            try {
                val edit = base.action() ?: return@launch
                ensureActive()
                if (editable && generation == state.mountGeneration && edit.base === base && state.applyTransaction(edit)) {
                    state.focusEditor()
                } else {
                    deliverToHost { group.value.onRejected() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                deliverToHost { group.value.onError(e) }
            } finally {
                busy = false
            }
        }
    }

    @Composable
    fun Button(
        label: String,
        enabled: Boolean = true,
        selected: Boolean = false,
        icon: (@Composable (Color) -> Unit)? = null,
        onClick: suspend EditContext.() -> EditTransaction?,
    ) {
        Tool(if (icon == null) label else null, label, colors, this.enabled && enabled,
            active = selected, glyph = icon) { if (enabled) execute(onClick) }
    }

    @Composable
    fun Menu(
        label: String,
        items: List<MarkdownMenuItem>,
        enabled: Boolean = true,
        selected: Boolean = false,
        icon: (@Composable (Color) -> Unit)? = null,
    ) {
        if (items.isEmpty()) return
        val available = this.enabled && enabled && items.any { it.enabled }
        var expanded by remember(available) { mutableStateOf(false) }
        var height by remember { mutableIntStateOf(0) }
        Box(Modifier.onSizeChanged { height = it.height }) {
            Tool(if (icon == null) label else null, label, colors, available,
                active = selected || expanded, glyph = icon) { if (available) expanded = true }
            if (expanded) ToolbarPopup(height, colors, { expanded = false }) {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    for (item in items) {
                        Tool(item.label, item.label, colors, item.enabled, active = item.selected, glyph = item.icon) {
                            if (item.enabled) {
                                expanded = false
                                execute(item.onClick)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExtensionGroups(
    position: MarkdownToolbarPosition,
    state: MarkdownEditorState,
    colors: MarkdownColors,
    readOnly: Boolean,
) {
    val groups = LocalMarkdownToolbarGroups.current
    if (groups.isEmpty()) return
    if (position == MarkdownToolbarPosition.Start) {
        require(groups.all { it.id.isNotBlank() } && groups.distinctBy { it.id }.size == groups.size) {
            "Toolbar group IDs must be nonblank and unique"
        }
    }
    for (group in groups) {
        if (group.position != position) continue
        key(state, group.id) {
            val coroutineScope = rememberCoroutineScope()
            val current = rememberUpdatedState(group)
            val locked = rememberUpdatedState(readOnly)
            val palette = rememberUpdatedState(colors)
            val tools = remember { MarkdownToolbarScope(state, coroutineScope, current, locked, palette) }
            if (group.separated && position != MarkdownToolbarPosition.Start) Divider(colors)
            group.content(tools)
            if (group.separated && position == MarkdownToolbarPosition.Start) Divider(colors)
        }
    }
}
