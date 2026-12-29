# Molink Markdown

**[换会话后继续开发](docs/13-继续开发指南.md)** · 新会话提示词、待验证事项、运行命令和版本发布步骤

独立 Compose Multiplatform Markdown 源码编辑器，当前版本 `0.1.0-rc.1`。示例可编辑中文 Markdown，默认开启即时渲染，可切换源码、无样式和浅深色。正文只在内存中保留，退出、刷新或重建页面会丢失示例改动。

## 快速开始

使用 JDK 21、Android SDK 37.1 和仓库内的 Gradle Wrapper。通过 ANDROID_HOME 或未跟踪的 local.properties 中的 sdk.dir 指向 SDK。首次构建需要下载依赖。无需安装 JCEF 或检出其他工程。

```sh
./gradlew :sample:desktopApp:run
./gradlew :sample:androidApp:assembleDebug
./gradlew :sample:webApp:wasmJsBrowserDevelopmentRun
./gradlew :sample:webApp:jsBrowserDevelopmentRun
```

以上任选一个。桌面生成的离屏预览在 `sample/desktopApp/build/reports/sample.png`。Web 示例内置 Noto Sans SC，字体许可见 [OFL](sample/webApp/src/webMain/resources/OFL.txt)。

## 组件接入

本仓库的共享模块使用 `implementation(project(":editor-compose"))`。独立工程可以通过 Maven 坐标 `com.inkyi.markdown:editor-compose:0.1.0-rc.1` 引入。以下命令把三层组件及各目标产物发布到本仓库的 `build/maven-local`，再通过[独立桌面宿主](examples/host/src/main/kotlin/Main.kt)验证实际文件读写和冲突保护。没有上传公共仓库。

```sh
mkdir -p logs
./gradlew -Dmaven.repo.local="$PWD/build/maven-local" publishToMavenLocal > logs/publish.log 2>&1
./gradlew -p examples/host run --args=--check > logs/host.log 2>&1
./gradlew -p examples/host run
```

最后一条会打开独立窗口，编辑 `examples/host/note.md`。默认示例仍只保存在内存。独立宿主在正文确认后等待 800 毫秒自动保存，正常关闭时再保存。强制结束进程可能丢失尚未写入的输入。详情见[会话和配置](docs/06-公共API设计.md)。

```kotlin
import com.inkyi.markdown.compose.MarkdownEditor
import com.inkyi.markdown.compose.MarkdownEditorMode
import com.inkyi.markdown.compose.rememberMarkdownEditorState

// 在可组合函数内调用
val state = rememberMarkdownEditorState(documentId = "note-1", initialMarkdown = "# 手记")
MarkdownEditor(state = state, mode = MarkdownEditorMode.LIVE_PREVIEW, onMarkdownChange = { change ->
    println(change.revision)
})
```

## 验证

```sh
./gradlew --continue :editor-core:testAndroidHostTest :editor-markdown:testAndroidHostTest :editor-compose:testAndroidHostTest :editor-core:jvmTest :editor-markdown:jvmTest :editor-compose:jvmTest :sample:desktopApp:test :sample:androidApp:assembleDebug :sample:webApp:compileKotlinJs :sample:webApp:compileKotlinWasmJs
./gradlew :sample:webApp:jsBrowserDevelopmentWebpack :sample:webApp:wasmJsBrowserDevelopmentWebpack
```

## 设计与进度

- [项目定位与设计原则](docs/01-项目定位与设计原则.md)
- [整体技术架构](docs/02-整体技术架构.md)
- [文档模型与编辑事务](docs/03-文档模型与编辑事务.md)
- [Markdown解析引擎](docs/04-Markdown解析引擎.md)
- [即时渲染设计](docs/05-即时渲染设计.md)
- [公共API设计](docs/06-公共API设计.md)
- [插件与扩展机制](docs/07-插件与扩展机制.md)
- [跨平台适配](docs/08-跨平台适配.md)
- [性能与测试方案](docs/09-性能与测试方案.md)
- [Molink集成方案](docs/10-Molink集成方案.md)
- [开发计划与进度](docs/11-开发计划与进度.md)
- [技术预研记录](docs/12-技术预研记录.md)

## 工具栏与快捷键

