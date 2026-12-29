# Molink Markdown

**English** · [简体中文](README.zh-CN.md)

A Markdown editor for **Compose Multiplatform**. Embed the same Kotlin component in Android, desktop (JVM), and web (Wasm or JS) apps. It runs entirely in Compose, without a WebView, JCEF, or an iframe.

Write with inline formatting, inspect the source, or compare both side by side. Switching views keeps the original Markdown intact. Your app controls where documents and images are stored.

![Desktop sample showing Markdown source and a rendered preview with tasks and Kotlin code](docs/images/split.png)

## Try the sample

Use JDK 21, Android SDK 37.1, and the included Gradle Wrapper. Set `ANDROID_HOME` or add `sdk.dir` to an untracked `local.properties` file. Run one command from the repository root. The first build downloads dependencies.

| Target | Command |
| --- | --- |
| Desktop | `./gradlew :sample:desktopApp:run` |
| Android debug APK | `./gradlew :sample:androidApp:assembleDebug` |
| Web · Wasm | `./gradlew :sample:webApp:wasmJsBrowserDevelopmentRun` |
| Web · JS | `./gradlew :sample:webApp:jsBrowserDevelopmentRun` |

Select **EN** to switch the sample interface to English. Type `/task` at the start of a line, press Enter, write a task, then switch to split view and check the box in the preview. Watch the Markdown change in the source pane.

> The sample keeps edits and attachments in memory. For file storage and autosave, try the [standalone desktop example](#standalone-desktop-example).

## Editing features

- **Four views** — Edit raw Markdown, preview formatting inline, read a document, or resize a split view. Below 600 dp, the two panes stack vertically.
- **Writing tools** — Use slash commands, keyboard shortcuts, undo and redo, heading navigation, and find and replace. Edit GFM tables and undo a whole table change in one step.
- **Code and images** — Highlight Kotlin, Java, SQL, and JSON, copy code blocks, and resize images loaded by your app.
- **Long documents** — The editor lays out visible sections of large documents. See the [benchmarks and limitations](benchmarks/README.md) for measurements.

## Embed the editor

In this repository, add `implementation(project(":editor-compose"))` to your module’s dependencies. Give the editor a bounded height and share one state between the toolbar and editor.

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
    ProvideMarkdownLanguage(MarkdownLanguage.English) {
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

Use a stable ID for each document. Changing `initialMarkdown` for the same ID leaves the current edit intact. The callback supplies Markdown text for your app to save. For read-only display, use `MarkdownViewer`.

## Standalone desktop example

**0.1.0-rc.1** is a release candidate. The artifacts are not on Maven Central. Publish them to `build/maven-local` and run the [example host](examples/host/src/main/kotlin/Main.kt) from the repository root.

```sh
./gradlew -Dmaven.repo.local="$PWD/build/maven-local" publishToMavenLocal
./gradlew -p examples/host run --args=--check
./gradlew -p examples/host run
```

The check exercises file I/O and conflict detection. The last command opens `examples/host/note.md`. The host saves 800 ms after committed edits and flushes on normal close. A forced exit can lose pending edits.

For another project, point a Maven repository at the generated directory as in [the host settings](examples/host/settings.gradle.kts), then add `implementation("com.inkyi.markdown:editor-compose:0.1.0-rc.1")`.

## Documentation

The detailed guides are in Simplified Chinese.

- [Editing guide and shortcuts](docs/14-编辑器操作指南.md) · [API and sessions](docs/06-公共API设计.md) · [Images and extensions](docs/07-插件与扩展机制.md)
- [Architecture](docs/02-整体技术架构.md) · [Platform notes](docs/08-跨平台适配.md) · [Roadmap](docs/11-开发计划与进度.md) · [Development guide](docs/13-继续开发指南.md)
- [Publishing to Maven Central](docs/15-Maven-Central.md)

<details>
<summary>Run tests and build the samples</summary>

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

After building both web bundles, run `node sample/webApp/check-editor.mjs` with Node.js 22 and Chrome. Set `CHROME_BIN` if Chrome is outside your `PATH`.

</details>

## License

[Apache License 2.0](LICENSE). The web sample bundles Noto Sans SC under the [SIL Open Font License 1.1](sample/webApp/src/webMain/resources/OFL.txt).
