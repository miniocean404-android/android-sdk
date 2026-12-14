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
include(":adaptive", ":components", ":qrcode", ":player", ":player-ui", ":shared:datastore", ":shared:network", ":fileserver", ":shizuku")
