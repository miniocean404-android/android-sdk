plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.miniocean404.sdk.infrastructure.storage"
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
}

dependencies {
    api(project(":infrastructure-environment"))
    implementation(libs.kotlinx.coroutines.core)
    androidTestImplementation(libs.room3.runtime)
    androidTestImplementation(libs.androidx.sqlite.bundled)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    add("kspAndroidTest", libs.room3.compiler)
    testImplementation(libs.junit)
}
