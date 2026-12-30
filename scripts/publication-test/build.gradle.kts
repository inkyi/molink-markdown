plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// 使用发布坐标编译同一份示例源码，避免通过项目依赖绕过发布校验。
kotlin {
    jvmToolchain(21)
    sourceSets.main {
        kotlin.srcDirs("../../sample/shared/src/commonMain/kotlin", "../../sample/desktopApp/src/main/kotlin")
    }
    sourceSets.test {
        kotlin.srcDir("../../sample/desktopApp/src/test/kotlin")
        kotlin.include("**/FileStoreTest.kt")
    }
}
dependencies {
    implementation("com.inkyi.markdown:editor-compose:0.1.0-rc.4")
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.compose.material3)
    implementation(libs.compose.foundation)
    testImplementation(libs.kotlin.test)
    runtimeOnly(libs.kotlinx.coroutinesSwing)
}
