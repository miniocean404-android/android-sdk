plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
}

android {
    defaultConfig.consumerProguardFiles("consumer-rules.pro")
    namespace = "com.miniocean404.sdk.shizuku"
}

dependencies {
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.runtime)
    implementation(libs.shizuku)
    implementation(libs.shizuku.provider)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
}
