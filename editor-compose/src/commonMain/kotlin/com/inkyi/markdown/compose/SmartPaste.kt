package com.inkyi.markdown.compose

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.Clipboard
import com.inkyi.markdown.parser.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 仅用于工具栏粘贴。图片源为不可信输入，宿主决定是否导入并返回稳定引用，返回 null 取消整次粘贴。 */
class MarkdownSmartPaste(val importImage: (suspend (String) -> MarkdownResource?)? = null)

val LocalMarkdownSmartPaste = staticCompositionLocalOf<MarkdownSmartPaste?> { null }

internal data class PasteContent(val text: String?, val html: String?)
internal expect suspend fun Clipboard.readSmart(): PasteContent

internal suspend fun MarkdownEditorState.smartTransfer(
    options: MarkdownSmartPaste,
    read: suspend () -> PasteContent,
    available: () -> Boolean = { true },
): ClipStatus {
    val base = context()
    val generation = mountGeneration
    fun current() = available() && generation == mountGeneration && canEdit && !search.visible &&
        context().let { base.document == it.document && base.selection == it.selection }
    if (!current()) return ClipStatus.BLOCKED
    return transfer(ClipCommand.PASTE, read = {
        val content = read()
        currentCoroutineContext().ensureActive()
        if (!current()) return@transfer null
        val plain = content.text
        val nl = if ("\r\n" in base.text) "\r\n" else "\n"
        val table = plain?.let { tsv(it) }
        when {
            // 表格渲染会裁掉字段两端的空白，遇到这种数据时保留剪贴板原文。
            table != null && table.rows.any { row -> row.any { it.trim() != it } } -> plain
            table != null -> {
                val before = if (base.selection.start > 0 && base.text[base.selection.start - 1] != '\n') nl + nl else ""
                val after = if (base.selection.end < base.text.length && base.text[base.selection.end] !in "\r\n") nl + nl else ""
                before + table.render(nl) + after
            }
            content.html != null -> {
                val parts = htmlParts(content.html, limits.maxImagesPerBatch)
                if (parts == null || (parts.images.isNotEmpty() && options.importImage == null)) plain
                else {
                    val result = StringBuilder()
                    for ((index, image) in parts.images.withIndex()) {
                        if (!current()) return@transfer null
                        val item = options.importImage!!.invoke(image) ?: return@transfer null
                        currentCoroutineContext().ensureActive()
                        require(item.image)
                        result.append(parts.text[index])
                        requireNotNull(base.insertResources(listOf(item))).forEachDescending { result.append(it.replacement) }
                    }
                    result.append(parts.text.last()).toString().trimEnd('\r', '\n').replace("\r\n", "\n").replace("\n", nl).ifEmpty { plain }
                }
            }
            else -> plain
        }
    }, write = {}, valid = ::current)
}

// 大片段直接走原文，避免单次粘贴构建无界的单元格或标签列表。
private const val maxChars = 512 * 1024

private fun tsv(raw: String): MarkdownTable? {
    if (raw.length > maxChars || '\t' !in raw || '\n' !in raw || '"' in raw) return null
    if (raw.count { it == '\n' || it == '\r' } > 10000) return null
    val lines = raw.removeSuffix("\n").removeSuffix("\r").lines()
    if (lines.size !in 2..5000) return null
    val width = lines.first().count { it == '\t' } + 1
    if (width !in 2..128 || width * lines.size > 50000) return null
    val rows = lines.map { line ->
        val cells = line.split('\t')
        if (cells.size != width) return null
        cells
    }
    return MarkdownTable(rows, List(width) { "---" })
}

private class HtmlParts(val text: List<String>, val images: List<String>)
private val attribute = Regex("""([a-zA-Z0-9:_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

private fun imageSource(tag: String): String? {
    var at = 3
    var source: String? = null
    while (at < tag.length) {
        if (at == tag.lastIndex && tag[at] == '/') break
        if (!tag[at].isWhitespace()) return null
        while (at < tag.length && tag[at].isWhitespace()) at++
        if (at == tag.lastIndex && tag[at] == '/') break
        val match = attribute.matchAt(tag, at) ?: return null
        if (match.groupValues[1].equals("src", ignoreCase = true)) {
            if (source != null) return null
            source = decode(match.groupValues[2].ifEmpty { match.groupValues[3] })
        }
        at = match.range.last + 1
    }
    return source?.takeIf { it.isNotBlank() }
}
private val entities = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "#39" to "'")
private val entity = Regex("&([a-zA-Z0-9#]+);")
private fun decode(text: String) = entity.replace(text) { entities[it.groupValues[1]] ?: it.value }

// 只接受成对的简单排版标签。不执行 HTML，不读取外部资源。完整检查后再调用宿主。
private fun htmlParts(html: String, limit: Int): HtmlParts? {
    if (html.length > maxChars) return null
    val fragment = html.substringAfter("<!--StartFragment-->").substringBefore("<!--EndFragment-->")
    val images = mutableListOf<String>()
    val text = mutableListOf<String>()
    val out = StringBuilder()
    val stack = ArrayDeque<String>()
    var at = 0
    while (at < fragment.length) {
        val open = fragment.indexOf('<', at).let { if (it < 0) fragment.length else it }
        out.append(decode(fragment.substring(at, open)))
        if (open == fragment.length) break
        val end = fragment.indexOf('>', open + 1)
        if (end < 0) return null
        val raw = fragment.substring(open + 1, end).trim()
        at = end + 1
        val closing = raw.startsWith('/')
        val element = raw.removePrefix("/")
        val tag = element.takeWhile { it.isLetterOrDigit() }.lowercase()
        if (element.length > tag.length && !element[tag.length].isWhitespace() && element.substring(tag.length) != "/") return null
        if (tag == "br" && !closing) {
            out.append("  \n")
            continue
        }
        if (tag == "img" && !closing) {
            if (images.size >= limit) return null
            images += imageSource(raw) ?: return null
            text += out.toString()
            out.clear()
            continue
        }
        if (closing) {
            if (stack.removeLastOrNull() != tag) return null
        } else {
            if (stack.size >= 64) return null
            stack.addLast(tag)
        }
        when (tag) {
            "html", "body", "span" -> Unit
            "p", "div" -> if (closing) out.append("\n\n")
            "b", "strong" -> out.append("**")
            "i", "em" -> out.append('*')
            "s", "del" -> out.append("~~")
            "h1", "h2", "h3", "h4", "h5", "h6" ->
                out.append(if (closing) "\n\n" else "#".repeat(tag[1].digitToInt()) + " ")
            else -> return null
        }
    }
    if (stack.isNotEmpty()) return null
    text += out.toString()
    return HtmlParts(text, images)
}
