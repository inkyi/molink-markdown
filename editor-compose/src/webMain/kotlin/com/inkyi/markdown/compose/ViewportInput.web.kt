package com.inkyi.markdown.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.EditCommand
import androidx.compose.ui.text.input.SetComposingRegionCommand
import androidx.compose.ui.text.input.SetSelectionCommand
import androidx.compose.ui.text.input.TextFieldValue

/** 每个原生输入会话独占窗口。Compose 仍持有全文，浏览器只同步选区、组词和两侧上下文。 */
internal class WebInputWindow {
    private var origin = 0

    fun project(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val selection = value.selection
        val composition = value.composition
        val left = minOf(selection.min, composition?.min ?: selection.min)
        val right = maxOf(selection.max, composition?.max ?: selection.max)
        // 组词时浏览器暂不接受文本更新，沿用其当前起点。连续输入时按块移动，避免逐字重定位。
        val context = 4096
        val start = if (composition != null) minOf(origin, left) else (left / context - 1).coerceAtLeast(0) * context
        origin = if (text.splitPair(start)) start - 1 else start
        val limit = right + minOf(context, text.length - right)
        val end = if (text.splitPair(limit)) limit + 1 else limit
        if (origin == 0 && end == text.length) return value
        fun relative(range: TextRange) = TextRange(range.start - origin, range.end - origin)
        return TextFieldValue(text.substring(origin, end), relative(selection), composition?.let(::relative))
    }

    // beforeinput 的目标范围和 selectionchange 使用 DOM 局部坐标，其他命令保持原样。
    fun restore(commands: List<EditCommand>): List<EditCommand> = if (origin == 0) commands else commands.map {
        when (it) {
            is SetSelectionCommand -> SetSelectionCommand(it.start + origin, it.end + origin)
            is SetComposingRegionCommand -> SetComposingRegionCommand(it.start + origin, it.end + origin)
            else -> it
        }
    }

    private fun String.splitPair(at: Int) = at in 1 until length &&
        ((this[at - 1].isHighSurrogate() && this[at].isLowSurrogate()) || (this[at - 1] == '\r' && this[at] == '\n'))
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun ViewportInput(content: @Composable () -> Unit) {
    InterceptPlatformTextInput({ request, next ->
        val window = WebInputWindow()
        val local = object : PlatformTextInputMethodRequest by request {
            override val value = { window.project(request.value()) }
            override val onEditCommand: (List<EditCommand>) -> Unit = { request.onEditCommand(window.restore(it)) }
        }
        next.startInputMethod(local)
    }, content)
}
