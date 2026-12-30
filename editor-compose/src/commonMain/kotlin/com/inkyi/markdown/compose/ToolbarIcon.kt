package com.inkyi.markdown.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.inkyi.markdown.parser.MarkdownCommand

// 统一使用 24 × 24 的矢量路径，不依赖宿主字体或图标包。
internal enum class ToolbarIcon(
    val label: MarkdownToolbarText,
    val path: String,
    val command: MarkdownCommand? = null,
) {
    Undo(MarkdownToolbarText.Undo, "M9 5L3 10L9 15M4 10H14C19 10 21 13 21 19"),
    Redo(MarkdownToolbarText.Redo, "M15 5L21 10L15 15M20 10H10C5 10 3 13 3 19"),
    Find(MarkdownToolbarText.Find, "M17 10C17 19.33 3 19.33 3 10C3 0.67 17 0.67 17 10ZM15 15L21 21"),
    Table(MarkdownToolbarText.Table, "M5 4H19Q21 4 21 6V18Q21 20 19 20H5Q3 20 3 18V6Q3 4 5 4ZM3 9H21M3 14.5H21M10 9V20"),
    Insert(MarkdownToolbarText.Insert, "M21.5 12A9.5 9.5 0 1 1 2.5 12A9.5 9.5 0 1 1 21.5 12ZM7.5 12H16.5M12 7.5V16.5"),
    InsertImage(MarkdownToolbarText.InsertImage, "M5 3H19Q21 3 21 5V19Q21 21 19 21H5Q3 21 3 19V5Q3 3 5 3ZM3 17L8 12L11 15L16 10L21 15M9.5 8A1.5 1.5 0 1 1 6.5 8A1.5 1.5 0 1 1 9.5 8Z"),
    InsertAttachment(MarkdownToolbarText.InsertAttachment, "M18 7V15.5C18 23.5 6 23.5 6 15.5V6.5C6 0.5 15 0.5 15 6.5V15.5C15 19.5 9 19.5 9 15.5V7"),
    Outline(MarkdownToolbarText.Outline, "M4 5H20M5 10V19H9M5 12H9M13 12H20M13 19H20"),

    Heading1(MarkdownToolbarText.Heading1, "M3 5V19M12 5V19M3 12H12M16 13L19 11V19", MarkdownCommand.H1),
    Heading2(MarkdownToolbarText.Heading2, "M3 5V19M12 5V19M3 12H12M16 13C16 10 21 10 21 13C21 15 17 17 16 19H21", MarkdownCommand.H2),
    Heading3(MarkdownToolbarText.Heading3, "M3 5V19M12 5V19M3 12H12M16 11H21L18 14C22 14 22 20 16 19", MarkdownCommand.H3),
    Bold(MarkdownToolbarText.Bold, "M7 4.5H13C19 4.5 19 11.5 13 11.5H7ZM7 11.5H14C20 11.5 20 19.5 14 19.5H7Z", MarkdownCommand.BOLD),
    Italic(MarkdownToolbarText.Italic, "M10 5H19M5 19H14M15 5L9 19", MarkdownCommand.ITALIC),
    Strike(MarkdownToolbarText.Strike, "M17.5 7C16 3 7.5 3 7 7.5Q6.8 9 9 10M3 12H21M15 12C23 16 12 24 6 17", MarkdownCommand.STRIKE),
    Code(MarkdownToolbarText.Code, "M7 7L2 12L7 17M17 7L22 12L17 17M14 4L10 20", MarkdownCommand.CODE),
    Link(MarkdownToolbarText.Link, "M10 7L12 5C17 0 24 7 19 12L17 14M14 17L12 19C7 24 0 17 5 12L7 10M8 16L16 8", MarkdownCommand.LINK),
    Quote(MarkdownToolbarText.Quote, "M4 5V19M9 7H21M9 12H18M9 17H21", MarkdownCommand.QUOTE),
    Bullet(MarkdownToolbarText.Bullet, "M4 5H5M4 12H5M4 19H5M10 5H21M10 12H21M10 19H21", MarkdownCommand.BULLET),
    Number(MarkdownToolbarText.Number, "M3 5L5 4V10M3 10H7M3 15C3 12.5 7 12.5 7 15Q7 16.5 3 20H7M11 7H21M11 17H21", MarkdownCommand.NUMBER),
    Task(MarkdownToolbarText.Task, "M19 12V18Q19 20 17 20H6Q4 20 4 18V7Q4 5 6 5H14M8 11L12 15L21 5", MarkdownCommand.TASK),
    Outdent(MarkdownToolbarText.Outdent, "M3 5H21M3 19H21M12 10H21M12 14H21M7 9L4 12L7 15", MarkdownCommand.OUTDENT),
    Indent(MarkdownToolbarText.Indent, "M3 5H21M3 19H21M12 10H21M12 14H21M4 9L7 12L4 15", MarkdownCommand.INDENT),

    Copy(MarkdownToolbarText.Copy, "M9 8H19Q21 8 21 10V19Q21 21 19 21H9Q7 21 7 19V10Q7 8 9 8ZM3 16V5Q3 3 5 3H16"),
    Cut(MarkdownToolbarText.Cut, "M9 6C9 10 3 10 3 6C3 2 9 2 9 6ZM9 18C9 22 3 22 3 18C3 14 9 14 9 18ZM8 8L20 20M8 16L20 4"),
    Paste(MarkdownToolbarText.Paste, "M9 4H15V7H9ZM8 5H6Q4 5 4 7V19Q4 21 6 21H18Q20 21 20 19V7Q20 5 18 5H16M8 12H16M8 16H14"),
}

@Composable
internal fun ToolbarGlyph(icon: ToolbarIcon, tint: Color) {
    val path = remember(icon) { PathParser().parsePathString(icon.path).toPath() }
    Canvas(Modifier.size(20.dp)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            val weight = if (icon == ToolbarIcon.Bold) 2.8f else 1.9f
            drawPath(path, tint, style = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
