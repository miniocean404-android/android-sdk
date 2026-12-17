plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.miniocean404.sdk.player.ui.common"
    resourcePrefix = "sdk_player_common_"
    buildFeatures.compose = true
    lint.lintConfig = rootProject.file("lint.xml")
}

dependencies {
    api(project(":player-api"))
    api(platform(libs.compose.bom))
    api(libs.compose.runtime)
    api(libs.compose.ui)
    api(libs.compose.material3)
    api(libs.androidx.lifecycle.runtime.compose)
}
