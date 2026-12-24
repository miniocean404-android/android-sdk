pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("http://4thline.org/m2") {
            isAllowInsecureProtocol = true
            content {
                includeGroup("org.fourthline.cling")
                includeGroup("org.seamless")
            }
        }
        maven("https://jitpack.io") {
            content {
                includeModule("com.github.mcxinyu", "LibRtmp-Client-for-Android")
            }
        }
    }
}

rootProject.name = "miniocean404-android-sdk"

listOf("adaptive", "fileserver", "shared", "shizuku").forEach { name ->
    include(":$name")
    project(":$name").projectDir = file("modules/$name")
}
include(":shared:components", ":shared:datastore", ":shared:network", ":shared:utils")

for ((group, modules) in mapOf(
    "infrastructure" to listOf("environment", "auth", "storage"),
    "debug-kit" to listOf("core", "environment", "okhttp", "ui"),
)) {
    for (module in modules) {
        val name = ":$group-$module"
        include(name)
        project(name).projectDir = file("modules/$group/$module")
    }
}

for (feature in listOf("file-browser", "qrcode", "gallery", "media-editor")) {
    for (part in listOf("core", "ui")) {
        val name = if (part == "core" && feature == "qrcode") feature else "$feature-$part"
        include(":$name")
        project(":$name").projectDir = file("modules/$feature/$part")
    }
}

for ((name, folder) in mapOf(
    "player" to "core/advanced",
    "player-api" to "core/common",
    "player-exo" to "core/exo",
    "player-ijk" to "core/ijk",
    "player-mpv" to "core/mpv",
    "player-vlc" to "core/vlc",
    "player-system" to "core/system",
    "player-ui" to "ui/advanced",
    "player-ui-common" to "ui/common",
    "player-ui-classic" to "ui/classic",
    "player-ui-portrait" to "ui/portrait",
)) {
    include(":$name")
    project(":$name").projectDir = file("modules/player/$folder")
}
