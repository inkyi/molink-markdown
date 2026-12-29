package com.inkyi.markdown.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkyi.markdown.compose.*

private val example = """
    # 林间观察手记

    > 雨停以后，溪水的声音比平时更近。

    ## 清晨 · 山径
    在 **银杏树** 下发现一枚 *浅绿色* 的叶芽。
    用 `macro` 模式拍照，记录 [观察地点](https://example.org)。

    ## 下一次出发
    - [x] 整理 ~~上周~~ 今天的照片
    - [ ] 带上手绘地图和铅笔

    ```kotlin
    val weather = "雨后初晴"
    ```
""".trimIndent()

@Composable
fun App() {
    val state = rememberMarkdownEditorState("field-notes", example)
    var dark by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf(true) }
    var enabled by remember { mutableStateOf(true) }
    val ink = if (dark) MarkdownColors(
        Color(0xFFE2E9ED), Color(0xFF72D8BD), Color(0xFFABBDCA), Color(0xFFFFB692), Color(0xFF382D2A),
    ) else MarkdownColors()
    val paper = if (dark) Color(0xFF172127) else Color(0xFFFFFEFB)
    val rail = if (dark) Color(0xFF101A20) else Color(0xFFF0F4F1)
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Column(Modifier.fillMaxSize().background(rail).safeDrawingPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("M↓", color = Color.White, fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(Color(0xFF006D65), RoundedCornerShape(7.dp)).padding(6.dp))
                Text("  手记.md", Modifier.weight(1f), color = ink.text, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { enabled = !enabled }) {
                    Text(if (enabled) "无样式" else "高亮", color = ink.accent)
                }
                TextButton(onClick = {
                    live = !live
                    enabled = true
                }) {
                    Text(if (live) "源码" else "即时", color = ink.accent)
                }
                TextButton(onClick = { dark = !dark }) { Text(if (dark) "浅色" else "深色", color = ink.accent) }
            }
            Box(Modifier.fillMaxWidth().background(paper), contentAlignment = Alignment.Center) {
                MarkdownToolbar(state, Modifier.widthIn(max = 820.dp).fillMaxWidth().padding(horizontal = 12.dp), ink)
            }
            HorizontalDivider(color = ink.muted.copy(alpha = 0.18f))
            Box(Modifier.fillMaxWidth().weight(1f).background(paper), contentAlignment = Alignment.TopCenter) {
                MarkdownEditor(
                    state, Modifier.widthIn(max = 820.dp).fillMaxSize().padding(20.dp),
                    colors = ink, syntaxHighlighting = enabled,
                    mode = if (live) MarkdownEditorMode.LIVE_PREVIEW else MarkdownEditorMode.SOURCE,
                )
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 9.dp)) {
                Text("示例 · 仅在内存中编辑", Modifier.weight(1f), color = ink.muted, fontSize = 12.sp)
                Text("${state.markdown.count { it == '\n' } + 1} 行   ·   ${if (!enabled) "无样式" else if (live) "即时" else "源码"}", color = ink.muted, fontSize = 12.sp)
            }
        }
    }
}
