# Molink Markdown

[![Maven Central](https://img.shields.io/maven-central/v/com.inkyi.markdown/editor-compose)](https://central.sonatype.com/artifact/com.inkyi.markdown/editor-compose/0.1.0-rc.5)
[![License](https://img.shields.io/github/license/inkyi/molink-markdown)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF)](gradle/libs.versions.toml)
[![Compose Multiplatform](https://img.shields.io/badge/Compose_Multiplatform-1.13.0-4285F4)](gradle/libs.versions.toml)

[English](README.md) · **简体中文** · [安装依赖](#安装依赖) · [快速接入](#快速接入) · [版本记录](https://github.com/inkyi/molink-markdown/releases)

**Molink Markdown** 是面向 Android、桌面和 Web 的 Compose Multiplatform 编辑器。写作时可以即时查看排版效果，随时切回源码，或在双栏中对照阅读。切换视图不会改写原始 Markdown。

编辑器直接用 Compose 渲染，无需 WebView、JCEF 或 iframe。文档保存和图片加载由接入应用负责。

![桌面示例的双栏视图，左侧是 Markdown 源码，右侧是带有任务列表和 Kotlin 代码的预览](docs/images/split.png)

## 编辑功能

- **四种视图** · 支持源码、即时渲染、阅读和双栏。拖动分隔条可调整双栏宽度，容器窄于 600 dp 时自动上下排列。
- **写作工具** · 支持斜杠命令、快捷键、撤销与重做、大纲跳转、查找和替换。可直接编辑 GFM 表格，一次撤销即可还原整次表格修改。
- **代码与图片** · 支持 Kotlin、Java、SQL 和 JSON 基础高亮，可复制代码块，也可拖动调整宿主加载的图片尺寸。
- **长文档** · 编辑器按可见区域分段排版，实测数据和使用限制见[性能基准](benchmarks/README.md)。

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

升级前请核对[宿主契约](docs/06-公共API设计.md)与[正式版验收清单](docs/17-正式版验收.md)。main 在 rc.5 之后的改动尚未发布。[桌面文件示例](sample/desktopApp/src/main/kotlin/com/inkyi/markdown/sample/Main.kt)演示如何处理冲突并等待会话关闭。

**main 未发布功能** · 即时预览支持表格原位编辑，可从大纲折叠章节，也可按需开启工具栏智能粘贴，转换基础 HTML 或 TSV。详见[操作指南](docs/14-编辑器操作指南.md)和[宿主配置](docs/07-插件与扩展机制.md)。

## 支持平台

| 平台 | Gradle 目标 | 示例 |
| --- | --- | --- |
| Android · API 24+ | `android` | [Android](sample/androidApp/) |
| 桌面 · JVM | `jvm` | [Desktop](sample/desktopApp/) |
| Web · WebAssembly | `wasmJs` | [Wasm](sample/webApp/) |
| Web · JavaScript | `js` | [JS](sample/webApp/) |

## 常用快捷键

快捷键在编辑区获得焦点时生效。macOS 使用 ⌘，其他平台使用 Ctrl。部分组合键可能被系统或浏览器占用。

| 快捷键 | 操作 |
| --- | --- |
| Ctrl / ⌘ + `B` · `I` · `E` · `K` | 加粗、斜体、行内代码、链接 |
| Ctrl / ⌘ + `F` · `H` | 查找、替换 |
| Ctrl / ⌘ + Z · Ctrl / ⌘ + Shift + Z | 撤销、重做 |
| Tab · Shift + Tab | 增加缩进、减少缩进 |
| Enter | 延续列表，空列表项按回车退出 |

## 运行示例

准备 JDK 21 和 Android SDK 37.1，配置 `ANDROID_HOME` 或在不纳入版本控制的 `local.properties` 中设置 `sdk.dir`。在仓库根目录使用自带的 Gradle Wrapper 执行以下任一命令，首次构建需要下载依赖。

| 目标 | 命令 |
| --- | --- |
| 桌面应用 | `./gradlew :sample:desktopApp:run` |
| Android 调试 APK | `./gradlew :sample:androidApp:assembleDebug` |
| Web · Wasm | `./gradlew :sample:webApp:wasmJsBrowserDevelopmentRun` |
| Web · JS | `./gradlew :sample:webApp:jsBrowserDevelopmentRun` |

在行首输入 `/task`，按 Enter 确认，写下一条任务。切换到「双栏」，在预览中勾选任务，就能看到左侧源码同步变化。点击 **EN** 可切换英文界面。

默认在内存中编辑。点击工具栏的 **★** 或在行首输入 `/star` 体验自定义命令。桌面端还可以打开一个 UTF-8 文件。

```sh
./gradlew :sample:desktopApp:run --args="--file '$PWD/sample/desktopApp/note.md'"
```

[文件模式](sample/desktopApp/src/main/kotlin/com/inkyi/markdown/sample/FileStore.kt)在停止编辑 800 毫秒后自动保存，也支持手动保存。检测到外部修改时保留窗口和草稿，避免覆盖文件。此模式关闭内存资源导入，体验图片和附件请使用默认模式。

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