主工具栏的 22 个按钮使用矢量图标，鼠标悬停或键盘聚焦约 500 毫秒显示说明。默认中文，英文和自定义翻译见 [工具栏文案](docs/06-公共API设计.md#主工具栏文案)。

把 `MarkdownToolbar(state)` 放在同一状态的 `MarkdownEditor` 上方即可。工具栏支持横向滚动，提供撤销、重做、H1～H3、行内格式、链接、引用、三种列表及缩进。只读视图建议同时传入 readOnly。工具栏按钮与键盘复用 state.execute，选中文本可直接应用格式，未选中时可在成对标记之间继续输入。

| 按键 | 操作 |
|---|---|
| Ctrl / ⌘ + B、I、E、K | 加粗、斜体、行内代码、插入链接并选中 URL |
| Ctrl / ⌘ + Shift + X、. | 删除线、引用 |
| Ctrl / ⌘ + Shift + 7、8、9 | 有序、无序、任务列表 |
| Ctrl / ⌘ + Alt + 1～6 | 一级到六级标题 |
| Tab、Shift + Tab | 增加、减少缩进 |
| Ctrl / ⌘ + Z、Shift + Z、Y | 撤销、重做、重做 |
| Enter | 续行，空列表项退出 |

快捷键仅在编辑区获得焦点时生效。系统或浏览器可能优先处理快捷键。任务续行会重置勾选，代码围栏内不自动追加列表标记。

## 阅读、双栏与查找

- `MarkdownEditorMode.READING` 显示只读块列表，`SPLIT` 同时展示源码和预览，拖动分隔条调节宽度。小于 600dp 的容器改为上下排列。预览与源码独立滚动。
- 独立阅读可调用 `MarkdownViewer(markdown, modifier, colors, resourceHost)`。图片加载与附件打开由宿主实现，见 [资源接口](docs/07-插件与扩展机制.md)。Sample 使用内存中的示例附件，不连接实际文件系统。
- 编辑区使用 Ctrl / ⌘ + F 查找，Ctrl / ⌘ + H 替换，也可以点击工具栏。Enter、F3 向后查找，配合 Shift 反向查找，Esc 关闭。系统可能保留部分组合键。只读时允许查找，不允许替换。
- 围栏语言支持 Kotlin、Java、SQL 和 JSON 的基础词法着色。非支持语言使用普通等宽样式。
- 未分段的密集文档在光标附近高亮。超长文档按可见页显示样式和控件。参见 [性能实测和限制](benchmarks/README.md)。

## 第五轮操作

- 长文档自动按视口分段排版。正文超过 32768 个 UTF-16 单元时自动分段，支持的控件见第八轮操作。
- 光标放进规则的 GFM 表格，点击「表格」可编辑单元格、追加行列或删除当前行列。在表格外点击会新建表格。点击「应用」一次写回，撤销一次即可还原。表格单元格按单行 Markdown 源码编辑。
- 即时模式下，在编辑区粘贴或拖入图片，缩略图显示在引用所在行下方。示例用内存地址，重启或刷新会失效。正式使用时实现 [MarkdownImageHost](docs/07-插件与扩展机制.md)。
- 点击「大纲」按标题跳转。同名标题按正文位置区分。双栏会同时跳转，阅读模式也有大纲入口。
- 行首输入 `/`，输入英文命令或中文关键词过滤。支持 `/h1`～`/h3`、`/task`、`/list`、`/number`、`/quote`、`/code`、`/table`、`/link`、`/rule`。方向键选择，Enter 或 Tab 确认，Esc 关闭，也可点击。示例在行首或空白后输入 `@`、`[[` 可补全示例名字和笔记名。

## 第六轮操作

- 鼠标可在长文档中跨段正向、反向拖选，靠近边缘自动滚动。释放后可复制、替换或撤销修改。超大选区只在活动端局部排版，其他可见段绘制选中背景。
- 光标移入图片 Markdown，在宽度栏选 25%、50%、75%、100% 或默认。尺寸写在图片标题末尾，例如 `![图](<demo://1> "width=50%")`。按容器宽度和预览高度等比适配，保留原图。其他 Markdown 阅读器可能只把尺寸当成标题文字。
- 表格中点击单元格选择行列。支持上方或下方插行、复制行、上下移动、左侧或右侧插列、左右移动及列对齐。＋号仍在末尾追加，−号删除当前行或列。表头不可删除或下移，至少保留一列。应用后一次撤销恢复整张表。
- 建好两种 Web 开发包后，使用 Node.js 22 和 Chrome 执行 `node sample/webApp/check-editor.mjs`。Chrome 不在 PATH 中时设置 CHROME_BIN。脚本使用临时用户目录，截图位于 sample/webApp/build/reports。

## 第七轮操作

- 在带样式的编辑区点击围栏代码块顶部的语言菜单，选择纯文本、Kotlin、Java、SQL 或 JSON。即时模式会收起非活动围栏的标记。复制按钮只复制代码正文，保留原有缩进和尾部换行。阅读与预览栏也可复制。Web 需要浏览器允许剪贴板写入。
- 在即时模式下左右拖动图片右下角手柄，可在 10% 至 100% 间按整数百分比调整宽度。拖动时预览受当前预留高度限制，释放后更新布局，撤销一次恢复。图片须由宿主成功加载。
- 点击即时模式或双栏预览中的任务框，直接切换完成状态。源码模式保留标记，阅读模式和只读视图禁用勾选。
- 交互控件依赖解析与布局。无样式、查找期间及输入法组词中不会提供全部交互。工具栏支持悬停提示和焦点反馈，示例底栏显示选区字符数与组词状态。

## 第八轮操作

- 长文档即时模式可直接勾选任务、调整图片、选择代码语言和复制代码。跨页围栏只在起始页显示操作栏，复制包含整个代码正文。分段保留行内 Markdown 标记。查找或关闭样式时，活动区使用源码。
- 编辑任务正文时保留未变的复选框、前方已配对的行内格式和其他行的图片占位。输入法组词时暂停剪切、粘贴、勾选及图片调整。待解析版本追上正文后恢复相关操作。
- 向左滑动工具栏到末尾，选中文字可复制或剪切原始 Markdown。点击「粘贴纯文本」替换选区或在光标处插入。图片仍走原有的系统粘贴或拖放入口。浏览器可能要求剪贴板权限。
- 窗口宽度不超过 600dp 时工具按钮至少 48dp。左右拖动图片右下角调节尺寸，垂直滑动留给滚动容器。

## 第九轮操作与验证

- 跨多页正向或反向选择时，保留任务框、代码样式和图片预览。复制、删除和替换使用完整源码范围。输入法组词期间优先覆盖组合区。
- 窄屏可横向滑动工具栏，剪贴板反馈以浮层显示。粘贴内容与选区完全相同时，光标移到选区末尾，不增加撤销记录。桌面支持带字符集的纯文本流。
- [长文档基准](benchmarks/README.md)记录测量方法与波动。[Android 输入连接回归](docs/08-跨平台适配.md#第九轮-android-输入连接回归)使用独立测试 APK，覆盖中文组词、取消、混排和分段边界。
