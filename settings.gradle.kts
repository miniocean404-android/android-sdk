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

listOf("adaptive", "components", "fileserver", "shared", "shizuku").forEach { name ->
    include(":$name")
    project(":$name").projectDir = file("modules/$name")
}
include(":shared:datastore", ":shared:network")

for (feature in listOf("player", "qrcode", "gallery", "media-editor")) {
    for (part in listOf("core", "ui")) {
        val name = if (part == "core" && feature in setOf("player", "qrcode")) feature else "$feature-$part"
        include(":$name")
        project(":$name").projectDir = file("modules/$feature/$part")
    }
}
