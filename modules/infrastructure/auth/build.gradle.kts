plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.miniocean404.sdk.infrastructure.auth"
}

dependencies {
    api(project(":infrastructure-environment"))
    testImplementation(libs.junit)
}
