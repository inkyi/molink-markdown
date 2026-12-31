# Maven Central 发布指南

[English README](../README.md) · [中文首页](../README.zh-CN.md) · [发布工作流](../.github/workflows/maven-central.yml)

`com.inkyi.markdown` 下的 `editor-core`、`editor-markdown`、`editor-compose` 一起发布。每个模块都有根元数据、Android、JVM、JS 和 Wasm JS 五套坐标。使用者只需在 `commonMain` 引入 `editor-compose`。示例应用和发布测试不上传。

## 首次准备

1. 在 [Central Portal](https://central.sonatype.com/publishing/namespaces) 确认 `com.inkyi` 已通过认证，并使用有发布权限的账号[生成用户令牌](https://central.sonatype.com/usertoken)。
2. 按 [Kotlin 发布指南](https://kotlinlang.org/docs/multiplatform/multiplatform-publish-libraries-to-maven.html) 准备带口令的 GPG 签名密钥，向公钥服务器发布公钥，确认可以按指纹查到。公钥身份信息将对外可见。
3. 在 [GitHub Actions Secrets](https://github.com/inkyi/molink-markdown/settings/secrets/actions) 添加以下仓库密钥。不要把私钥、令牌或密码写入仓库、日志或 Issue。

| Secret | 内容 |
| --- | --- |
| `MAVEN_CENTRAL_USERNAME` | Portal 用户令牌的用户名 |
| `MAVEN_CENTRAL_PASSWORD` | Portal 用户令牌的密码 |
| `SIGNING_KEY_ID` | 签名密钥 ID 的最后 8 位十六进制字符 |
| `SIGNING_PASSWORD` | 签名密钥口令 |
| `GPG_KEY_CONTENTS` | ASCII Armor 格式的完整私钥，保留首尾行和换行，不做二次编码 |

## 本机快照联调

在仓库根目录执行 `./gradlew -PlocalMarkdownVersion=0.1.0-local-SNAPSHOT publishToMavenLocal`，将三个模块的全平台产物写入本机 Maven 仓库。消费端使用同一快照版本并启用 `mavenLocal()`。修改后可用同一命令覆盖快照，无需修改公开版本或创建 Release。快照版本必须以 `-SNAPSHOT` 结尾，禁止与 `-PcentralRelease=true` 同时使用。

## 验证，不上传

同步更新[根构建脚本](../build.gradle.kts)、[发布测试依赖](../scripts/publication-test/build.gradle.kts)和双语首页的版本。使用 JDK 21、Android SDK 37.1、Node.js 22 和 Chrome，在仓库根目录执行以下命令。无需任何发布密钥。

```sh
bash scripts/check-build.sh
RELEASE_TAG=v0.1.0-rc.5 bash scripts/check-local-maven.sh
./gradlew :editor-compose:jsBrowserTest :editor-compose:wasmJsBrowserTest --no-parallel
bash scripts/check-browser.sh
GITHUB_EVENT_NAME=release ./gradlew -PcentralRelease=true publishToMavenCentral --dry-run --no-configuration-cache
```

将示例标签替换为目标版本。核对脚本检查坐标、版本、内部依赖、POM、平台二进制、Gradle 元数据、源码包和文档包。文档包逐项对比双语 README、许可证、公共 API、扩展指南和[正式版验收清单](17-正式版验收.md)。同步检查两份首页的安装坐标、Release 链接和 Central 链接，错误版本注入仅修改内存副本。独立测试构建从 `build/maven-local` 解析组件坐标，编译双语快速接入代码和桌面示例并运行 `FileStoreTest`，验证保存、刷新和外部冲突处理。最后一条命令仅预演任务图。

工作流进入默认分支后，可在 Actions → Maven Central → Run workflow 手动运行跨平台测试、示例构建和本地发布检查。留空 `deployment_id` 时不会读取发布密钥或上传。在 main 分支手动输入已有部署 UUID 时，仅使用 Central 令牌查询状态，跳过构建、签名和上传。日常构建无需设置 `centralRelease`，不要将这个开关写入全局配置。

## 自动发布与复查

1. 发布 GitHub Release（包括 Pre-release）是工作流唯一的上传入口。选择已审核且包含自动发布配置的提交，标签必须为 `v` 加完整版本号。日常推送、只推标签、保存草稿和手动运行工作流均不会上传。
2. 跨平台测试、示例构建、版本与 15 套坐标检查、Maven 依赖验证、Web 共享测试与双引擎无头浏览器回归通过后，签名步骤使用现有五项密钥上传。插件在 Release 事件中使用 `AUTOMATIC`，Central 校验通过后自动公开，无需点击 Publish。正式发布后的版本无法覆盖。此前按 `USER_MANAGED` 上传的部署仍需手动确认。
3. 独立的 validate 作业按部署 ID 查询状态，只有 `PUBLISHED` 表示成功。`VALIDATED` 和 `PUBLISHING` 继续等待，失败或超时会报错。若上传后工作流中断或超时，先查看[部署列表](https://central.sonatype.com/publishing/deployments)和上传日志，按上文使用已有部署 UUID 复查，避免重复上传。
4. 待 Central 可解析后，在只配置 `google()` 和 `mavenCentral()` 的独立工程验证依赖，去掉双语 README 中尚未发布的提示，并保留本地开发说明。

参见 [Central 发布要求](https://central.sonatype.org/publish/requirements/) 和 [Gradle 插件说明](https://vanniktech.github.io/gradle-maven-publish-plugin/central/)。
