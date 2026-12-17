import org.gradle.api.tasks.testing.Test

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.miniocean404.sdk.player.ui"
    resourcePrefix = "sdk_player_ui_"
    buildFeatures.compose = true
    compileOptions.isCoreLibraryDesugaringEnabled = true
    lint.lintConfig = rootProject.file("lint.xml")
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
    testOptions {
        animationsDisabled = true
        unitTests.isIncludeAndroidResources = true
    }
}

androidComponents.onVariants { variant ->
    variant.deviceTests.values.forEach { test ->
        // Cling JAR 声明了 CDI 容器，Android 设备测试不启动 CDI。
        test.packaging.resources.excludes
            .add("META-INF/beans.xml")
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

dependencies {
    api(project(":player"))
    api(platform(libs.compose.bom))
    api(libs.compose.runtime)
    api(libs.compose.ui)
    api(libs.compose.ui.graphics)
    api(libs.compose.material3)
    api(libs.androidx.activity.compose)
    api(libs.media3.ui)
    api(libs.material.kolor)
    api(libs.kotlinx.coroutines.android)

    implementation(project(":adaptive"))
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.capsule)
    implementation(libs.cling.core)
    implementation(libs.coil.compose)
    implementation(libs.commons.io)
    implementation(libs.compose.animation)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.jsoup)
    implementation(libs.juniversalchardet)
    // Cling 的字节码引用 javax.inject.Inject，其 CDI API 依赖的 scope 为 provided。
    runtimeOnly(libs.javax.inject)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    testImplementation(platform(libs.junit5.bom))
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test.junit4)
    testRuntimeOnly(libs.junit5.platform.launcher)
    testRuntimeOnly(libs.junit5.vintage.engine)

    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.compose.ui.test.junit4)
}
