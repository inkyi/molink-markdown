package com.inkyi.markdown.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import com.inkyi.markdown.core.*
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.*

@Composable
fun MarkdownViewer(
    markdown: String,
    modifier: Modifier = Modifier,
    colors: MarkdownColors = MarkdownColors(),
    resourceHost: MarkdownResourceHost? = null,
) {
    val source = remember(markdown) { DocumentSnapshot("preview", 0, markdown) }
    val syntax = rememberSyntax(source, true)
    ReadingPane(source, syntax, colors, resourceHost, modifier)
}

@Composable
internal fun rememberSyntax(source: DocumentSnapshot, enabled: Boolean): MarkdownSyntax? {
    var syntax by remember(source.documentId) { mutableStateOf<MarkdownSyntax?>(null) }
    LaunchedEffect(source, enabled) {
        if (!enabled || source.text.isEmpty()) {
            syntax = null
            return@LaunchedEffect
        }
        delay(if (source.text.length > 65536) 200 else 45)
        val previous = syntax
        syntax = try {
            withContext(Dispatchers.Default) {
                previous?.updateBlock(source) { ensureActive() } ?: parseMarkdown(source) { ensureActive() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            MarkdownSyntax(source, emptyList())
        }
    }
    return syntax.takeIf { enabled }
}

// 语法跨度按源码起点排序，通过二分定位每个可见块的首个跨度。
internal fun MarkdownSyntax.blockSpans(range: SourceRange): List<SyntaxSpan> {
    var low = 0
    var high = spans.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (spans[mid].range.start < range.start) low = mid + 1 else high = mid
    }
    var end = low
    while (end < spans.size && spans[end].range.start < range.endExclusive) end++
    return spans.subList(low, end)
}

private val bullet = Regex("""^([ \t]*)[-*+] """, RegexOption.MULTILINE)

internal fun MarkdownSyntax.readBlock(
    range: SourceRange,
    parts: List<SyntaxSpan>,
    colors: MarkdownColors,
    host: MarkdownResourceHost?,
): AnnotatedString {
    val fence = parts.firstOrNull { it.range == range }?.fenceBody
    val area = fence ?: range
    val imageMarkers = parts.map { span ->
        if (span.resource?.image != true) span else {
            val text = source.text
            val start = span.range.start
            val end = span.range.endExclusive
            val labelEnd = text.lastIndexOf("](", end - 1)
            if (labelEnd <= start + 2) span else span.copy(markers = listOf(
                SourceRange(start, start + 2), SourceRange(labelEnd, end),
            ))
        }
    }
    val folds = FoldMap(imageMarkers, null, null)
    val raw = buildString {
        var at = area.start
        for (marker in folds.hidden) {
            if (marker.start < at || marker.endExclusive > area.endExclusive) continue
            append(source.text, at, marker.start)
            at = marker.endExclusive
        }
        append(source.text, at, area.endExclusive)
    }
    // 等长替换保留行内样式的显示坐标。
    val visible = if (fence != null || parts.firstOrNull()?.kind == SyntaxKind.CODE) raw else {
        bullet.replace(raw) { it.groupValues[1] + "• " }
    }
    return buildAnnotatedString {
        append(visible)
        for (span in parts) {
            val a = (folds.offset(span.range.start) - area.start).coerceIn(0, length)
            val b = (folds.offset(span.range.endExclusive) - area.start).coerceIn(0, length)
            if (b <= a) continue
            if (span.kind == SyntaxKind.TASK) {
                if (a >= 2 && visible[a - 2] == '•') {
                    addStyle(SpanStyle(color = androidx.compose.ui.graphics.Color.Transparent), a - 2, a)
                }
                if (visible[a + 1] != ' ') {
                    val last = visible.indexOf('\n', b).let { if (it < 0) length else it }
                    if (last > b) addStyle(SpanStyle(color = colors.muted), b, last)
                }
            }
            addStyle(span.kind.style(colors), a, b)
            val resource = span.resource
            if (resource != null && host != null) {
                addLink(LinkAnnotation.Clickable(resource.uri) { host.open(resource) }, a, b)
            }
        }
    }
}

@Composable
internal fun ReadingPane(
    source: DocumentSnapshot,
    syntax: MarkdownSyntax?,
    colors: MarkdownColors,
    host: MarkdownResourceHost?,
    modifier: Modifier,
    jump: HeadingJump? = null,
    editor: MarkdownEditorState? = null,
) {
    if (source.text.isEmpty()) return
    if (syntax == null) {
        BasicText("正在排版…", modifier, style = TextStyle(colors.muted))
        return
    }
    val blocks = syntax.blocks.ifEmpty { listOf(SourceRange(0, syntax.source.text.length)) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(jump) {
        if (jump != null && jump.block in blocks.indices) list.requestScrollToItem(jump.block)
    }
    SelectionContainer(modifier) {
        LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(blocks.size) { index ->
                val range = blocks[index]
                syntax.tables[range]?.let {
                    TableView(it, colors)
                    return@items
                }
                val parts = remember(syntax, range) { syntax.blockSpans(range) }
                val code = parts.firstOrNull()?.takeIf { it.fenceBody != null }
                val content = remember(syntax, range, colors, host) { syntax.readBlock(range, parts, colors, host) }
                val panel = if (code != null) Modifier.background(colors.codeBackground, RoundedCornerShape(8.dp)).padding(12.dp)
                    else Modifier
                Column(Modifier.fillMaxWidth().then(panel)) {
                    if (code != null) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.End) {
                            CodeActions(syntax, code, colors, spread = true)
                        }
                        Spacer(Modifier.fillMaxWidth().height(1.dp).background(colors.muted.copy(alpha = 0.2f)))
                    }
                    val bodyStyle = TextStyle(colors.text, 17.sp, lineHeight = 29.sp)
                    if (parts.any { it.kind == SyntaxKind.TASK }) {
                        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                        Box {
                            BasicText(content, style = bodyStyle, onTextLayout = { layout = it })
                            layout?.let { TaskControls(it, syntax, parts, editor, colors) }
                        }
                    } else BasicText(content, style = bodyStyle)
                    if (host != null) {
                        for (part in parts) {
                            val ref = part.resource ?: continue
                            if (ref.image) key(host, ref) { ResourceImage(ref, host, part.widthPercent) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun resourceBitmap(ref: MarkdownResource, host: MarkdownResourceHost): ImageBitmap? {
    val bitmap by produceState<ImageBitmap?>(null, ref, host) {
        value = try {
            host.loadImage(ref)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    return bitmap
}

@Composable
internal fun ResourceImage(ref: MarkdownResource, host: MarkdownResourceHost, percent: Int?) {
    resourceBitmap(ref, host)?.let {
        val width = (percent ?: 100) / 100f
        Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            val frame = Modifier.heightIn(max = (320 * width).dp).fillMaxWidth(width)
            // 明确约束画框高度，图片由 Fit 等比缩放，不能溢出预留行遮挡源码。
            val sized = if (percent == null) frame else frame.height((320 * width).dp)
            Image(it, ref.label, sized.clickable { host.open(ref) })
        }
    }
}
