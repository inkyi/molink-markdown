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
            window.addEventListener("position", reset)
            root.setAttribute("data-ready", "1")
            onDispose { window.removeEventListener("position", reset) }
        }
        MarkdownEditor(state, mode = MarkdownEditorMode.LIVE_PREVIEW) { snapshot ->
            val count = snapshot.text.length - text.length
            check(state.selection.end == at + count)
            if (count == warmup + samples) check(snapshot.text == text.replaceRange(at, at, "字".repeat(count)))
            root.setAttribute("data-count", count.toString())
        }
    }
}
