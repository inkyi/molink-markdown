# Molink Markdown

[![Maven Central](https://img.shields.io/maven-central/v/com.inkyi.markdown/editor-compose)](https://central.sonatype.com/artifact/com.inkyi.markdown/editor-compose/0.1.0-rc.5)
[![License](https://img.shields.io/github/license/inkyi/molink-markdown)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF)](gradle/libs.versions.toml)
[![Compose Multiplatform](https://img.shields.io/badge/Compose_Multiplatform-1.13.0-4285F4)](gradle/libs.versions.toml)

[English](README.md) · **简体中文** · [编辑功能](#编辑功能) · [安装依赖](#安装依赖) · [快速接入](#快速接入) · [运行示例](#运行示例) · [版本记录](https://github.com/inkyi/molink-markdown/releases)

**Molink Markdown** 是一款面向 Android、桌面和 Web 的 Compose Multiplatform 编辑器。写作时即时查看排版，也可以打开双栏，在预览中勾选任务，同时看到左侧 Markdown 源码更新。

四种视图共用一份 Markdown 原文。编辑器直接用 Compose 渲染，无需 WebView、JCEF 或 iframe。文档保存、图片加载和附件打开由接入应用负责。

![双栏视图，左侧编辑 Markdown，右侧显示任务列表和带语法高亮的 Kotlin 代码](docs/images/split.png)

| 即时预览 · 编辑单元格 | 深色模式 · 折叠章节 |
| --- | --- |
| ![日出图片和观察表，正在编辑时间单元格，下方可选择网格编辑或应用](docs/images/table.png) | ![深色界面中通过标题大纲折叠溪谷章节，顶部已开启智能粘贴](docs/images/outline.png) |

> 截图来自 `main` 分支的[桌面示例](#运行示例)。**表格原位编辑、章节折叠、智能粘贴**尚未发布。下方安装命令使用 Maven Central 上的 `0.1.0-rc.5`。

## 编辑功能

| 模块 | 0.1.0-rc.5 支持的功能 |
| --- | --- |
| 编辑与阅读 | 源码、即时预览、只读、双栏。拖动分隔条调整比例，容器窄于 600 dp 时上下排列 |
| 写作与导航 | 斜杠命令、快捷键、列表续写与缩进、撤销与重做、标题大纲、查找替换 |
| Markdown 排版 | 多级标题、引用、行内样式、链接、嵌套列表、可勾选任务、分隔线 |
| 表格与代码 | 用网格编辑 GFM 表格，整次修改可一步撤销。支持 Kotlin、Java、SQL、JSON 基础高亮和代码复制 |
| 图片与附件 | 通过宿主导入资源、预览图片、拖动调整图片宽度、打开附件 |
| 自定义扩展 | 工具栏按钮和菜单、命令与补全候选、明暗主题、中英文界面 |
| 长文档 | 按可见区域分段排版，长文档中的高亮范围和交互限制见[性能基准](benchmarks/README.md) |

## 支持平台

| 平台 | Gradle 目标 | 示例 |
| --- | --- | --- |
| Android · API 24+ | `android` | [Android](sample/androidApp/) |
| 桌面 · JVM | `jvm` | [Desktop](sample/desktopApp/) |
| Web · WebAssembly | `wasmJs` | [Wasm](sample/webApp/) |
| Web · JavaScript | `js` | [JS](sample/webApp/) |

## 安装依赖

候选版本 [0.1.0-rc.5](https://github.com/inkyi/molink-markdown/releases/tag/v0.1.0-rc.5) 的 [Maven Central 坐标](https://central.sonatype.com/artifact/com.inkyi.markdown/editor-compose/0.1.0-rc.5)。在 Compose Multiplatform 项目的 `settings.gradle.kts` 中启用 `google()` 和 `mavenCentral()`，然后在共享模块的 `build.gradle.kts` 中添加依赖。

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("com.inkyi.markdown:editor-compose:0.1.0-rc.5")
        }
    }
}
```

Gradle 会自动选择对应平台的产物，并引入 `editor-markdown` 和 `editor-core`。

## 快速接入

给编辑器分配有限的高度，让工具栏与编辑区共用同一份状态。工具栏的格式操作会作用于当前选区。

```kotlin
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.inkyi.markdown.compose.MarkdownEditor
import com.inkyi.markdown.compose.MarkdownEditorMode
import com.inkyi.markdown.compose.MarkdownLanguage
import com.inkyi.markdown.compose.MarkdownToolbar
import com.inkyi.markdown.compose.ProvideMarkdownLanguage
import com.inkyi.markdown.compose.rememberMarkdownEditorState

@Composable
fun NoteEditor(id: String, initialText: String, onEdit: (String, String) -> Unit) {
    val state = rememberMarkdownEditorState(id, initialText)
    ProvideMarkdownLanguage(MarkdownLanguage.Chinese) {
        Column(Modifier.fillMaxSize()) {
            MarkdownToolbar(state)
            MarkdownEditor(
                state = state,
                modifier = Modifier.weight(1f),
                mode = MarkdownEditorMode.LIVE_PREVIEW,
                onMarkdownChange = { onEdit(it.documentId, it.text) },
            )
        }
    }
}
```

每篇文档使用稳定的 ID。相同 ID 下重新传入 `initialMarkdown` 不会覆盖当前输入。按回调中的文档 ID 保存原文。多次输入可能合并通知，回调不保证写盘成功。只需阅读时可直接使用 `MarkdownViewer`。

升级前请核对[宿主契约](docs/06-公共API设计.md)与[正式版验收清单](docs/17-正式版验收.md)。[桌面文件示例](sample/desktopApp/src/main/kotlin/com/inkyi/markdown/sample/Main.kt)演示如何处理冲突并等待会话关闭。

## 运行示例

准备 JDK 21 和 Android SDK 37.1，配置 `ANDROID_HOME` 或在不纳入版本控制的 `local.properties` 中设置 `sdk.dir`。在仓库根目录使用自带的 Gradle Wrapper 执行以下任一命令，首次构建需要下载依赖。

| 目标 | 命令 |
| --- | --- |
| 桌面应用 | `./gradlew :sample:desktopApp:run` |
| Android 调试 APK | `./gradlew :sample:androidApp:assembleDebug` |
| Web · Wasm | `./gradlew :sample:webApp:wasmJsBrowserDevelopmentRun` |
| Web · JS | `./gradlew :sample:webApp:jsBrowserDevelopmentRun` |

### 试写《林间观察手记》

默认打开[示例正文](sample/shared/src/commonMain/kotlin/com/inkyi/markdown/sample/SampleMarkdown.kt)，只在内存中编辑。点击 **EN** 可切换界面语言，手记原文保持不变。

| 在手记中试一试 | 操作与结果 |
| --- | --- |
| 任务与代码 | 切到「双栏」，在右侧勾选「带上手绘地图和铅笔」，左侧的 `[ ]` 会变成 `[x]`。向下滚动可对照 Kotlin、Java、SQL 和 JSON 的高亮效果。 |
| 图片与附件 | 在「即时」模式下拖动日出图片右下角，再到「源码」查看宽度。切到「阅读」，打开「观察表.csv」核对天气。 |
| 编辑表格 · 仅 main | 在「即时」模式下点击 `07:15`，修改时间，按 `Tab` 换格。点击「应用」后，撤销一次即可恢复原表。 |
| 折叠与查找 · 仅 main | 打开标题大纲，点击「林下 · 一枚叶芽」左侧的三角形。查找「扇形」并跳到匹配项，章节会自动展开。 |
| 智能粘贴 · 仅 main | 开启顶部的「智能粘贴」，从电子表格复制两行两列，用**工具栏的粘贴按钮**插入 GFM 表格。也可试试带粗体的网页段落。系统粘贴快捷键不受影响。 |

在文末的空行输入 `/task` 创建任务，输入 `/star` 插入 ★，或用 `@` 和 `[[` 试试示例提供的人名与笔记补全。详见[操作指南](docs/14-编辑器操作指南.md)。

### 打开本地文件

桌面端可以直接编辑 UTF-8 文件。请将命令中的路径换成自己的文件。

```sh
./gradlew :sample:desktopApp:run --args="--file '$PWD/sample/desktopApp/note.md'"
```

[文件模式](sample/desktopApp/src/main/kotlin/com/inkyi/markdown/sample/FileStore.kt)在停止编辑 800 毫秒后自动保存，也支持手动保存。检测到外部修改时保留窗口和草稿，避免覆盖文件。此模式关闭内存资源导入，体验图片和附件请使用默认模式。

## 常用快捷键

快捷键在编辑区获得焦点时生效。macOS 使用 ⌘，其他平台使用 Ctrl。部分组合键可能被系统或浏览器占用。

| 快捷键 | 操作 |
| --- | --- |
| Ctrl / ⌘ + `B` · `I` · `E` · `K` | 加粗、斜体、行内代码、链接 |
| Ctrl / ⌘ + `F` · `H` | 查找、替换 |
| Ctrl / ⌘ + Z · Ctrl / ⌘ + Shift + Z | 撤销、重做 |
| Tab · Shift + Tab | 增加缩进、减少缩进 |
| Enter | 延续列表，空列表项按回车退出 |

## 自定义扩展

### 自定义工具栏

运行桌面或 Web 示例，在大纲按钮右侧打开 **待办 ▾**，选择 **引用**，再点击左侧带加号的列表图标，在选区起点插入 `> `。选择英文小写文字后点击 **Aa** 可转换为大写，支持撤销。窄屏可横向滚动工具栏。

[SampleToolbar.kt](sample/shared/src/commonMain/kotlin/com/inkyi/markdown/sample/SampleToolbar.kt) 演示自绘图标、带选中状态的菜单和按选区显示的 Compose 控件。[工具栏扩展指南](docs/07-插件与扩展机制.md#自定义工具栏) 介绍分组位置、异步操作和冲突处理。

### 插入图片和附件

在仓库根目录运行 `./gradlew :sample:desktopApp:run`。

1. 切换到「源码」，将光标放在空行。
2. 点击工具栏的圆圈加号，选择「插入图片」。另起一行，选择「插入附件」。
3. 切换到「阅读」查看山间日出，点击「观察表.csv」预览表格内容。

示例使用内置数据，不会上传文件。[SampleResources.kt](sample/shared/src/commonMain/kotlin/com/inkyi/markdown/sample/SampleResources.kt) 实现图片加载和附件预览，[App.kt](sample/shared/src/commonMain/kotlin/com/inkyi/markdown/sample/App.kt) 展示工具栏和编辑器如何共用宿主。接入自己的文件选择器和上传服务请看[图片与附件接入指南](docs/07-插件与扩展机制.md)。

## 详细文档

- [操作指南与快捷键](docs/14-编辑器操作指南.md) · [公共 API 与会话](docs/06-公共API设计.md) · [图片与扩展接口](docs/07-插件与扩展机制.md)
- [整体架构](docs/02-整体技术架构.md) · [跨平台适配](docs/08-跨平台适配.md) · [性能基准](benchmarks/README.md)

## 参与贡献

欢迎[提交问题](https://github.com/inkyi/molink-markdown/issues)。请附上组件版本、目标平台、最小 Markdown 示例和复现步骤。提交修复时，请补充回归测试并说明已验证的平台。

[开发与测试](docs/13-继续开发指南.md) · [开发计划](docs/11-开发计划与进度.md) · [发布指南](docs/15-Maven-Central.md)

## 许可证

项目采用 [Apache License 2.0](LICENSE)。Web 示例内置的 Noto Sans SC 字体遵循 [SIL Open Font License 1.1](sample/webApp/src/webMain/resources/OFL.txt)。
