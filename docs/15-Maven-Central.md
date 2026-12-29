# Maven Central 发布指南

[English README](../README.md) · [中文首页](../README.zh-CN.md) · [发布工作流](../.github/workflows/maven-central.yml)

`com.inkyi.markdown` 下的 `editor-core`、`editor-markdown`、`editor-compose` 一起发布。每个模块都有根元数据、Android、JVM、JS 和 Wasm JS 五套坐标。使用者只需在 `commonMain` 引入 `editor-compose`。示例应用和独立宿主不上传。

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

## 验证，不上传

同步更新[根构建脚本](../build.gradle.kts)、[独立宿主](../examples/host/build.gradle.kts)和双语首页的版本。使用 JDK 21 和 Android SDK 37.1，在仓库根目录执行以下命令。无需任何发布密钥。

```sh
./gradlew -Dmaven.repo.local="$PWD/build/maven-local" publishToMavenLocal
RELEASE_TAG=v0.1.0-rc.1 python3 scripts/check-publications.py
./gradlew -p examples/host run --args=--check
./gradlew -PcentralRelease=true publishToMavenCentral --dry-run --no-configuration-cache
```

将示例标签替换为目标版本。核对脚本检查坐标、版本、内部依赖、POM、平台二进制、Gradle 元数据、源码包和文档包。文档包提供双语 README、许可证、公共 API 和扩展指南。独立宿主应输出 `HOST_OK`。最后一条命令仅预演任务图。

工作流进入默认分支后，可在 Actions → Maven Central → Run workflow 手动运行跨平台测试、示例构建和本地发布检查。留空 `deployment_id` 时不会读取发布密钥或上传。在 main 分支手动输入已有部署 UUID 时，仅使用 Central 令牌查询状态，跳过构建、签名和上传。日常构建无需设置 `centralRelease`，不要将这个开关写入全局配置。

## 上传与确认

1. 只为已审核的提交创建 GitHub Release。标签必须为 `v` 加完整版本号，例如 `v0.1.0-rc.1`。候选版本可标记为 Pre-release。仅推送标签不会触发上传。
2. 发布 GitHub Release 后，工作流先运行检查，再向签名上传步骤注入五项密钥，通过 `-PcentralRelease=true publishToMavenCentral` 上传。人工发布模式下插件会跳过校验等待，独立的 validate 作业使用部署 ID 轮询 Central，等待校验通过。不要同时从本地重复上传。
3. 在 [Central 部署列表](https://central.sonatype.com/publishing/deployments) 核对版本、15 套坐标和文件。状态达到 `VALIDATED` 后人工点击 **Publish**。如工作流超时，先查看已有部署再决定是否重试。正式发布后的版本无法覆盖。
4. 待 Central 可解析后，在只配置 `google()` 和 `mavenCentral()` 的独立工程验证依赖，去掉双语 README 中尚未发布的提示，并保留本地开发说明。

参见 [Central 发布要求](https://central.sonatype.org/publish/requirements/) 和 [Gradle 插件说明](https://vanniktech.github.io/gradle-maven-publish-plugin/central/)。
