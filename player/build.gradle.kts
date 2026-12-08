plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.miniocean404.sdk.player"
    resourcePrefix = "sdk_player_"
    lint.lintConfig = rootProject.file("lint.xml")

    compileOptions.isCoreLibraryDesugaringEnabled = true
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
    testOptions.animationsDisabled = true
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

dependencies {
    api(libs.media3.exoplayer)
    api(libs.media3.datasource)
    api(libs.danmaku.flame.master)
    api(libs.okhttp)
    api(libs.kotlinx.coroutines.core)

    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.rtsp)
    implementation(libs.media3.datasource.rtmp)
    implementation(libs.media3.database)
    implementation(libs.media3.effect)
    implementation(libs.media3.ffmpeg.decoder)
    implementation(libs.coil.base)
    implementation(libs.okhttp.dnsoverhttps)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.android)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.junit5.bom))
    testRuntimeOnly(libs.junit5.platform.launcher)
    testRuntimeOnly(libs.junit5.vintage.engine)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
