pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.9.8"
}

// Two Minecraft versions are built: 26.2 and 1.21.1 (NTM: Decentralized Edition), both on core/ (below), which every
// version compiles as it is, the same files with no //? in them (CoreBoundaryTest). Another one comes in two ways:
//  - a version near 26.2 or as near as 1.21.1 (Mojang's names, NeoForge): a version here and in
//    stonecutter.properties.toml, src/ shared with //? comments where the game differs, its own files under
//    versions/<version>/src/, its own build script if the build differs: version("1.21.1-de", "1.21.1").buildscript;
//  - a far one (1.12.2, 1.7.10: a different game and build plugin): its own build under port/<version>/ with
//    its own adapter, compiling core/src/main/java as a source directory, at release 21 or above (core/build.gradle.kts,
//    compileForPorts), and giving its own classes for what core loads (META-INF/services, CoreServicesFoundTest).
stonecutter {
    create(rootProject) {
        versions("26.2")
        // 1.21.1 with NTM: Decentralized Edition (notes/ports/1.21.1-de-plan-2026-12-12.md): its own build script,
        // the shared src/ less what versions/1.21.1-de/pending-*.txt still leave out
        version("1.21.1-de", "1.21.1").buildscript = "build.1.21.1-de.gradle.kts"
        vcsVersion = "26.2"
    }
}

rootProject.name = "NTM-Reimagined-Arms"

// core/: the code every version shares, built alone without Minecraft, and at the ports' release (core/build.gradle.kts)
include("core")
