package com.inkyi.markdown.sample

import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.ComposeViewport
import com.inkyi.markdown.sample.resources.*
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.preloadFont

@OptIn(ExperimentalComposeUiApi::class, ExperimentalResourceApi::class)
fun main() {
    ComposeViewport {
        val font by preloadFont(Res.font.NotoSansSC)
        val resolver = LocalFontFamilyResolver.current
        var ready by remember { mutableStateOf(false) }
        LaunchedEffect(font, resolver) {
            val face = font ?: return@LaunchedEffect
            resolver.preload(FontFamily(face))
            ready = true
        }
        if (ready) App()
    }
}
