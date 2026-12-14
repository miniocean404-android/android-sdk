plugins {
    alias(libs.plugins.android.library)
}

android {
    compileOptions.isCoreLibraryDesugaringEnabled = true
    defaultConfig.consumerProguardFiles("consumer-rules.pro")
    namespace = "com.miniocean404.sdk.fileserver"
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    api(libs.nanohttpd)
    testImplementation(libs.junit)
}
