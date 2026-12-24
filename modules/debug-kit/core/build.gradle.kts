plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.miniocean404.sdk.debugkit.core"
}

dependencies {
    testImplementation(libs.junit)
    implementation(libs.mmkv)
    implementation(libs.okhttp)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
}
