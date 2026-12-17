plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.miniocean404.sdk.shared.utils"
    defaultConfig.consumerProguardFiles("consumer-rules.pro")
}
