import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    id("com.miniocean404.sdk.debugkit.capture")
}

debugKitCapture {
    enabled.set(true)
    includePackages.add("com.miniocean404.sdkdemo.asmokhttp")
    excludePackages.add("com.miniocean404.sdkdemo.asmokhttp.ExcludedFactory")
}

android {
    namespace = "com.miniocean404.sdkdemo.asmokhttp"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    defaultConfig {
        applicationId = "com.miniocean404.sdkdemo.asmokhttp"
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.targetSdk
                .get()
                .toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildTypes {
        getByName("release") { isMinifyEnabled = false }
        create("qa") {
            initWith(getByName("debug"))
            matchingFallbacks += "debug"
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "qa-test.pro")
        }
    }
    listOf("debug", "qa").forEach { name ->
        sourceSets
            .getByName(name)
            .kotlin.directories
            .add("src/diagnostic/kotlin")
        sourceSets.getByName(name).manifest.srcFile("src/diagnostic/AndroidManifest.xml")
        sourceSets.getByName(name).res.srcDir("src/diagnostic/res")
    }
    testBuildType = providers.gradleProperty("debugKitTestBuildType").getOrElse("debug")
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
    implementation("com.squareup.okhttp3:okhttp:5.5.0")
    debugImplementation("com.miniocean404.sdk:debug-kit-okhttp:$sdkVersion")
    add("qaImplementation", "com.miniocean404.sdk:debug-kit-okhttp:$sdkVersion")
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.bundles.androidx.test.runner)
}
