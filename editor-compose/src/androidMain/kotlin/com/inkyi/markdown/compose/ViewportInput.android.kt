package com.inkyi.markdown.compose

import androidx.compose.runtime.Composable

@Composable
internal actual fun ViewportInput(content: @Composable () -> Unit) = content()
