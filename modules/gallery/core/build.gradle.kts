import org.gradle.api.tasks.testing.Test

plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.miniocean404.sdk.gallery"
    sourceSets.getByName("test").resources.srcDir(rootProject.file("modules/player/core/advanced/src/androidTest/assets"))
}

tasks.withType<Test>().configureEach {
    // Robolectric 关闭 ParcelFileDescriptor 时需要访问 FileDescriptor.fd。
    jvmArgs("--add-opens=java.base/java.io=ALL-UNNAMED")
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
