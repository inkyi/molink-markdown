package com.inkyi.markdown.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.input.*

/** 单次提交使用平台的局部编辑入口，批量命令与组词仍由 Compose 原输入会话处理。 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun ViewportInput(content: @Composable () -> Unit) {
    InterceptPlatformTextInput({ request, next ->
        val local = object : PlatformTextInputMethodRequest by request {
            override val onEditCommand: (List<EditCommand>) -> Unit = { commands ->
                val commit = commands.singleOrNull() as? CommitTextCommand
                if (commit != null && commit.newCursorPosition == 1 && request.state.composition == null) {
                    request.editText { commitText(commit.text, 1) }
                } else {
                    request.onEditCommand(commands)
                }
            }
        }
        next.startInputMethod(local)
    }, content)
}
