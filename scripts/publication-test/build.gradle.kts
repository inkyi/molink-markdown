plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// 从两份首页直接提取快速接入代码，分别编译，避免文档示例与实际 API 分离。
val readmes = listOf(file("../../README.md"), file("../../README.zh-CN.md"))
val quickStarts = tasks.register("extractQuickStarts") {
    inputs.files(readmes)
    val generated = layout.buildDirectory.dir("generated/quickStarts")
    outputs.dir(generated)
    doLast {
        val dir = generated.get().asFile.apply { mkdirs() }
        readmes.forEachIndexed { index, readme ->
            val snippet = readme.readText().split("```kotlin").drop(1)
                .map { it.substringBefore("```").trim() }.single { "fun NoteEditor(" in it }
            dir.resolve("QuickStart$index.kt").writeText("package quickstart.example$index\n\n$snippet\n")
        }
    }
}

// 使用发布坐标编译同一份示例源码，避免通过项目依赖绕过发布校验。
kotlin {
    jvmToolchain(21)
    sourceSets.main {
        kotlin.srcDir(quickStarts)
        kotlin.srcDirs("../../sample/shared/src/commonMain/kotlin", "../../sample/desktopApp/src/main/kotlin")
    }
    sourceSets.test {
        kotlin.srcDir("../../sample/desktopApp/src/test/kotlin")
        kotlin.include("**/FileStoreTest.kt")
    }
}
dependencies {
    implementation("com.inkyi.markdown:editor-compose:0.1.0-rc.5")
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.compose.material3)
    implementation(libs.compose.foundation)
    testImplementation(libs.kotlin.test)
    runtimeOnly(libs.kotlinx.coroutinesSwing)
}
