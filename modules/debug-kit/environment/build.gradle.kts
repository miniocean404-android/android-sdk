plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    namespace = "com.miniocean404.sdk.debugkit.environment"
    buildFeatures.compose = true
}

dependencies {
    api(project(":infrastructure-environment"))
    api(project(":infrastructure-storage"))
    implementation(project(":debug-kit-core"))
    implementation(project(":adaptive"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.serialization.json)
    api(libs.kotlinx.coroutines.android)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.junit)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
