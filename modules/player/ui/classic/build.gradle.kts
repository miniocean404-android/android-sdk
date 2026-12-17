plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.miniocean404.sdk.player.ui.classic"
    resourcePrefix = "sdk_player_classic_"
    buildFeatures.compose = true
    lint.lintConfig = rootProject.file("lint.xml")
}

dependencies {
    api(project(":player-ui-common"))
    implementation(project(":adaptive"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.compose.animation)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material.icons.extended)

    testImplementation(libs.junit)
}
