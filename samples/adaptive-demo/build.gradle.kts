import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.miniocean404.sdkdemo.adaptive"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    defaultConfig {
        applicationId = "com.miniocean404.sdkdemo.adaptive"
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
    buildFeatures.compose = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = false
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
    implementation("com.miniocean404.sdk:adaptive:$sdkVersion")
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.foundation)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.bundles.androidx.test.runner)
    androidTestImplementation(libs.compose.ui.test.junit4)
}

if (sdkBinary) {
    apply(from = rootProject.file("verify-binary.gradle.kts"))
}
