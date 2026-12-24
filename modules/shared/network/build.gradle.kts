import com.android.build.api.variant.HostTestBuilder

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
}

android {
    defaultConfig.consumerProguardFiles("consumer-rules.pro")
    namespace = "com.miniocean404.sdk.shared.network"

    buildFeatures {
        buildConfig = true
    }
}

androidComponents {
    beforeVariants(selector().withBuildType("release")) { variant ->
        variant.hostTests.getValue(HostTestBuilder.UNIT_TEST_TYPE).enable = true
    }
}

dependencies {
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    add("debugApi", project(":debug-kit-okhttp"))
    api(project(":infrastructure-environment"))
    api(project(":infrastructure-auth"))
    api(libs.okhttp)
    testImplementation(libs.junit)
}
