package com.inkyi.markdown.sample

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import kotlinx.coroutines.awaitCancellation
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.inkyi.markdown.compose.MarkdownEditor
import com.inkyi.markdown.compose.MarkdownEditorMode
import com.inkyi.markdown.compose.MarkdownEditorState

/** 只在测试 APK 中运行。通过系统输入连接发送固定文本，不读取设备剪贴板。 */
@OptIn(ExperimentalComposeUiApi::class)
class EditorInputInstrumentation : Instrumentation() {
    private var isolated = false
    private var images = false

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        isolated = arguments?.getString("isolated") == "true"
        images = arguments?.getString("images") == "true"
        start()
    }

    override fun onStart() {
        var summary = "PASS task and viewport IME"
        val result = runCatching {
            val intent = Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val activity = startActivitySync(intent) as MainActivity
            try {
                if (images) {
                    summary = imageMemory(activity)
                } else {
                    exercise(activity, "- [ ] 记录")
                    exercise(activity, "abc\n".repeat(5000) + "- [ ] 记录" + "\nabc".repeat(5000))
                }
            } finally {
                runOnMainSync { activity.finish() }
            }
        }
        val report = result.exceptionOrNull()?.stackTraceToString() ?: summary
        finish(if (result.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", report) })
    }

    private fun exercise(activity: MainActivity, original: String) {
        val focus = FocusRequester()
        val at = original.indexOf("记录") + 2
        // 输入连接使用显示坐标，长文档先通过源码事务把任务行移入活动窗口。
        val state = if (original.length < 32768) MarkdownEditorState("short", original) else {
            MarkdownEditorState("page", original.removeRange(at - 2, at)).also {
                check(it.applyTransaction(it.context().replace(at - 2, at - 2, "记录")))
            }
        }
        var request: PlatformTextInputMethodRequest? = null
        fun connect() = if (isolated) request?.createInputConnection(EditorInfo())
            else activity.currentFocus?.onCreateInputConnection(EditorInfo())
        main {
            activity.setContent {
                val content: @androidx.compose.runtime.Composable () -> Unit = {
                    MarkdownEditor(state, Modifier.focusRequester(focus), mode = MarkdownEditorMode.LIVE_PREVIEW)
                }
                if (isolated) {
                    // 直接使用编辑器创建的 Android 连接，避免系统键盘同时向另一条连接发命令。
                    InterceptPlatformTextInput({ current, _ ->
                        request = current
                        try { awaitCancellation() } finally { if (request === current) request = null }
                    }, content)
                } else content()
                LaunchedEffect(state) { focus.requestFocus() }
            }
        }
        var connection: InputConnection? = null
        await("输入框未就绪") {
            connection = connect()
            if (state.largeDocument) connection?.getTextBeforeCursor(2, 0)?.toString() == "记录"
            else connection?.getTextAfterCursor(6, 0)?.toString() == original.take(6)
        }
        fun send(action: InputConnection.() -> Boolean) {
            main { check(action(checkNotNull(connection))) }
        }
        if (!state.largeDocument) send { setSelection(at, at) }
        await("无法定位任务行") { state.selection.end == at && state.snapshot.text == original }
        fun expected(value: String) = original.replaceRange(at, at, value)
        for (candidate in listOf("zh", "zhong", "zhongwen")) {
            send { setComposingText(candidate, 1) }
            var observed = ""
            await("组词改变了已发布快照或候选串 $candidate", { observed }) {
                observed = "comp=${state.composition} sel=${state.selection} len=${state.markdown.length} " +
                    "published=${state.snapshot.text.length} edit=${state.canEdit}"
                state.composition != null && state.markdown == expected(candidate) &&
                    state.snapshot.text == original && !state.canEdit
            }
        }
        send { commitText("中文", 1) }
        await("中文未正确上屏") { state.composition == null && state.snapshot.text == expected("中文") }
        send { setComposingText("qu", 1) }
        await("第二次组词失败") { state.composition != null && state.markdown == expected("中文qu") }
        send { setComposingText("", 1) }
        send { finishComposingText() }
        await("取消组词留下了拼音") {
            state.markdown == expected("中文") && state.snapshot.text == state.markdown && state.composition == null
        }
        send { commitText("，🌱", 1) }
        await("混排光标或正文不正确") { state.selection.end == at + 5 && state.snapshot.text == expected("中文，🌱") }
        if (state.largeDocument) {
            // 输入法将光标放在可见文本末尾时，不能选中整个隐藏后缀。
            var end = 0
            main {
                val editor = checkNotNull(connection)
                end = editor.getTextBeforeCursor(4096, 0)!!.length + editor.getTextAfterCursor(4096, 0)!!.length
            }
            send { setSelection(end, end) }
            await("移动到末尾选中了隐藏正文") {
                state.selection.collapsed && state.selection.end in (at + 6)..(at + 512)
            }
            val edge = state.selection.end
            val before = state.markdown
            await("跨段后未建立输入连接") {
                connection = connect()
                connection?.getTextBeforeCursor(4, 0)?.toString() == before.substring(edge - 4, edge)
            }
            send { commitText("甲", 1) }
            await("边界输入破坏了隐藏正文") { state.snapshot.text == before.replaceRange(edge, edge, "甲") }
        }
    }

    private fun main(block: () -> Unit) {
        var failure: Throwable? = null
        runOnMainSync { failure = runCatching(block).exceptionOrNull() }
        failure?.let { throw it }
    }

    private fun await(reason: String, detail: () -> String = { "" }, condition: () -> Boolean) {
        repeat(80) {
            Thread.sleep(50)
            var ready = false
            main { ready = condition() }
            if (ready) return
        }
        error("$reason ${detail()}".trim())
    }
}
