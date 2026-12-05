pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.neoforged.net/releases/")
        maven("https://maven.minecraftforge.net/")
        maven("https://maven.kikugie.dev/releases")
        maven("https://maven.isxander.dev/releases")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("dev.kikugie.stonecutter") version "0.9.6"
}

// one source tree, one build per minecraft version and loader (versions/<node>/gradle.properties).
// neoforge 1.21.1, 1.21.11 and 26.1.2 to 26.3, forge 1.20.1, and fabric from 1.20.1 to 26.3 (one node per run of
// versions that are the same game inside)
stonecutter {
    kotlinController = true
    centralScript = "build.gradle.kts"
    create(rootProject) {
        version("1.21.1-neoforge", "1.21.1")
        version("1.21.11-neoforge", "1.21.11")
        version("26.1.2-neoforge", "26.1.2")
        version("26.2-neoforge", "26.2")
        version("26.3-neoforge", "26.3")
        version("1.21.1-fabric", "1.21.1")
        version("1.20.1-forge", "1.20.1")
        version("1.20.1-fabric", "1.20.1")
        version("1.21.3-fabric", "1.21.3")
        version("1.21.4-fabric", "1.21.4")
        version("1.21.5-fabric", "1.21.5")
        version("1.21.8-fabric", "1.21.8")
        version("1.21.10-fabric", "1.21.10")
        version("1.21.11-fabric", "1.21.11")
        version("26.1.2-fabric", "26.1.2")
        version("26.2-fabric", "26.2")
        version("26.3-fabric", "26.3")
        vcsVersion = "1.21.1-neoforge"
    }
}
rootProject.name = "cuelib"
