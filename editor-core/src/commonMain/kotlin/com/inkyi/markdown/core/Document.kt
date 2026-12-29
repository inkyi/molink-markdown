package com.inkyi.markdown.core

/** 当前会话的源码快照。版本号只跟随正文变动。 */
data class DocumentSnapshot(val documentId: String, val revision: Long, val text: String) {
    fun edit(next: String): DocumentSnapshot =
        if (next == text) this else copy(revision = revision + 1, text = next)
}

/** 源码的 UTF-16 左闭右开范围。 */
data class SourceRange(val start: Int, val endExclusive: Int) {
    init {
        require(start >= 0 && endExclusive >= start)
    }
}
