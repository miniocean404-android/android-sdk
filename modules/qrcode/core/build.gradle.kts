plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.miniocean404.sdk.qrcode"
    resourcePrefix = "sdk_qrcode_"
    compileOptions.isCoreLibraryDesugaringEnabled = false
    lint.error += "NewApi"
}

dependencies {
    api(libs.androidx.lifecycle.common)
    implementation(libs.androidx.core.ktx)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mlkit.barcode)
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
}
