plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    application
}

kotlin { jvmToolchain(21) }
dependencies {
    implementation("com.inkyi.markdown:editor-compose:0.1.0-rc.2")
    implementation(libs.kotlinx.coroutines.core)
    runtimeOnly(libs.kotlinx.coroutinesSwing)
}
application { mainClass = "MainKt" }
