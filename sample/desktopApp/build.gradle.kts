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
