# Molink集成方案

## 未来接入，不在首轮执行

开发期通过 Gradle Composite Build 替换坐标，发布期通过 Maven。业务仓库单独创建 MolinkMarkdownEditor、主题、资源和会话适配器。保留 Note.content、EditorKind.MARKDOWN、备份、Room 和同步格式。

保留 molink-resource:// 与 molink-contact://，资源导入复用宿主队列。NoteEditor 按知识库、文档和会话绑定回调。正文交给 controller.edit，注册 EditorFlushCoordinator 同步收集与异步资源等待。退出处理区分桌面可等待关闭和移动端、浏览器尽力刷新。

## 迁移门槛

先双引擎可选，同一文档仅挂载一个活动会话。切换前确认刷新，失败则保留原编辑器。回归快速切换、历史恢复、同步冲突、MCP 编辑保护、账号切换、导出和保存失败。四端达到可用标准后再分别清理 Vditor、桥接测试、JCEF 模块、构建及打包规则。
