package com.inkyi.markdown.compose

import androidx.compose.runtime.staticCompositionLocalOf
import com.inkyi.markdown.core.EditContext
import com.inkyi.markdown.core.EditTransaction
import com.inkyi.markdown.parser.CompletionItem

/** 作用于单个编辑器。图片预算用于剪贴板和拖放，工具栏文件选择由宿主控制。 */
data class EditorLimits(
    val maxReplacementLength: Int = 8 * 1024 * 1024,
    val maxImagesPerBatch: Int = 4,
    val maxImageBytes: Int = 16 * 1024 * 1024,
    val maxTotalPixels: Long = 16_000_000L,
) {
    init {
        require(maxReplacementLength >= 0)
        require(maxImagesPerBatch > 0 && maxImageBytes > 0 && maxTotalPixels > 0)
    }
}

/** 隐藏按钮只影响展示，禁止写入应使用 readOnly。 */
data class MarkdownOptions(
    val smartLists: Boolean = true,
    val suggestions: Boolean = true,
    val hiddenTools: Set<MarkdownToolbarText> = emptySet(),
    val extraTools: List<MarkdownTool> = emptyList(),
    val slashCommands: List<CompletionItem> = emptyList(),
)

data class MarkdownTool(
    val symbol: String,
    val description: String,
    val transaction: EditContext.() -> EditTransaction?,
)

val LocalMarkdownOptions = staticCompositionLocalOf { MarkdownOptions() }
