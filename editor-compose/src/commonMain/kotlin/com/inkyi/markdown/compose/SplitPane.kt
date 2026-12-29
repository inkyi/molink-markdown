package com.inkyi.markdown.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun SplitPane(
    colors: MarkdownColors,
    modifier: Modifier,
    editor: @Composable () -> Unit,
    preview: @Composable () -> Unit,
) {
    var fraction by remember { mutableFloatStateOf(0.5f) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val vertical = maxWidth < 600.dp
        val extent = if (vertical) constraints.maxHeight else constraints.maxWidth
        val drag = rememberDraggableState { delta ->
            fraction = (fraction + delta / extent.coerceAtLeast(1)).coerceIn(0.25f, 0.75f)
        }
        if (vertical) {
            Column {
                Box(Modifier.weight(fraction)) { editor() }
                Box(Modifier.fillMaxWidth().height(16.dp).draggable(drag, Orientation.Vertical), Alignment.Center) {
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(colors.muted))
                }
                Box(Modifier.weight(1 - fraction)) { preview() }
            }
        } else {
            Row {
                Box(Modifier.weight(fraction)) { editor() }
                Box(Modifier.fillMaxHeight().width(20.dp).draggable(drag, Orientation.Horizontal), Alignment.Center) {
                    Spacer(Modifier.fillMaxHeight().width(1.dp).background(colors.muted.copy(alpha = 0.4f)))
                    Spacer(Modifier.width(4.dp).height(32.dp).background(colors.muted))
                }
                Box(Modifier.weight(1 - fraction)) { preview() }
            }
        }
    }
}
