import com.android.build.api.variant.HostTestBuilder

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
}

android {
    defaultConfig.consumerProguardFiles("consumer-rules.pro")
    namespace = "com.miniocean404.sdk.shared.network"
}

androidComponents {
    beforeVariants(selector().withBuildType("release")) { variant ->
        variant.hostTests.getValue(HostTestBuilder.UNIT_TEST_TYPE).enable = true
    }
}

dependencies {
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    add("debugImplementation", project(":debug-kit-okhttp"))
    add("debugImplementation", libs.kotlinx.coroutines.core)
    api(project(":infrastructure-environment"))
    api(project(":infrastructure-auth"))
    api(libs.okhttp)
    testImplementation(libs.junit)
}
