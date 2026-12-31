package com.inkyi.markdown.sample

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.inkyi.markdown.compose.*
import kotlinx.coroutines.delay

/** 仅供专用测试窗口使用。不会记录输入的正文或自动发送按键。 */
fun main() {
    val state = MarkdownEditorState("ime-test", "")
    var cancelled = false
    var composing = false
    var published = 0
    var passed = false
    application {
        Window(onCloseRequest = ::exitApplication, title = "Molink IME · qu Esc / zhongwen Space",
            state = rememberWindowState(width = 600.dp, height = 260.dp)) {
            MarkdownEditor(state, Modifier.fillMaxSize(), mode = MarkdownEditorMode.LIVE_PREVIEW) {
                published++
                check(cancelled && it.text == "中文" && published == 1)
            }
            val focus = LocalFocusManager.current
            LaunchedEffect(Unit) {
                delay(900)
                focus.moveFocus(FocusDirection.Next)
                println("IME READY pid=" + ProcessHandle.current().pid())
                repeat(600) {
                    delay(50)
                    if (state.composition != null && !composing) {
                        composing = true
                        println("IME COMPOSING")
                    }
                    if (composing && state.composition == null && state.markdown.isEmpty()) {
                        check(published == 0)
                        composing = false
                        cancelled = true
                        println("IME CANCELLED")
                    }
                    if (cancelled && composing && state.composition == null && state.markdown == "中文" && published == 1) {
                        delay(500)
                        check(state.markdown == "中文" && state.selection.end == 2 && published == 1)
                        passed = true
                        println("IME PASS")
                        exitApplication()
                        return@LaunchedEffect
                    }
                }
                exitApplication()
            }
        }
    }
    check(passed) { "系统拼音确认或取消未通过" }
}
