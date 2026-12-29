# Molink Markdown

独立 Compose Multiplatform Markdown 源码编辑器，当前版本 `0.1.0-SNAPSHOT`。示例可编辑中文 Markdown，默认开启即时渲染，可切换源码、无样式和浅深色。正文只在内存中保留，退出、刷新或重建页面会丢失示例改动。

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

本仓库的共享模块使用 `implementation(project(":editor-compose"))`。尚未发布 Maven 包。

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
