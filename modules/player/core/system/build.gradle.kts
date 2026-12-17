plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.miniocean404.sdk.player.system"
    lint.lintConfig = rootProject.file("lint.xml")
}

dependencies {
    api(project(":player-api"))
}
