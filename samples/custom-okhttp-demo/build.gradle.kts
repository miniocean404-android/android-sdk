import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.miniocean404.sdkdemo.customokhttp"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        applicationId = "com.miniocean404.sdkdemo.customokhttp"
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.targetSdk
                .get()
                .toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
        create("qa") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "debug"
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "qa-test.pro")
        }
    }
    listOf("debug", "qa").forEach { name ->
        sourceSets.getByName(name).res.srcDir("src/diagnostic/res")
        sourceSets.getByName(name).manifest.srcFile("src/diagnostic/AndroidManifest.xml")
        sourceSets
            .getByName(name)
            .kotlin.directories
            .add("src/diagnostic/kotlin")
    }
    testBuildType = providers.gradleProperty("debugKitTestBuildType").getOrElse("debug")
    listOf("testDebug", "testQa").forEach { name ->
        sourceSets
            .maybeCreate(name)
            .kotlin.directories
            .add("src/testDiagnostic/kotlin")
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

val sdkVersion =
    if (providers.gradleProperty("sdkMode").orNull == "binary") {
        providers.gradleProperty("sdkVersion").get()
    } else {
        providers.gradleProperty("sdkVersion").getOrElse("0.1.0-SNAPSHOT")
    }

dependencies {
    implementation("com.miniocean404.sdk:infrastructure-environment:$sdkVersion")
    implementation("com.squareup.okhttp3:okhttp:5.5.0")
    debugImplementation("com.miniocean404.sdk:debug-kit-okhttp:$sdkVersion")
    add("qaImplementation", "com.miniocean404.sdk:debug-kit-okhttp:$sdkVersion")
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.bundles.androidx.test.runner)
    testImplementation("junit:junit:4.13.2")
}
