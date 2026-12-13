import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.miniocean404.sdkdemo.playerui"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    defaultConfig {
        applicationId = "com.miniocean404.sdkdemo.playerui"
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
        isCoreLibraryDesugaringEnabled = true
    }
    packaging.resources.excludes += "META-INF/beans.xml"
    buildTypes {
        getByName("release") {
            applicationIdSuffix = ".sharecheck"
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
        }
    }
    testBuildType = "release"
    lint.error += "NewApi"
}

androidComponents.onVariants { variant ->
    // Cling JAR 声明了 CDI 容器，Android 应用和设备测试均不启动 CDI。
    variant.deviceTests.values.forEach { test ->
        test.packaging.resources.excludes
            .add("META-INF/beans.xml")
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

val sdkBinary = providers.gradleProperty("sdkMode").orNull == "binary"
val sdkVersion =
    if (sdkBinary) {
        providers.gradleProperty("sdkVersion").orNull?.takeIf { it.isNotBlank() }
            ?: error("请用 -PsdkVersion 指定本轮候选的固定版本。")
    } else {
        providers.gradleProperty("sdkVersion").getOrElse("0.1.0-SNAPSHOT")
    }

dependencies {
    implementation("com.miniocean404.sdk:player-ui:$sdkVersion")
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    // AGP 要求 Release 应用与设备测试解析到同版 Error Prone 注解。
    add("releaseRuntimeOnly", libs.error.prone.annotations)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.bundles.androidx.test.runner)
    androidTestImplementation(libs.compose.ui.test.junit4)
}

if (sdkBinary) {
    apply(from = rootProject.file("verify-binary.gradle.kts"))
}
