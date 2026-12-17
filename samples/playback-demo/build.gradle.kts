import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.miniocean404.sdkdemo.playback"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.targetSdk
                .get()
                .toInt()
    }
    // 五种内核共同支持的 ABI，每个安装包仅包含一种架构。
    splits.abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a", "x86_64")
        isUniversalApk = false
    }
    buildFeatures.compose = true
    // MPV 与 VLC 都提供 C++ 运行库。保留依赖顺序靠前的 MPV 版本。
    packaging.jniLibs.pickFirsts.add("lib/*/libc++_shared.so")
    sourceSets.getByName("main").assets.srcDir("../player-ui-demo/src/main/assets")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
}

kotlin {
    jvmToolchain(
        libs.versions.java
            .get()
            .toInt(),
    )
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

val sdkVersion = providers.gradleProperty("sdkVersion").getOrElse("0.1.0-SNAPSHOT")

dependencies {
    implementation("com.miniocean404.sdk:player-ui-classic:$sdkVersion")
    implementation("com.miniocean404.sdk:player-ui-portrait:$sdkVersion")
    implementation("com.miniocean404.sdk:player-exo:$sdkVersion")
    implementation("com.miniocean404.sdk:player-ijk:$sdkVersion")
    implementation("com.miniocean404.sdk:player-mpv:$sdkVersion")
    implementation("com.miniocean404.sdk:player-vlc:$sdkVersion")
    implementation("com.miniocean404.sdk:player-system:$sdkVersion")
    implementation("com.miniocean404.sdk:file-browser-ui:$sdkVersion")
    implementation("com.miniocean404.sdk:adaptive:$sdkVersion")
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    add("debugRuntimeOnly", libs.error.prone.annotations)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.bundles.androidx.test.runner)
}
