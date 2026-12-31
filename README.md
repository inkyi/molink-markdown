# Molink Markdown

[![Maven Central](https://img.shields.io/maven-central/v/com.inkyi.markdown/editor-compose)](https://central.sonatype.com/artifact/com.inkyi.markdown/editor-compose/0.1.0-rc.5)
[![License](https://img.shields.io/github/license/inkyi/molink-markdown)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF)](gradle/libs.versions.toml)
[![Compose Multiplatform](https://img.shields.io/badge/Compose_Multiplatform-1.13.0-4285F4)](gradle/libs.versions.toml)

**English** · [简体中文](README.zh-CN.md) · [Features](#features) · [Installation](#installation) · [Quick start](#quick-start) · [Samples](#samples) · [Releases](https://github.com/inkyi/molink-markdown/releases)

**Molink Markdown** is a Compose Multiplatform editor for Android, desktop, and the web. See formatting as you type, or open split view to check off a task in the preview and watch the Markdown update beside it.

All four views share the original Markdown. The editor renders directly in Compose without a WebView, JCEF, or an iframe. Your app decides how to save documents, load images, and open attachments.

![Split view with editable Markdown on the left and a task list and highlighted Kotlin code on the right](docs/images/split-en.png)

| Live preview · Editing a cell | Dark theme · Folding a section |
| --- | --- |
| ![A sunrise image and an observation table with the time cell active and grid controls below](docs/images/table-en.png) | ![Dark theme with a section collapsed in the outline and Smart paste enabled](docs/images/outline-en.png) |

> These screenshots show the [desktop sample](#samples) on `main`. **In-place cell editing, section folding, and smart paste** are unreleased. The installation instructions use `0.1.0-rc.5` from Maven Central.

## Features

| Area | Available in 0.1.0-rc.5 |
| --- | --- |
| Editing and reading | Source, live preview, read-only, and split views. Drag the divider to resize the panes. They stack below 600 dp. |
| Writing and navigation | Slash commands, shortcuts, list continuation and indentation, undo and redo, heading navigation, find and replace |
| Markdown rendering | Headings, quotes, inline formatting, links, nested lists, interactive tasks, and horizontal rules |
| Tables and code | Edit GFM tables in a grid and undo the whole change in one step. Copy code blocks with basic highlighting for Kotlin, Java, SQL, and JSON. |
| Images and attachments | Import resources through your app, preview and resize images, and open attachments |
| Extensions | Custom toolbar buttons and menus, commands and completions, light and dark themes, English and Chinese controls |
| Long documents | Lay out visible sections on demand. See [benchmarks and limits](benchmarks/README.md) for highlighting and interaction constraints. |

## Supported platforms

| Platform | Gradle target | Sample |
| --- | --- | --- |
| Android · API 24+ | `android` | [Android](sample/androidApp/) |
| Desktop · JVM | `jvm` | [Desktop](sample/desktopApp/) |
| Web · WebAssembly | `wasmJs` | [Wasm](sample/webApp/) |
| Web · JavaScript | `js` | [JS](sample/webApp/) |

## Installation

Release candidate [0.1.0-rc.5](https://github.com/inkyi/molink-markdown/releases/tag/v0.1.0-rc.5) · [Maven Central](https://central.sonatype.com/artifact/com.inkyi.markdown/editor-compose/0.1.0-rc.5). In a Compose Multiplatform project, enable `google()` and `mavenCentral()` in `settings.gradle.kts`, then add the dependency to your shared module’s `build.gradle.kts`.

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("com.inkyi.markdown:editor-compose:0.1.0-rc.5")
        }
    }
}
```

Gradle selects the platform artifact and brings in `editor-markdown` and `editor-core` automatically.

## Quick start

Give the editor a bounded height. The toolbar and editor share one state, so formatting commands apply to the current selection.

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
    ProvideMarkdownLanguage(MarkdownLanguage.English) {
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

Use a stable ID for each document. Changing `initialMarkdown` for the same ID leaves the current edit intact. Route edits by the document ID supplied by the callback. Notifications can be coalesced and do not confirm a durable save. For read-only display, use `MarkdownViewer`.

For upgrades, see the [host contract](docs/06-公共API设计.md) and [release checklist](docs/17-正式版验收.md) (Chinese). The [desktop file sample](sample/desktopApp/src/main/kotlin/com/inkyi/markdown/sample/Main.kt) handles conflicts and waits for the session to close.

## Samples

Use JDK 21, Android SDK 37.1, and the included Gradle Wrapper. Set `ANDROID_HOME` or add `sdk.dir` to an untracked `local.properties` file. Run one command from the repository root. The first build downloads dependencies.

| Target | Command |
| --- | --- |
| Desktop | `./gradlew :sample:desktopApp:run` |
| Android debug APK | `./gradlew :sample:androidApp:assembleDebug` |
| Web · Wasm | `./gradlew :sample:webApp:wasmJsBrowserDevelopmentRun` |
| Web · JS | `./gradlew :sample:webApp:jsBrowserDevelopmentRun` |

### Try the field notes

The [sample document](sample/shared/src/commonMain/kotlin/com/inkyi/markdown/sample/SampleMarkdown.kt) opens in memory. Select **EN** to switch the controls to English. The field notes stay in Chinese, so you can search for the exact text below.

| Try it | What to do |
| --- | --- |
| Tasks and code | In **Split**, check the second task in the preview. Watch `[ ]` change to `[x]` on the left. Scroll down to compare Kotlin, Java, SQL, and JSON highlighting. |
| Images and attachments | In **Live**, drag the bottom-right corner of the sunrise image. Check the width in **Source**. Switch to **Read** and open **观察表.csv** to see the weather records. |
| Table cells · main only | In **Live**, click `07:15`, change the time, and press `Tab` to move to the next cell. Select **Apply**, then undo once to restore the table. |
| Folding and search · main only | Open the outline and click the triangle beside **林下 · 一枚叶芽**. Find **扇形** and jump to the match to expand the section automatically. |
| Smart paste · main only | Enable **Smart paste**, copy two rows and two columns from a spreadsheet, and use the **toolbar paste button** to insert a GFM table. Try a web paragraph with bold text, too. The system paste shortcut stays unchanged. |

On a blank line, type `/task` to start a task or `/star` to insert ★. Type `@` or `[[` to try the sample’s name and note completions. See the [editing guide](docs/14-编辑器操作指南.md) (Chinese).

### Open a local file

On desktop, replace the path below with the path to a UTF-8 file.

```sh
./gradlew :sample:desktopApp:run --args="--file '$PWD/sample/desktopApp/note.md'"
```

[File mode](sample/desktopApp/src/main/kotlin/com/inkyi/markdown/sample/FileStore.kt) saves after 800 ms of inactivity or when you click Save. If the file changes externally, the window stays open with your draft intact. Use the default mode to try in-memory images and attachments.

## Keyboard shortcuts

Focus the editor first. Use ⌘ on macOS and Ctrl elsewhere. Your browser or operating system may reserve some shortcuts.

| Shortcut | Action |
| --- | --- |
| Ctrl / ⌘ + `B` · `I` · `E` · `K` | Bold, italic, inline code, link |
| Ctrl / ⌘ + `F` · `H` | Find, replace |
| Ctrl / ⌘ + Z · Ctrl / ⌘ + Shift + Z | Undo, redo |
| Tab · Shift + Tab | Indent, outdent |
| Enter | Continue a list or exit an empty item |

## Extensions

### Custom toolbar

Switch to English, open **Task ▾** next to the outline button, choose **Quote**, then click the list icon with a plus sign to insert `> ` at the start of the selection. Select lowercase text to reveal **Aa**, click it to convert the selection to uppercase, then try Undo. Scroll the toolbar horizontally on narrow screens.

[SampleToolbar.kt](sample/shared/src/commonMain/kotlin/com/inkyi/markdown/sample/SampleToolbar.kt) shows a custom icon, a menu with a selected item and a conditional Compose control. See the [toolbar guide](docs/07-插件与扩展机制.md#自定义工具栏) for group positions and asynchronous actions.

### Insert an image or attachment

Run `./gradlew :sample:desktopApp:run` from this checkout.

1. Select **EN**, switch to **Source**, and place the cursor on a blank line.
2. Click the circled plus → **Insert image**. On a new line, choose **Insert attachment**.
3. Switch to **Read** to see the sunrise. Click **observations.csv** to preview the CSV.

The sample uses built-in data and never uploads files. See [SampleResources.kt](sample/shared/src/commonMain/kotlin/com/inkyi/markdown/sample/SampleResources.kt) for the importers and [App.kt](sample/shared/src/commonMain/kotlin/com/inkyi/markdown/sample/App.kt) for toolbar and editor wiring. To use real files, have each importer call your picker, save the selection and return the resulting URIs in order. [Integration guide in Chinese](docs/07-插件与扩展机制.md).

## Documentation

The detailed guides are in Simplified Chinese.

- [Editing guide and shortcuts](docs/14-编辑器操作指南.md) · [API and sessions](docs/06-公共API设计.md) · [Images and extensions](docs/07-插件与扩展机制.md)
- [Architecture](docs/02-整体技术架构.md) · [Platform notes](docs/08-跨平台适配.md) · [Benchmarks](benchmarks/README.md)

## Contributing

To [report a bug](https://github.com/inkyi/molink-markdown/issues), include the library version, target platform, a short Markdown example, and steps to reproduce. For a fix, add a regression test and describe which targets you verified.

[Development and testing](docs/13-继续开发指南.md) · [Roadmap](docs/11-开发计划与进度.md) · [Publishing](docs/15-Maven-Central.md)

## License

[Apache License 2.0](LICENSE). The web sample bundles Noto Sans SC under the [SIL Open Font License 1.1](sample/webApp/src/webMain/resources/OFL.txt).
