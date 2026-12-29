pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "molink-markdown"
include(":editor-core", ":editor-markdown", ":editor-compose")
include(":sample:shared", ":sample:desktopApp", ":sample:androidApp", ":sample:webApp")
