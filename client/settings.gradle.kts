pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
        maven("https://maven.kikugie.dev/snapshots") { name = "KikuGie Snapshots" }
        maven("https://maven.fabricmc.net/")
        maven("https://maven.ornithemc.net/releases")
        mavenCentral()
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.9.7"
    id("dev.kikugie.loom-back-compat") version "0.4.2"
}

stonecutter.create(rootProject) {
    versions(listOf("1.21.1", "1.21.10", "1.21.11", "26.1", "26.2", "26.3").associateBy { "$it-fabric" })
    version("1.8.9-ornithe", "1.8.9")
    vcsVersion = "26.3-fabric"
}

rootProject.name = "veyra"
