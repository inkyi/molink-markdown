package com.inkyi.markdown.sample

import androidx.compose.ui.window.*

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Molink Markdown") {
        App()
    }
}
