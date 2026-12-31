import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

val editorBench = providers.gradleProperty("editorBench").orNull == "true"
if (editorBench) layout.buildDirectory.set(layout.projectDirectory.dir("build/benchmark"))

kotlin {
    js {
        browser { commonWebpackConfig { outputFileName = "editor.js" } }
        binaries.executable()
    }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser { commonWebpackConfig { outputFileName = "editor.js" } }
        binaries.executable()
    }
    sourceSets {
        commonMain.dependencies {
            implementation(project(":sample:shared"))
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
        }
    }
}
compose.resources { packageOfResClass = "com.inkyi.markdown.sample.resources" }

// 基准入口只进入显式指定的测试构建，普通示例不暴露测试控制或采样逻辑。
if (editorBench) {
    kotlin.sourceSets.matching { it.name == "webMain" }.configureEach {
        kotlin.exclude("**/Main.kt")
        kotlin.srcDirs(rootProject.file("benchmarks/web"), rootProject.file("benchmarks/common"))
        dependencies { implementation(project(":editor-compose")) }
    }
}
