plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.miniocean404.sdk.debugkit.ui"
    buildFeatures.compose = true
    compileOptions.isCoreLibraryDesugaringEnabled = true
}

dependencies {
    implementation(project(":adaptive"))
    implementation(project(":shared:components"))
    implementation(libs.androidx.activity.compose)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
}
