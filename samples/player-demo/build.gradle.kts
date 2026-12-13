import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.miniocean404.sdkdemo.player"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    defaultConfig {
        applicationId = "com.miniocean404.sdkdemo.player"
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.targetSdk
                .get()
                .toInt()
        versionCode = 1
        versionName = "0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
        }
    }
    testBuildType = "release"
    lint.error += "NewApi"
}

kotlin {
    jvmToolchain(
        libs.versions.java
            .get()
            .toInt(),
    )
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

val sdkBinary = providers.gradleProperty("sdkMode").orNull == "binary"
val sdkVersion =
    if (sdkBinary) {
        providers.gradleProperty("sdkVersion").orNull?.takeIf { it.isNotBlank() }
            ?: error("请用 -PsdkVersion 指定本轮候选的固定版本。")
    } else {
        providers.gradleProperty("sdkVersion").getOrElse("0.1.0-SNAPSHOT")
    }

dependencies {
    implementation("com.miniocean404.sdk:player:$sdkVersion")
    // AGP 要求 Release 应用与设备测试解析到同版 Error Prone 注解。
    add("releaseRuntimeOnly", libs.error.prone.annotations)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.bundles.androidx.test.runner)
}

if (sdkBinary) {
    apply(from = rootProject.file("verify-binary.gradle.kts"))
}
