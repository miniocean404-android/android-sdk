import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    id("com.android.application") version "9.4.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
}

android {
    namespace = "com.miniocean404.sdkdemo.adaptivelegacy"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.miniocean404.sdkdemo.adaptivelegacy"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }
    buildFeatures.compose = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = false
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    lint.error += "NewApi"
}

kotlin {
    jvmToolchain(21)
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

dependencies {
    implementation("com.minitool:adaptive:1.0.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.foundation:foundation")
}

tasks.register("verifyLegacyBinary") {
    group = "verification"
    description = "验证 Release 的编译和运行配置解析到旧版 adaptive Maven 模块。"
    notCompatibleWithConfigurationCache("验收任务读取 Gradle 的解析组件。")
    val releaseClasspaths =
        listOf("releaseCompileClasspath", "releaseRuntimeClasspath").map { configurations.named(it) }
    doLast {
        for (classpath in releaseClasspaths) {
            val modules =
                classpath.get().incoming.resolutionResult.allComponents
                    .mapNotNull { it.id as? ModuleComponentIdentifier }
            check(modules.any { it.group == "com.minitool" && it.module == "adaptive" && it.version == "1.0.0" }) {
                "${classpath.name} 未解析到 com.minitool:adaptive:1.0.0。请检查旧版 Maven ZIP 和项目配置。"
            }
            logger.lifecycle("${classpath.name} → com.minitool:adaptive:1.0.0")
        }
    }
}
