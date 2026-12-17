plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.miniocean404.sdk.player.exo"
    lint.lintConfig = rootProject.file("lint.xml")
}

dependencies {
    api(project(":player-api"))
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
}
