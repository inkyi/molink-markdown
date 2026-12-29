# 公共API设计

## 当前可调用接口

- rememberMarkdownEditorState(documentId, initialMarkdown) 按文档标识保留状态，相同标识重复传入初始值不会覆盖输入。
- MarkdownEditor(state, modifier, colors, syntaxHighlighting, readOnly, mode, resourceHost, onMarkdownChange) 接收颜色和只读开关。宿主负责约束可用高度。
- state.markdown 直接读取当前输入，state.selection 提供带方向选区，state.snapshot 返回最近发布的版本。MarkdownColors 分离正文、强调、次要、代码文字与底色。

观察器可能合并同一帧中的多次编辑。初始化与单纯选区变化不发正文事件。卸载时补发未观察到的非组合正文。消费者用 change.documentId 路由，避免闭包捕获当前活动标签页。回调只代表最新正文可用，不能据此宣称已写盘。

## 输入法与草稿

state.composition 暴露当前组合范围，state.markdown 包含正在输入的候选。组合期间暂缓正文通知。候选原样确认时等待一帧区分输入框卸载。中断时将已观察到的组合草稿保留在原状态对象的 interruptedDraft，重新挂载同一对象不自动发布该草稿。用户后续编辑可继续修改这份正文并发布。宿主需要自行保留原状态对象，进程退出后无法恢复内存草稿。组合开始和卸载若发生在同一帧且观察器尚未运行，无法保证识别所有中断。

## 拟新增接口

flush 和 applyExternalUpdate 尚未交付。外部更新必须区分同文回显、明确恢复与冲突，不允许用重组参数无条件覆盖编辑状态。

## 第三轮命令

调用 state.execute(MarkdownCommand.BOLD) 等命令，或从 state.context() 创建有方向选区和原文坐标的 EditTransaction，交给 state.applyTransaction。state.undo() 和 state.redo() 返回是否执行成功。每个编辑器状态绑定一个活动输入框，不要在不同读写模式的视图间复用。

输入层检查光标位置是否恰好新增一个换行。支持普通列表、带编号列表、任务列表、嵌套引用和缩进。已完成任务续行为未完成。空列表项删除当前标记，引用中的空列表保留引用层级。围栏内只保留缩进。替换选区和多行粘贴走原生输入。单独粘贴一个换行与回车使用同一规则。

## 第四轮视图和查找

MarkdownViewer 独立接受正文、布局、颜色与可选资源宿主。MarkdownEditor 的 READING 和 SPLIT 使用相同阅读组件。资源导入、加载和打开见 [资源接口](07-插件与扩展机制.md)。

state.search.open(replace = true) 打开替换面板。query、replacement、matchCase 控制字面量非重叠匹配，next(backward)、replaceCurrent()、replaceAll()、close() 提供导航与替换。未选中匹配时显示 0/总数。仅前 1000 项绘制背景，全部结果仍可定位和替换。全部替换按原文一次生成新文本，不会递归替换新增内容。搜索范围包含 Markdown 标记和链接地址，查找期间显示源码。阅读视图通过 Sample 的查找按钮进入只读源码搜索。

## 主工具栏文案

MarkdownToolbar 保持原有调用方式。图标与动作独立于语言，说明和无障碍名称共用同一份翻译。默认显示中文。宿主可在 Compose 树中提供英文映射。

```kotlin
import androidx.compose.runtime.CompositionLocalProvider
import com.inkyi.markdown.compose.LocalMarkdownToolbarLabels
import com.inkyi.markdown.compose.MarkdownToolbar

// 在已有的可组合函数中使用编辑器状态
CompositionLocalProvider(LocalMarkdownToolbarLabels provides { key -> key.english }) {
    MarkdownToolbar(state)
}
```

其他语言可以按 MarkdownToolbarText 枚举键从宿主词条表查值，缺少翻译时返回 key.chinese 或 key.english。该映射覆盖主工具栏的 22 条操作说明和 5 条剪贴板状态。示例顶栏、表格编辑面板、查找框及代码块内的独立按钮仍由各自组件管理。
