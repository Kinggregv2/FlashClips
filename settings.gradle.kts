pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
        maven("https://maven.kikugie.dev/snapshots") { name = "KikuGie Snapshots" }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.10.1"
    // the right Loom for each Minecraft version (remapping Loom before 26.1, plain Loom after)
    id("dev.kikugie.loom-back-compat") version "0.4.3"
}

// One mod jar per Minecraft version. Settings for each are in stonecutter.properties.toml.
stonecutter {
    create(rootProject) {
        versions("26.4", "26.3", "26.2", "26.1.2", "26.1.1", "26.1", "1.21.11")
        vcsVersion = "26.3"
    }
}

rootProject.name = "flashclips"

// Standalone montage generator (plain Java, FFmpeg bundled in its jar)
include("montage-generator")
