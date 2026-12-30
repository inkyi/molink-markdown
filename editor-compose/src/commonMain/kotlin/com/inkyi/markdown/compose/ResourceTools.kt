package com.inkyi.markdown.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.inkyi.markdown.compose.MarkdownToolbarText.*
import com.inkyi.markdown.parser.MarkdownResourceImporter
import kotlinx.coroutines.launch

/** 导入器由宿主提供，返回空列表表示取消。省略某一项即可隐藏对应操作。 */
data class MarkdownResourceOptions(
    val imageImporter: MarkdownResourceImporter? = null,
    val attachmentImporter: MarkdownResourceImporter? = null,
    val onImportResult: (ImportResult) -> Unit = {},
)

val LocalMarkdownResourceOptions = staticCompositionLocalOf { MarkdownResourceOptions() }

internal fun MarkdownResourceOptions.actions(hidden: Set<MarkdownToolbarText>) =
    if (Insert in hidden) emptyList() else listOfNotNull(
        imageImporter?.let { InsertImage to it },
        attachmentImporter?.let { InsertAttachment to it },
    ).filterNot { it.first in hidden }

@Composable
internal fun ResourceTools(state: MarkdownEditorState, colors: MarkdownColors, editable: Boolean) {
    val options = LocalMarkdownResourceOptions.current
    val actions = options.actions(LocalMarkdownOptions.current.hiddenTools)
    if (actions.isEmpty()) return
    val labels = LocalMarkdownToolbarLabels.current
    fun label(key: MarkdownToolbarText) = labels(key).ifBlank { key.chinese }
    val scope = rememberCoroutineScope()
    var expanded by remember(state, editable) { mutableStateOf(false) }
    var busy by remember(state) { mutableStateOf(false) }
    val available by rememberUpdatedState(editable)
    fun start(importer: MarkdownResourceImporter) {
        expanded = false
        if (busy || !available) return
        busy = true
        scope.launch {
            try {
                val result = state.importResources {
                    val resources = importer.importResources()
                    if (available) resources else emptyList()
                }
                deliverToHost { options.onImportResult(result) }
                if (available) state.focusEditor()
            } finally {
                busy = false
            }
        }
    }
    fun icon(key: MarkdownToolbarText?) = when (key) {
        InsertImage -> ToolbarIcon.InsertImage
        InsertAttachment -> ToolbarIcon.InsertAttachment
        else -> ToolbarIcon.Insert
    }
    var height by remember { mutableIntStateOf(0) }
    Box(Modifier.onSizeChanged { height = it.height }) {
        val single = actions.singleOrNull()
        IconTool(icon(single?.first), colors, editable && !busy, active = expanded) {
            if (single == null) expanded = true else start(single.second)
        }
        if (expanded) {
            ToolbarPopup(height, colors, { expanded = false }) {
                for ((key, importer) in actions) {
                    Tool(label(key), label(key), colors, editable && !busy, icon(key)) { start(importer) }
                }
            }
        }
    }
}

@Composable
internal fun ToolbarPopup(height: Int, colors: MarkdownColors, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val focus = LocalFocusManager.current
    val shape = RoundedCornerShape(8.dp)
    fun dismiss() {
        onDismiss()
        // 弹层会消费第一次外部点击，主动解除触发按钮的焦点及提示。
        focus.clearFocus()
    }
    Popup(
        alignment = Alignment.TopStart,
        offset = androidx.compose.ui.unit.IntOffset(0, height),
        onDismissRequest = ::dismiss,
        properties = PopupProperties(focusable = true),
    ) {
        val menuFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { menuFocus.requestFocus() }
        Column(Modifier.onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                dismiss()
                true
            } else false
        }.focusRequester(menuFocus).background(colors.codeBackground, shape)
            .border(1.dp, colors.muted.copy(alpha = 0.35f), shape).padding(4.dp)) {
            content()
        }
    }
}
