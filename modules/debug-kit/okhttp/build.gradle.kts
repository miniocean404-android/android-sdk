plugins {
    alias(libs.plugins.android.library)
}

android {
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    namespace = "com.miniocean404.sdk.debugkit.okhttp"
}

dependencies {
    api(project(":debug-kit-core"))
    api(libs.okhttp)
    implementation(project(":infrastructure-environment"))
    implementation(libs.kotlinx.serialization.json)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    testImplementation(libs.junit)
    testImplementation(project(":shared:network"))
    testImplementation(libs.mockwebserver)
}
