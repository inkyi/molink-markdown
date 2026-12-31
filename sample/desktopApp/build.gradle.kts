plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}
kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":sample:shared"))
    implementation(libs.compose.foundation)
    runtimeOnly(libs.kotlinx.coroutinesSwing)
    testImplementation(libs.kotlin.test)
    implementation(libs.kotlinx.coroutines.core)
    implementation(project(":editor-compose"))
}

compose.desktop {
    application { mainClass = "com.inkyi.markdown.sample.MainKt" }
}

// 单独执行长时间内存观察，不占用常规测试的报告和输出目录。
tasks.register<Test>("editorSoak") {
    val tests = sourceSets.test.get()
    testClassesDirs = tests.output.classesDirs
    classpath = tests.runtimeClasspath
    filter { includeTestsMatching("*EditorSoakTest") }
    environment("MME_SOAK", "1")
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
}
tasks.test { filter { excludeTestsMatching("*EditorSoakTest") } }

kotlin.sourceSets.test { kotlin.srcDirs(rootProject.file("benchmarks/src"), rootProject.file("benchmarks/common")) }

// 仅手动运行，真实输入法验收需要前台窗口。
tasks.register<JavaExec>("systemImeProbe") {
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.inkyi.markdown.sample.SystemImeProbeKt")
}
