package com.inkyi.markdown.compose

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.input.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.inkyi.markdown.core.DocumentSnapshot
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.*

@Stable
class MarkdownEditorState(documentId: String, initialMarkdown: String) {
    internal val inputState = TextFieldState(initialMarkdown, TextRange.Zero)
    var snapshot by mutableStateOf(DocumentSnapshot(documentId, 0, initialMarkdown))
        private set
    val selection: TextRange get() = inputState.selection
    val markdown: String get() = inputState.text.toString()

    internal fun publish(notify: (DocumentSnapshot) -> Unit) {
        val next = snapshot.edit(markdown)
        if (next === snapshot) return
        snapshot = next
        notify(next)
    }
}

@Composable
fun rememberMarkdownEditorState(documentId: String, initialMarkdown: String = "") =
    remember(documentId) { MarkdownEditorState(documentId, initialMarkdown) }

@Immutable
data class MarkdownColors(
    val text: Color = Color(0xFF222D38),
    val accent: Color = Color(0xFF006D65),
    val muted: Color = Color(0xFF64717F),
    val code: Color = Color(0xFF933C28),
    val codeBackground: Color = Color(0xFFF7EFE8),
)

internal fun TextFieldBuffer.highlight(syntax: MarkdownSyntax, colors: MarkdownColors) {
    if (!asCharSequence().contentEquals(syntax.source.text)) return
    for ((kind, range) in syntax.spans) {
        val style = when (kind) {
            SyntaxKind.TITLE -> SpanStyle(colors.accent, 1.55.em, fontWeight = FontWeight.Bold)
            SyntaxKind.HEADING -> SpanStyle(colors.accent, 1.2.em, fontWeight = FontWeight.Bold)
            SyntaxKind.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
            SyntaxKind.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
            SyntaxKind.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
            SyntaxKind.LINK -> SpanStyle(colors.accent, textDecoration = TextDecoration.Underline)
            SyntaxKind.CODE -> SpanStyle(colors.code, fontFamily = FontFamily.Monospace, background = colors.codeBackground)
            SyntaxKind.QUOTE -> SpanStyle(colors.muted)
        }
        addStyle(style, range.start, range.endExclusive)
    }
}

@Composable
fun MarkdownEditor(
    state: MarkdownEditorState,
    modifier: Modifier = Modifier,
    colors: MarkdownColors = MarkdownColors(),
    syntaxHighlighting: Boolean = true,
    readOnly: Boolean = false,
    onMarkdownChange: (DocumentSnapshot) -> Unit = {},
) {
    key(state) {
        val notify by rememberUpdatedState(onMarkdownChange)
        LaunchedEffect(state) {
            snapshotFlow { state.markdown }.collect { state.publish(notify) }
        }
        DisposableEffect(state) {
            onDispose { state.publish(notify) }
        }
        val source = state.snapshot
        var syntax by remember { mutableStateOf<MarkdownSyntax?>(null) }
        LaunchedEffect(source, syntaxHighlighting) {
            syntax = null
            if (!syntaxHighlighting || source.text.isEmpty()) return@LaunchedEffect
            delay(45)
            val parsed = try {
                withContext(Dispatchers.Default) {
                    parseMarkdown(source) { ensureActive() }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // 高亮解析失败时保留可编辑源码。
                return@LaunchedEffect
            }
            if (source == state.snapshot) syntax = parsed
        }
        val current = syntax?.takeIf { it.source == source && syntaxHighlighting }
        BasicTextField(
            state = state.inputState,
            modifier = modifier,
            readOnly = readOnly,
            textStyle = TextStyle(color = colors.text, fontSize = 17.sp, lineHeight = 29.sp),
            cursorBrush = SolidColor(colors.accent),
            outputTransformation = remember(current, colors) {
                current?.let { OutputTransformation { highlight(it, colors) } }
            },
        )
    }
}
