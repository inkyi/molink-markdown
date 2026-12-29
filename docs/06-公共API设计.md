# 公共API设计

## 当前可调用接口

- rememberMarkdownEditorState(documentId, initialMarkdown) 按文档标识保留状态，相同标识重复传入初始值不会覆盖输入。
- MarkdownEditor(state, modifier, colors, syntaxHighlighting, readOnly, onMarkdownChange) 接收颜色和只读开关。宿主负责约束可用高度。
- state.markdown 直接读取当前输入，state.selection 提供带方向选区，state.snapshot 返回最近发布的版本。MarkdownColors 分离正文、强调、次要、代码文字与底色。

观察器可能合并同一帧中的多次编辑。初始化与单纯选区变化不发正文事件。卸载时补发未观察到的正文。消费者用 change.documentId 路由，避免闭包捕获当前活动标签页。回调只代表最新正文可用，不能据此宣称已写盘。

## 拟新增接口

execute、undo、redo、flush、applyExternalUpdate 和 MarkdownViewer 尚未交付。外部更新必须区分同文回显、明确恢复与冲突，不允许用重组参数无条件覆盖编辑状态。
