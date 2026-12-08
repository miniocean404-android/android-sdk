pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

val legacyRepository = rootDir.resolve("local-sdk")
check(legacyRepository.resolve("com/minitool/adaptive/1.0.0/adaptive-1.0.0.aar").isFile) {
    "找不到旧版 adaptive AAR。请按 README 将 adaptive-sdk-1.0.0.zip 解压到 ${legacyRepository.absolutePath}。"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        exclusiveContent {
            forRepository { maven { url = legacyRepository.toURI() } }
            filter { includeModule("com.minitool", "adaptive") }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "adaptive-legacy-consumer"
