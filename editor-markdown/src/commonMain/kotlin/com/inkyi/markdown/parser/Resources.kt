package com.inkyi.markdown.parser

import com.inkyi.markdown.core.EditContext
import com.inkyi.markdown.core.EditTransaction
import org.intellij.markdown.MarkdownElementTypes as M
import org.intellij.markdown.ast.ASTNode

data class MarkdownResource(val label: String, val uri: String, val image: Boolean = false)

/** 宿主完成选择与持久化后，按选择顺序返回正式资源。空列表表示取消。 */
fun interface MarkdownResourceImporter {
    suspend fun importResources(): List<MarkdownResource>
}

fun EditContext.insertResources(items: List<MarkdownResource>): EditTransaction? {
    if (items.isEmpty()) return null
    val content = items.joinToString("\n") { resource ->
        val label = resource.label.replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]")
        (if (resource.image) "!" else "") + "[$label](<${resource.uri}>)"
    }
    if (items.any { item ->
            item.uri.isBlank() || item.label.any { it == '\n' || it == '\r' } ||
                item.uri.any { it <= ' ' || it in "<>\\" } ||
                item.uri.substringBefore(':').lowercase() in listOf("javascript", "data", "blob", "file")
        }
    ) return null
    return replace(selection.start, selection.end, content)
}

internal fun ASTNode.resource(text: String): MarkdownResource? {
    val link = if (type == M.IMAGE) children.firstOrNull { it.type == M.INLINE_LINK } ?: return null else this
    val label = link.children.firstOrNull { it.type == M.LINK_TEXT } ?: return null
    val target = link.children.firstOrNull { it.type == M.LINK_DESTINATION || it.type == M.AUTOLINK } ?: return null
    val uri = text.substring(target.startOffset, target.endOffset).removeSurrounding("<", ">")
    if (uri.isBlank()) return null
    val name = text.substring(label.startOffset, label.endOffset).removeSurrounding("[", "]")
        .replace("\\[", "[").replace("\\]", "]").replace("\\\\", "\\")
    return MarkdownResource(name, uri, type == M.IMAGE)
}
