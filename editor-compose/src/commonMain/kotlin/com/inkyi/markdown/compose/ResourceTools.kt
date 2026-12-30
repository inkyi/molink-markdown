package com.inkyi.markdown.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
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
            val shape = RoundedCornerShape(8.dp)
            Popup(
                alignment = Alignment.TopStart,
                offset = androidx.compose.ui.unit.IntOffset(0, height),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                Column(Modifier.background(colors.codeBackground, shape)
                    .border(1.dp, colors.muted.copy(alpha = 0.35f), shape).padding(4.dp)) {
                    for ((key, importer) in actions) {
                        Tool(label(key), label(key), colors, editable && !busy, icon(key)) { start(importer) }
                    }
                }
            }
        }
    }
}
