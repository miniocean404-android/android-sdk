pluginManagement {
    if (providers.gradleProperty("debugKitAsm").orNull?.toBooleanStrict() == true) {
        if (providers.gradleProperty("sdkMode").getOrElse("source") == "source") {
            val sdkDir = rootDir.resolve(providers.gradleProperty("androidSdkPath").getOrElse(".."))
            includeBuild(sdkDir.resolve("modules/debug-kit/gradle-plugin"))
        } else {
            val pluginId = "com.miniocean404.sdk.debugkit.capture"
            val sdkVersion = providers.gradleProperty("sdkVersion").get()
            plugins { id(pluginId) version sdkVersion }
            val repository = providers.gradleProperty("sdkRepository").get()
            repositories {
                exclusiveContent {
                    forRepository { maven { url = uri(repository) } }
                    filter {
                        includeGroup(pluginId)
                        includeModule("com.miniocean404.sdk", "debug-kit-gradle-plugin")
                    }
                }
            }
        }
    }
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

val sdkMode = providers.gradleProperty("sdkMode").getOrElse("source")
val sdkMetadata = providers.gradleProperty("sdkMetadata").getOrElse("gradle")
require(sdkMode == "source" || sdkMode == "binary") { "-PsdkMode 仅接受 source 或 binary。" }
require(sdkMetadata == "gradle" || sdkMetadata == "pom") { "-PsdkMetadata 仅接受 gradle 或 pom。" }

if (sdkMode == "source") {
    val sdkPath = providers.gradleProperty("androidSdkPath").getOrElse("..")
    val sdkDir = rootDir.resolve(sdkPath).absoluteFile.normalize()
    check(sdkPath.isNotBlank() && (sdkDir.resolve("settings.gradle.kts").isFile || sdkDir.resolve("settings.gradle").isFile)) {
        "找不到 Android SDK 构建：${sdkDir.absolutePath}。请用 -PandroidSdkPath 指向含 settings.gradle(.kts) 的 SDK 根目录。"
    }
    includeBuild(sdkDir)
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository {
                maven {
                    name = "playerJitPack"
                    url = uri("https://jitpack.io")
                }
            }
            filter {
                includeModule("com.github.mcxinyu", "LibRtmp-Client-for-Android")
            }
        }
        exclusiveContent {
            forRepository {
                maven {
                    name = "clingLegacy"
                    url = uri("http://4thline.org/m2")
                    isAllowInsecureProtocol = true
                }
            }
            filter {
                includeGroup("org.fourthline.cling")
                includeGroup("org.seamless")
            }
        }
        if (sdkMode == "binary") {
            val repositoryPath = providers.gradleProperty("sdkRepository").orNull
            check(!repositoryPath.isNullOrBlank()) { "请用 -PsdkRepository 指定本轮 SDK Maven 仓库。" }
            val sdkRepositoryDir = file(repositoryPath).normalize()
            check(sdkRepositoryDir.isDirectory) { "SDK Maven 仓库不存在：${sdkRepositoryDir.absolutePath}" }
            exclusiveContent {
                forRepository {
                    maven {
                        name = "candidateSdk"
                        url = sdkRepositoryDir.toURI()
                        metadataSources {
                            if (sdkMetadata == "pom") {
                                mavenPom()
                                ignoreGradleMetadataRedirection()
                            } else {
                                gradleMetadata()
                            }
                        }
                    }
                }
                filter { includeGroup("com.miniocean404.sdk") }
            }
        }
    }
}

if (providers.gradleProperty("debugKitAsm").orNull?.toBooleanStrict() == true) {
    include(":asm-okhttp-demo")
}

rootProject.name = "miniocean404-sdk-demo"
include(":adaptive-demo", ":qrcode-demo", ":player-demo", ":player-ui-demo", ":media-demo", ":playback-demo")
include(":debug-kit-demo")
include(":custom-okhttp-demo")
