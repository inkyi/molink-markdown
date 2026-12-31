import com.vanniktech.maven.publish.DeploymentValidation
import com.vanniktech.maven.publish.MavenPublishBaseExtension
import com.vanniktech.maven.publish.tasks.JavadocJar

plugins {
    alias(libs.plugins.mavenPublish) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
}

// 联调快照使用独立坐标，避免覆盖已发布的版本。
val localMarkdownVersion = providers.gradleProperty("localMarkdownVersion").orNull
if (localMarkdownVersion != null) {
    require(localMarkdownVersion.endsWith("-SNAPSHOT")) { "Local version must end in -SNAPSHOT" }
    require(providers.gradleProperty("centralRelease").orNull != "true") { "Local builds cannot publish to Central" }
}

allprojects {
    group = "com.inkyi.markdown"
    version = localMarkdownVersion ?: "0.1.0-rc.5"
}

val libraryDescriptions = mapOf(
    "editor-core" to "Markdown document snapshots, selections and editing transactions for Kotlin Multiplatform.",
    "editor-markdown" to "Markdown parsing and syntax ranges for Molink Markdown.",
    "editor-compose" to "A Markdown editor with inline and split previews for Compose Multiplatform.",
)

subprojects {
    val moduleName = name
    pluginManager.withPlugin("com.vanniktech.maven.publish") {
        val repository = "https://github.com/inkyi/molink-markdown"
        // 将接入说明和 API 指南放入各平台的文档包。
        tasks.withType<JavadocJar>().configureEach {
            from(rootProject.projectDir) {
                include("README.md", "README.zh-CN.md", "LICENSE", "docs/06-*.md", "docs/07-*.md", "docs/17-*.md")
            }
        }
        extensions.configure<MavenPublishBaseExtension> {
            // 本地开发无需发布凭据，只有显式开启发布时才注册远程仓库。
            if (providers.gradleProperty("centralRelease").orNull == "true") {
                // 只有发布 GitHub Release 才自动公开，上传后的状态由独立作业跟踪。
                publishToMavenCentral(
                    automaticRelease = providers.environmentVariable("GITHUB_EVENT_NAME").orNull == "release",
                    validateDeployment = DeploymentValidation.NONE,
                )
                signAllPublications()
            }
            pom {
                name.set("Molink Markdown - $moduleName")
                description.set(libraryDescriptions.getValue(moduleName))
                url.set(repository)
                licenses {
                    license {
                        name.set("The Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        distribution.set("repo")
                    }
                }
                developers {
                    developer {
                        id.set("inkyi")
                        name.set("inkyi")
                        url.set("https://github.com/inkyi")
                    }
                }
                scm {
                    url.set(repository)
                    connection.set("scm:git:$repository.git")
                    developerConnection.set("scm:git:ssh://git@github.com/inkyi/molink-markdown.git")
                }
            }
        }
    }
}
