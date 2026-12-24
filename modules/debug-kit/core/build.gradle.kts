plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.miniocean404.sdk.debugkit.core"
}

dependencies {
    testImplementation(libs.junit)
    implementation(libs.mmkv)
    implementation(libs.kotlinx.coroutines.core)
}
