package com.inkyi.markdown.compose

import androidx.compose.runtime.*
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*

@Immutable
data class MarkdownTheme(
    val colors: MarkdownColors = MarkdownColors(),
    val bodySize: TextUnit = 17.sp,
    val lineHeight: TextUnit = 29.sp,
    val blockSpacing: Dp = 14.dp,
) {
    init {
        require(bodySize.isSp && bodySize.value > 0 && lineHeight.isSp && lineHeight.value >= bodySize.value)
        require(blockSpacing >= 0.dp)
    }
    internal fun body(ink: MarkdownColors) = TextStyle(ink.text, bodySize, lineHeight = lineHeight)

    companion object {
        val Light = MarkdownTheme()
        val Dark = MarkdownTheme(MarkdownColors(
            Color(0xFFE2E9ED), Color(0xFF72D8BD), Color(0xFFABBDCA), Color(0xFFFFB692), Color(0xFF382D2A),
        ))
    }
}

val LocalMarkdownTheme = staticCompositionLocalOf { MarkdownTheme.Light }

@Composable
fun ProvideMarkdownTheme(theme: MarkdownTheme, content: @Composable () -> Unit) {
    val accent = theme.colors.accent
    CompositionLocalProvider(
        LocalMarkdownTheme provides theme,
        LocalTextSelectionColors provides TextSelectionColors(accent, accent.copy(alpha = 0.26f)),
        content = content,
    )
}
