import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("com.google.devtools.ksp") version "2.3.12"
}

android {
    namespace = "com.miniocean404.sdkdemo.debugkit"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    defaultConfig {
        applicationId = "com.miniocean404.sdkdemo.bootstrap"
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
    buildFeatures.compose = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        create("qa") {
            initWith(getByName("release"))
            matchingFallbacks += "debug"
            signingConfig = signingConfigs.getByName("debug")
            testProguardFiles("qa-android-test.pro")
        }
    }
    buildTypes.getByName("release").isMinifyEnabled = providers.gradleProperty("debugKitReleaseMinify").getOrElse("true").toBooleanStrict()
    listOf("debug", "qa").forEach { name ->
        sourceSets
            .getByName(name)
            .kotlin.directories
            .add("src/diagnostic/kotlin")
        buildTypes.getByName(name).manifestPlaceholders["sampleFactoryOrder"] = if (name == "qa") "100" else "-100"
        sourceSets.getByName(name).res.srcDir("src/diagnostic/res")
        sourceSets.getByName(name).manifest.srcFile("src/diagnostic/AndroidManifest.xml")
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

val sdkBinary = providers.gradleProperty("sdkMode").orNull == "binary"
val sdkVersion =
    if (sdkBinary) {
        providers
            .gradleProperty(
                "sdkVersion",
            ).get()
    } else {
        providers.gradleProperty("sdkVersion").getOrElse("0.1.0-SNAPSHOT")
    }

dependencies {
    implementation("com.miniocean404.sdk:network:$sdkVersion")
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.activity.compose)
    debugImplementation("com.miniocean404.sdk:debug-kit-ui:$sdkVersion")
    add("qaImplementation", "com.miniocean404.sdk:debug-kit-ui:$sdkVersion")
    for (variant in listOf("debug", "qa")) {
        // AndroidTest shares these classes with its target APK. Align with androidx.test.ext:junit.
        add("${variant}Implementation", "androidx.concurrent:concurrent-futures:1.2.0")
        add("${variant}Implementation", "com.miniocean404.sdk:adaptive:$sdkVersion")
        add("${variant}Implementation", libs.compose.material3)
        add("${variant}Implementation", "androidx.room3:room3-runtime:3.0.3")
        add("${variant}Implementation", "androidx.sqlite:sqlite-bundled:2.7.1")
        add("ksp${variant.replaceFirstChar(Char::uppercaseChar)}", "androidx.room3:room3-compiler:3.0.3")
    }
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    androidTestImplementation("com.squareup.okhttp3:mockwebserver3:5.5.0")
    androidTestImplementation("com.squareup.okhttp3:okhttp-tls:5.5.0")
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.uiautomator)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.bundles.androidx.test.runner)
    androidTestImplementation(libs.compose.ui.test.junit4)
}
