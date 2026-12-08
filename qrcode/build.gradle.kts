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
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
}
