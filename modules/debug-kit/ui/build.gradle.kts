plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.miniocean404.sdk.debugkit.ui"
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    buildFeatures.compose = true
    compileOptions.isCoreLibraryDesugaringEnabled = true
}

dependencies {
    api(project(":debug-kit-environment"))
    api(project(":debug-kit-okhttp"))
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    api(platform(libs.compose.bom))
    api(libs.compose.runtime)
    implementation(project(":debug-kit-core"))
    implementation(libs.kotlinx.serialization.json)
    implementation(project(":adaptive"))
    implementation(project(":shared:components"))
    implementation(libs.androidx.activity.compose)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.uiautomator)
    androidTestImplementation(libs.compose.ui.test.junit4)
}
