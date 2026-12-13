plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.miniocean404.sdk.adaptive"
    resourcePrefix = "sdk_adaptive_"
    buildFeatures.compose = true
    compileOptions.isCoreLibraryDesugaringEnabled = false
    lint.error += "NewApi"
}

dependencies {
    api(platform(libs.compose.bom))
    api(libs.compose.foundation.layout)
    api(libs.compose.runtime)
    api(libs.compose.ui)
    api(libs.compose.ui.unit)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.window.core)
    implementation(libs.androidx.window.layout)
    testImplementation(libs.junit)
}
