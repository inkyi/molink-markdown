# 公共API设计

## 当前可调用接口

- rememberMarkdownEditorState(documentId, initialMarkdown) 按文档标识保留状态，相同标识重复传入初始值不会覆盖输入。
- MarkdownEditor(state, modifier, colors, syntaxHighlighting, readOnly, mode, resourceHost, onMarkdownChange) 接收颜色和只读开关。宿主负责约束可用高度。
- state.markdown 直接读取当前输入，state.selection 提供带方向选区，state.snapshot 返回最近发布的版本。MarkdownColors 分离正文、强调、次要、代码文字与底色。

观察器可能合并同一帧中的多次编辑。初始化与单纯选区变化不发正文事件。卸载时补发未观察到的非组合正文。消费者用 change.documentId 路由，避免闭包捕获当前活动标签页。回调只代表最新正文可用，不能据此宣称已写盘。

## 输入法与草稿

state.composition 暴露当前组合范围，state.markdown 包含正在输入的候选。组合期间暂缓正文通知。候选原样确认时等待一帧区分输入框卸载。中断时将已观察到的组合草稿保留在原状态对象的 interruptedDraft，重新挂载同一对象不自动发布该草稿。用户后续编辑可继续修改这份正文并发布。宿主需要自行保留原状态对象，进程退出后无法恢复内存草稿。组合开始和卸载若发生在同一帧且观察器尚未运行，无法保证识别所有中断。

## 文档会话和配置

可选的 `DocumentSession.load(id, store)` 在 UI 协程内调用。宿主实现 `MarkdownStore`，在自己的 IO 调度器读取原文和版本，写入时原子比较旧版本并返回新版本。冲突返回 null，其他存储错误抛出异常。编辑器不打开数据库。

- 使用 `session.editor` 渲染并读取 `dirty` 和 `busy`。每次刷新后从会话重新取状态，不缓存旧 editor。
- `save()` 读取输入框当前原文。写入时允许继续输入，若期间又有修改则返回 false，保留新输入和已落盘版本。宿主应重试或提示冲突。取消请求时若底层已经写入，可能需要重新核对版本。
- `refresh()` 仅在读前和读后均无修改时替换编辑器并清空撤销历史。组合、未确认的中断候选和表格草稿都会阻止保存、刷新和关闭。用户同意保留候选后调用 `acceptInterruptedDraft()`。
- 切换文档时先完成新文档加载，并等待旧会话 `close()` 返回 true 再切换。失败或异常时保留旧窗口。已关闭和已替换的编辑器拒绝事务。浏览器退出和进程崩溃无法等待关闭，应在前台持续保存。
- [文件示例](../sample/desktopApp/src/main/kotlin/com/inkyi/markdown/sample/FileStore.kt)使用 UTF-8、同目录临时文件、原子替换与协作式文件锁，以文件存在状态和原文共同标记版本。加载时不存在的文件若被外部创建为空文件，或已有空文件被删除，保存均会报告冲突。只管理一个文件。忽略该锁的外部程序仍可能在比较与替换之间写入。示例没有跨进程草稿日志、崩溃恢复或断电持久性保证。

用 `ProvideMarkdownTheme(MarkdownTheme.Dark)` 调整主题，用 `ProvideMarkdownLanguage(MarkdownLanguage.English)` 切换内置编辑界面。两者应同时包裹工具栏和编辑器。切换语言不翻译原文、现有表头和宿主提供的命令。新建空表使用界面语言。

`CompositionLocalProvider(LocalMarkdownOptions provides options)` 支持智能续行、补全开关、隐藏按钮、追加工具和斜杠命令。自定义工具返回基于当前原文的编辑事务，共享撤销重做。隐藏按钮不禁止快捷键，禁止写入时应对编辑器与工具栏同时传入 readOnly。资源仍由 MarkdownResourceHost 处理，VersionedResourceHost 可返回可观察版本号以刷新同 URI 的缓存图片。

## 第三轮命令

调用 state.execute(MarkdownCommand.BOLD) 等命令，或从 state.context() 创建有方向选区和原文坐标的 EditTransaction，交给 state.applyTransaction。state.undo() 和 state.redo() 返回是否执行成功。每个编辑器状态绑定一个活动输入框，不要在不同读写模式的视图间复用。

输入层检查光标位置是否恰好新增一个换行。支持普通列表、带编号列表、任务列表、嵌套引用和缩进。已完成任务续行为未完成。空列表项删除当前标记，引用中的空列表保留引用层级。围栏内只保留缩进。替换选区和多行粘贴走原生输入。单独粘贴一个换行与回车使用同一规则。

