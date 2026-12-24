import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.miniocean404.sdkdemo.debugkit"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig {
        applicationId = "com.miniocean404.sdkdemo.bootstrap"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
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
        }
    }
    buildTypes.getByName("release").isMinifyEnabled = providers.gradleProperty("debugKitReleaseMinify").getOrElse("true").toBooleanStrict()
    listOf("debug", "qa").forEach { name ->
        sourceSets.getByName(name).kotlin.directories.add("src/diagnostic/kotlin")
        sourceSets.getByName(name).manifest.srcFile("src/diagnostic/AndroidManifest.xml")
    }
    testBuildType = providers.gradleProperty("debugKitTestBuildType").getOrElse("debug")
}

kotlin {
    jvmToolchain(libs.versions.java.get().toInt())
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

val sdkBinary = providers.gradleProperty("sdkMode").orNull == "binary"
val sdkVersion = if (sdkBinary) providers.gradleProperty("sdkVersion").get() else providers.gradleProperty("sdkVersion").getOrElse("0.1.0-SNAPSHOT")

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.activity.compose)
    debugImplementation("com.miniocean404.sdk:debug-kit-ui:$sdkVersion")
    add("qaImplementation", "com.miniocean404.sdk:debug-kit-ui:$sdkVersion")
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.uiautomator)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.bundles.androidx.test.runner)
    androidTestImplementation(libs.compose.ui.test.junit4)
}
