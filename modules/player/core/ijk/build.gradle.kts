plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.miniocean404.sdk.player.ijk"
    lint.lintConfig = rootProject.file("lint.xml")
    defaultConfig.consumerProguardFiles("consumer-rules.pro")
}

dependencies {
    api(project(":player-api"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.ijk.java)
    runtimeOnly(libs.ijk.native)
}
