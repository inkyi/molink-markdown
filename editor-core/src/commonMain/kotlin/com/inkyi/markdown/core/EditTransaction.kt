package com.inkyi.markdown.core

/** 起点和终点保留选区方向，偏移使用 UTF-16。 */
data class EditorSelection(val anchor: Int, val head: Int = anchor) {
    val start get() = minOf(anchor, head)
    val end get() = maxOf(anchor, head)
    val collapsed get() = anchor == head
}

data class TextChange(val start: Int, val end: Int, val replacement: String)

/** session 通过对象身份区分同一文档的不同打开会话。 */
class EditContext(
    val session: Any,
    val document: DocumentSnapshot,
    val selection: EditorSelection,
) {
    val text get() = document.text

    fun replace(start: Int, end: Int, value: String, after: EditorSelection = EditorSelection(start + value.length)) =
        EditTransaction(this, listOf(TextChange(start, end, value)), after)
}

class EditTransaction(
    val base: EditContext,
    changes: List<TextChange>,
    val after: EditorSelection,
) {
    private val ordered = changes.sortedBy { it.start }

    fun forEachDescending(apply: (TextChange) -> Unit) = ordered.asReversed().forEach(apply)

    /** 在独立缓冲区验证完整结果，失败时调用方不能写入部分变更。 */
    fun resolve(current: EditContext): String? {
        if (base.session !== current.session || base.document != current.document ||
            base.selection != current.selection || ordered.isEmpty()
        ) return null
        val source = current.text
        if (!source.valid(current.selection)) return null
        ordered.singleOrNull()?.let { change ->
            if (change.start == 0 && change.end == source.length) {
                return change.replacement.takeIf { it.valid(after) }
            }
        }
        val result = StringBuilder()
        var cursor = 0
        var previous = -1
        for ((start, end, value) in ordered) {
            if (start < cursor || start == previous || end < start || !source.boundary(start) || !source.boundary(end)) {
                return null
            }
            result.append(source, cursor, start).append(value)
            previous = start
            cursor = end
        }
        result.append(source, cursor, source.length)
        return if (result.valid(after)) result.toString() else null
    }

    private fun CharSequence.valid(selection: EditorSelection) = boundary(selection.anchor) && boundary(selection.head)

    private fun CharSequence.boundary(i: Int) = i in 0..length &&
        (i == 0 || i == length || !this[i - 1].isHighSurrogate() || !this[i].isLowSurrogate())
}
