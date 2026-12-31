package com.inkyi.markdown.sample

import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.ComposeViewport
import com.inkyi.markdown.bench.*
import com.inkyi.markdown.compose.*
import com.inkyi.markdown.core.EditorSelection
import com.inkyi.markdown.sample.resources.*
import kotlinx.browser.document
import kotlinx.browser.window
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.preloadFont
import org.w3c.dom.events.Event

@OptIn(ExperimentalComposeUiApi::class, ExperimentalResourceApi::class)
fun main() {
    val size = window.location.hash.removePrefix("#").toInt()
    require(size in sizes)
    val text = corpus(size)
    val at = text.length / 2
    // 先用同长度占位获得原生焦点，随后在一个事务中恢复标准语料并移到中点。
    val state = MarkdownEditorState("bench", "!" + text.drop(1))
    val root = checkNotNull(document.documentElement)
    ComposeViewport {
        val font by preloadFont(Res.font.NotoSansSC)
        val resolver = LocalFontFamilyResolver.current
        var ready by remember { mutableStateOf(false) }
        LaunchedEffect(font, resolver) {
            resolver.preload(FontFamily(font ?: return@LaunchedEffect))
            ready = true
        }
        if (!ready) return@ComposeViewport
        DisposableEffect(Unit) {
            val reset: (Event) -> Unit = {
                check(state.applyTransaction(state.context().replace(0, 1, "#", EditorSelection(at))))
            }
            // 计时后检查跨区跳转、组词、撤销与重做，不让断言开销进入样本。
            val verify: (Event) -> Unit = {
                val typed = text.replaceRange(at, at, "字".repeat(warmup + samples))
                check(state.markdown == typed)
                check(state.composition == null)
                check(state.applyTransaction(state.context().replace(0, 1, "!", EditorSelection(40959))))
                root.setAttribute("data-jump", "1")
            }
            val history: (Event) -> Unit = {
                val baseline = text.replaceRange(at, at, "字".repeat(warmup + samples)).replaceRange(0, 1, "!")
                val result = baseline.replaceRange(40959, 40959, "中")
                fun stage(name: String) {
                    val info = "$name ${state.selection} ${state.composition} ${state.markdown.length - baseline.length} ${state.markdown.substring(40956, 40970)}"
                    root.setAttribute("data-history", info)
                }
                stage("commit")
                check(state.composition == null && state.markdown == result)
                var steps = 0
                while (state.markdown != baseline && steps < 6) {
                    check(state.undo())
                    stage("undo")
                    steps++
                }
                check(state.markdown == baseline)
                repeat(steps) { check(state.redo()) }
                stage("redo")
                check(state.markdown == result)
                root.setAttribute("data-steps", steps.toString())
                root.setAttribute("data-history", "1")
            }
            val selection: (Event) -> Unit = {
                val range = state.selection
                root.setAttribute("data-all", "${range.min}:${range.max}:${state.markdown.length}")
            }
            window.addEventListener("selectionCheck", selection)
            window.addEventListener("position", reset)
            window.addEventListener("verify", verify)
            window.addEventListener("historyCheck", history)
            root.setAttribute("data-ready", "1")
            onDispose {
                window.removeEventListener("selectionCheck", selection)
                window.removeEventListener("position", reset)
                window.removeEventListener("verify", verify)
                window.removeEventListener("historyCheck", history)
            }
        }
        MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW) { snapshot ->
            val count = snapshot.text.length - text.length
            if (!root.hasAttribute("data-jump")) check(state.selection.end == at + count)
            root.setAttribute("data-count", count.toString())
        }
    }
}
