# Molink Markdown

[English](README.md) · **简体中文**

为 **Compose Multiplatform** 应用提供的 Markdown 编辑器。Android、桌面端（JVM）和 Web（Wasm 或 JS）共用一套 Kotlin 组件，直接用 Compose 渲染，无需 WebView、JCEF 或 iframe。

写作时可以直接看到排版效果，也可以随时切回源码，或在双栏中对照阅读。切换视图不会改写原始 Markdown，文档和图片的存储方式由接入应用决定。

![桌面示例的双栏视图，左侧是 Markdown 源码，右侧是带有任务列表和 Kotlin 代码的预览](docs/images/split.png)

## 快速体验

准备 JDK 21 和 Android SDK 37.1，配置 `ANDROID_HOME` 或在不纳入版本控制的 `local.properties` 中设置 `sdk.dir`。在仓库根目录使用自带的 Gradle Wrapper 执行以下任一命令，首次构建需要下载依赖。

| 目标 | 命令 |
| --- | --- |
| 桌面应用 | `./gradlew :sample:desktopApp:run` |
| Android 调试 APK | `./gradlew :sample:androidApp:assembleDebug` |
| Web · Wasm | `./gradlew :sample:webApp:wasmJsBrowserDevelopmentRun` |
| Web · JS | `./gradlew :sample:webApp:jsBrowserDevelopmentRun` |

在行首输入 `/task`，按 Enter 确认，写下一条任务。切换到「双栏」，在预览中勾选任务，就能看到左侧源码同步变化。点击 **EN** 可切换英文界面。

> 示例只在内存中保存编辑内容和附件，关闭或刷新后会丢失。要体验文件读写和自动保存，请运行[独立桌面示例](#独立桌面示例)。

## 编辑功能

- **四种视图** · 支持源码、即时渲染、阅读和双栏。拖动分隔条可调整双栏宽度，容器窄于 600 dp 时自动上下排列。
- **写作工具** · 支持斜杠命令、快捷键、撤销与重做、大纲跳转、查找和替换。可直接编辑 GFM 表格，一次撤销即可还原整次表格修改。
- **代码与图片** · 支持 Kotlin、Java、SQL 和 JSON 基础高亮，可复制代码块，也可拖动调整宿主加载的图片尺寸。
- **长文档** · 编辑器按可见区域分段排版，实测数据和使用限制见[性能基准](benchmarks/README.md)。

## 组件接入

在本仓库内，将 `implementation(project(":editor-compose"))` 添加到模块依赖。为编辑器提供有界高度，让工具栏和编辑区共用同一份状态。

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
fun NoteEditor(id: String, initialText: String, onEdit: (String) -> Unit) {
    val state = rememberMarkdownEditorState(id, initialText)
    ProvideMarkdownLanguage(MarkdownLanguage.Chinese) {
        Column(Modifier.fillMaxSize()) {
            MarkdownToolbar(state)
            MarkdownEditor(
                state = state,
                modifier = Modifier.weight(1f),
                mode = MarkdownEditorMode.LIVE_PREVIEW,
                onMarkdownChange = { onEdit(it.text) },
            )
        }
    }
}
```

每篇文档使用稳定的 ID。相同 ID 下重新传入 `initialMarkdown` 不会覆盖当前输入。回调将 Markdown 正文交给应用保存。只需阅读时可直接使用 `MarkdownViewer`。

## 独立桌面示例

当前版本 **0.1.0-rc.1** 为候选版本，尚未发布到 Maven Central。在仓库根目录执行以下命令，将组件发布到 `build/maven-local`，再运行[独立桌面宿主](examples/host/src/main/kotlin/Main.kt)。

```sh
./gradlew -Dmaven.repo.local="$PWD/build/maven-local" publishToMavenLocal
./gradlew -p examples/host run --args=--check
./gradlew -p examples/host run
```

检查命令会验证文件读写和冲突保护。最后一条命令会打开 `examples/host/note.md`。宿主在输入确认后等待 800 毫秒自动保存，正常关闭时再保存一次。强制退出可能丢失尚未写入的内容。

其他项目可参考[宿主仓库配置](examples/host/settings.gradle.kts)，将 Maven 仓库指向生成的目录，再添加 `implementation("com.inkyi.markdown:editor-compose:0.1.0-rc.1")`。

## 文档

- [操作指南与快捷键](docs/14-编辑器操作指南.md) · [公共 API 与会话](docs/06-公共API设计.md) · [图片与扩展接口](docs/07-插件与扩展机制.md)
- [整体架构](docs/02-整体技术架构.md) · [跨平台适配](docs/08-跨平台适配.md) · [开发进度](docs/11-开发计划与进度.md) · [继续开发指南](docs/13-继续开发指南.md)
- [Maven Central 发布指南](docs/15-Maven-Central.md)

<details>
<summary>运行测试并构建示例</summary>

```sh
./gradlew --continue \
  :editor-core:testAndroidHostTest \
  :editor-markdown:testAndroidHostTest \
  :editor-compose:testAndroidHostTest \
  :editor-core:jvmTest \
  :editor-markdown:jvmTest \
  :editor-compose:jvmTest \
  :sample:desktopApp:test \
  :sample:androidApp:assembleDebug \
  :sample:webApp:compileKotlinJs \
  :sample:webApp:compileKotlinWasmJs
./gradlew \
  :sample:webApp:jsBrowserDevelopmentWebpack \
  :sample:webApp:wasmJsBrowserDevelopmentWebpack
```

构建两个 Web 开发包后，使用 Node.js 22 和 Chrome 运行 `node sample/webApp/check-editor.mjs`。若 Chrome 不在 `PATH` 中，请设置 `CHROME_BIN`。

</details>

## 许可证

项目采用 [Apache License 2.0](LICENSE)。Web 示例内置的 Noto Sans SC 字体遵循 [SIL Open Font License 1.1](sample/webApp/src/webMain/resources/OFL.txt)。
