rootProject.name = "showbiz"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()

        // Jitpack (GitHub packages)
        maven("https://www.jitpack.io") { name = "JitPack" }

        // Loom platform
        maven("https://maven.fabricmc.net/")

        // Stonecutter
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
        maven("https://maven.kikugie.dev/snapshots") { name = "KikuGie Snapshots" }

        // Parchment
        maven("https://maven.parchmentmc.org") { name = "ParchmentMC" }
    }
}

plugins {
    fun dep(name: String) = providers.gradleProperty("deps.$name").get()

    kotlin("jvm") version dep("kotlin") apply false
    kotlin("plugin.serialization") version dep("kotlin") apply false
    id("fabric-loom") version dep("fabric_loom") apply false
    id("dev.kikugie.stonecutter") version dep("stonecutter")
}

stonecutter {
    kotlinController = true
    centralScript = "build.gradle.kts"

    create(rootProject) {
        fun mc(mcVersion: String, name: String = mcVersion) =
            version(name, mcVersion)

        mc("1.21.1")
    }
}