## 第四轮视图和查找

MarkdownViewer 独立接受正文、布局、颜色与可选资源宿主。MarkdownEditor 的 READING 和 SPLIT 使用相同阅读组件。资源导入、加载和打开见 [资源接口](07-插件与扩展机制.md)。

state.search.open(replace = true) 打开替换面板。query、replacement、matchCase 控制字面量非重叠匹配，next(backward)、replaceCurrent()、replaceAll()、close() 提供导航与替换。未选中匹配时显示 0/总数。仅前 1000 项绘制背景，全部结果仍可定位和替换。全部替换按原文一次生成新文本，不会递归替换新增内容。搜索范围包含 Markdown 标记和链接地址，查找期间显示源码。阅读视图通过 Sample 的查找按钮进入只读源码搜索。

工具栏通过 `LocalMarkdownToolbarGroups` 接收宿主分组，支持自绘按钮、菜单、Compose 控件和挂起回调。见[自定义工具栏](07-插件与扩展机制.md#自定义工具栏)。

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

其他语言可以按 MarkdownToolbarText 枚举键从宿主词条表查值，缺少翻译时返回 key.chinese 或 key.english。该映射覆盖主工具栏的操作说明、资源菜单文案和剪贴板状态。示例顶栏、表格编辑面板、查找框及代码块内的独立按钮仍由各自组件管理。

## 工具栏资源插入（未发布）

[运行图片与附件案例，或接入自己的上传服务](07-插件与扩展机制.md)。

用 `LocalMarkdownResourceOptions` 在工具栏外提供可选导入器。未配置时隐藏入口，单项直接触发，两项显示菜单。`MarkdownOptions.hiddenTools` 可隐藏 Insert、InsertImage 或 InsertAttachment。文案沿用 LocalMarkdownToolbarLabels。独立配置保留了 MarkdownOptions 的构造与 copy 签名。

```kotlin
@Composable
fun DocumentTools(
    state: MarkdownEditorState,
    pickImages: suspend () -> List<MarkdownResource>,
    pickFiles: suspend () -> List<MarkdownResource>,
    report: (ImportResult) -> Unit,
) {
    val resources = MarkdownResourceOptions(
        imageImporter = MarkdownResourceImporter { pickImages() },
        attachmentImporter = MarkdownResourceImporter { pickFiles() },
        onImportResult = report,
    )
    CompositionLocalProvider(LocalMarkdownResourceOptions provides resources) {
        MarkdownToolbar(state)
    }
}
```

宿主负责文件选择、权限、大小限制和持久化。图片返回 MarkdownResource("图", "images/a.png", true)，附件返回 MarkdownResource("报告", "files/report.pdf")。资源按返回顺序插入，整批可一次撤销。取消时返回空列表，异常映射为 FAILED，协程取消继续传播。选区或文档变化可能返回 STALE，组件不删除已经保存的文件。宿主通过 MarkdownResourceHost 加载和打开引用。对话框状态应跟随工具栏的生命周期。

## 独立宿主接入变更（未发布）

- 保存、关闭和外部刷新前检查 `state.hasUncommittedInput`。它表示尚待确认的输入或表格草稿，不能用它判断已确认的正文是否写盘。观察到候选原样确认时仍需等待一帧。若 `interruptedDraft` 非空，征得用户同意后可调用 `state.acceptInterruptedDraft()`，成功后读取 `state.markdown` 持久化。使用 `DocumentSession` 时调用会话上的同名方法，保留保存期间的互斥保护。
- 表格打开时 `canEdit` 为 false，普通正文事务、撤销、重做及新资源导入均被阻止。在途导入返回时若表格已打开，正文事务返回失效结果，宿主已存储的资源由宿主管理。
- `state.limits.maxReplacementLength` 默认值为 8,388,608 个 UTF-16 单元，仅限制全部替换造成的扩张。超过该长度的已有正文仍可等长替换或缩短。`exceedsReplacementLimit` 为 true 时，全部替换返回 false，原文和撤销记录不变。
- `CompletionQuery.commands()` 默认按 `SlashCommand.id` 匹配。自定义本地化可传入 `present` 映射函数，Compose 自带中英文展示及本地化检索。自定义展示时仍按稳定 ID 和展示标签检索。默认表格模板为空单元格，Compose 按界面语言填充表头。
- 接受中断候选会立即同步快照。若正文发生变化且编辑器已挂载，触发一次正文通知。未挂载时直接读取快照，重新挂载不重放通知。
- `state.limits = EditorLimits(...)` 为单个编辑器配置全部替换长度、粘贴或拖放图片数量、单文件字节和总像素预算。会话刷新保留配置。图片操作按开始时的配置执行。
- 一次性命令直接调用 `continueList`、`completionQuery` 和 `complete`。连续编辑可按文档持有 `MarkdownAnalysisSession`，在同一线程调用其对应方法，结束后释放或调用 `clear()`。无需自行创建围栏缓存。
- 对超出 4096 个 UTF-16 单元且语法归属不明确的格式选区，请提供当前版本的解析快照。缺少快照时拒绝有歧义的操作，避免在输入线程解析超长片段。
- 同一 URI 的图片会变化时，`VersionedResourceHost.version(resource)` 应读取 Compose 可观察状态，例如 `mutableStateOf` 中的版本号。资源更新时递增版本，编辑正文不会轮询普通字段。
- JVM 宿主升级时需重新编译。顶层函数 `rememberMarkdownEditorState` 的 Kotlin 导入路径不变，字节码所在类从 `MarkdownEditorKt` 移至 `MarkdownEditorStateKt`。

## 从 0.1.0-rc.5 升级到第四批源码

对照 11b96e0，三个库的主源码变更集中在事务上下文、延迟工具栏写入、搜索索引、表格输出和 Web 输入坐标。未改动公开声明和默认参数。当前 checkKotlinAbi 基线从第二批开始记录，不能代替历史二进制逐个比对。当前源码尚未发布，现有 rc.5 坐标不会自动获得上述修复。

| 入口 | 默认行为 | 宿主升级检查 |
| --- | --- | --- |
| rememberMarkdownEditorState | 初始正文为空，按 documentId 记忆 | 同 ID 刷新用会话或显式替换状态。初始选区为 0 |
| MarkdownEditor | SOURCE、可编辑、语法高亮开启、主题颜色、无资源宿主、空回调 | 显式选择 LIVE_PREVIEW。按回调中的 documentId 写入，正文通知可合并 |
| MarkdownToolbar / MarkdownViewer | 工具栏默认可写，阅读器默认无资源宿主，两者采用主题颜色 | 只读时同时限制工具栏与编辑器。工具栏卸载后返回的异步操作可能失效 |
| MarkdownOptions / EditorLimits | 智能续行、建议开启，无隐藏或追加工具。替换上限 8388608 个 UTF-16 单元，图片每批 4 张、每张 16 MiB、合计 1600 万像素 | 预算适用范围见[扩展接口](07-插件与扩展机制.md)，宿主仍需约束自行解码的资源 |
| EditContext / EditTransaction | 基于当前正文和有方向的 UTF-16 选区 | 发布同一正文不推进第二次版本。提交失败后重新检查目标与选区，不直接重放旧事务 |
| Web 分段输入 | DOM 仅保留选区、组词和周边文本 | 宿主继续使用完整 Markdown 和全局坐标，不能从浏览器输入节点提取全文 |

在 UI 线程创建并操作状态与会话，宿主自行调度文件、网络等阻塞工作。回调内只做轻量排队，按文档隔离队列。不要把 snapshot.version 当作存储层并发版本。使用 DocumentSession 时由同一会话管理持久化，避免回调再启动独立写入。

- load、refresh 和 save 的存储异常由调用者处理。refresh 失败保留原状态，成功后重新绑定 editor。busy 时重复请求返回 false，不排队。close 成功后重复关闭返回 true，save 和 refresh 返回 false。
- 导入器返回空集合对应 CANCELLED，协程取消继续抛出 CancellationException，其他普通异常对应 FAILED。进入前不可编辑为 BLOCKED，资源无法生成事务为 INVALID，等待中失效或事务被拒绝为 STALE。仅 INSERTED 表示正文插入成功，宿主负责处理已暂存但未引用的资源。
- 保存遇到取消或异常，外部写入可能已完成。保留草稿并重新核对存储版本。禁止把失败解释为可以丢弃或无条件覆盖。

## 第五批增量接口（未发布）

新增可选的 MarkdownSmartPaste 和 LocalMarkdownSmartPaste，保留原构造函数与原生粘贴行为。工具栏默认使用纯文本，配置与宿主图片回调见[扩展机制](07-插件与扩展机制.md)。如在运行中切换配置，应记忆同一个配置实例，避免等待中的粘贴失效。

表格原位编辑沿用 editingTable 和 hasUncommittedInput，等待应用或取消再切换文档。应用通过一个事务提交，未修改时不重新序列化。标题折叠保存在 MarkdownEditorState，独立于原文和历史。只有已解析的独立标题块可折叠，正文变更后清空。详见[操作指南](14-编辑器操作指南.md)。
