import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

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
