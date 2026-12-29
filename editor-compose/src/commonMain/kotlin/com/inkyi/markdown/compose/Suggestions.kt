package com.inkyi.markdown.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.*

@Composable
internal fun Suggestions(state: MarkdownEditorState, colors: MarkdownColors, provider: CompletionProvider?) {
    val base = remember(state.markdown, state.selection, state.snapshot) { state.context() }
    val query = remember(base) { base.completionQuery() } ?: return
    var dismissed by remember(base) { mutableStateOf(false) }
    if (dismissed) return
    val ui = LocalMarkdownLanguage.current
    val extra = LocalMarkdownOptions.current.slashCommands
    val commands = remember(query, ui, extra) {
        query.copy(query = "").commands().map { item ->
            val name = item.label.substringBefore(' ')
            if (ui == MarkdownLanguage.Chinese) item else item.copy(
                label = when (name) {
                    "h1", "h2", "h3" -> "$name Heading ${name.last()}"
                    "rule" -> "rule Horizontal line"
                    else -> name
                },
                markdown = if (name == "table") ui.newTable().render() else item.markdown,
            )
        }.plus(if (query.trigger == "/") extra else emptyList()).filter { it.label.contains(query.query, ignoreCase = true) }
    }
    val options by produceState(commands, base, provider, ui, extra) {
        value = commands
        if (query.trigger != "/" && provider != null) {
            delay(90)
            val result = try {
                provider.suggest(query).take(30)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            ensureActive()
            value = result
        }
    }
    if (options.isEmpty()) return
    var selected by remember(base, options) { mutableIntStateOf(0) }
    fun accept(item: CompletionItem) {
        if (!state.canEdit) return
        base.complete(item)?.let { state.applyTransaction(it) }
        state.focusEditor()
    }
    val list = rememberLazyListState()
    LaunchedEffect(selected, base) { list.requestScrollToItem(selected) }
    DisposableEffect(base, options) {
        val items = options
        state.completionKey = { key ->
            when (key) {
                Key.DirectionDown, Key.DirectionRight -> selected = (selected + 1) % items.size
                Key.DirectionUp, Key.DirectionLeft -> selected = (selected + items.lastIndex) % items.size
                Key.Enter, Key.NumPadEnter, Key.Tab -> accept(items[selected])
                Key.Escape -> dismissed = true
                else -> Unit
            }
            key in listOf(Key.DirectionDown, Key.DirectionUp, Key.DirectionLeft, Key.DirectionRight,
                Key.Enter, Key.NumPadEnter, Key.Tab, Key.Escape)
        }
        onDispose { state.completionKey = null }
    }
    LazyRow(Modifier.fillMaxWidth(), state = list) {
        items(options.size) { i ->
            val item = options[i]
            Box(if (i == selected) Modifier.background(colors.accent.copy(alpha = 0.14f)) else Modifier) {
                Tool(item.label, item.label, colors, true) { accept(item) }
            }
        }
    }
}
