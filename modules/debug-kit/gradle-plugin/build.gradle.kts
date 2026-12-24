plugins {
    `java-gradle-plugin`
    `maven-publish`
}

group = "com.miniocean404.sdk"
version = providers.gradleProperty("sdkVersion").getOrElse("0.1.0-SNAPSHOT")

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    compileOnly("com.android.tools.build:gradle-api:${libs.versions.agp.get()}")
    testImplementation("com.android.tools.build:gradle-api:${libs.versions.agp.get()}")
    testImplementation("com.squareup.okhttp3:okhttp:${libs.versions.okhttp.get()}")
    testImplementation(libs.junit)
}

gradlePlugin {
    plugins {
        create("capture") {
            id = "com.miniocean404.sdk.debugkit.capture"
            implementationClass = "com.miniocean404.sdk.debugkit.gradle.CapturePlugin"
        }
    }
}

providers.gradleProperty("sdkRepository").orNull?.let { sdkRepository ->
    publishing.repositories.maven {
        name = "sdk"
        url = file(sdkRepository).toURI()
    }
}
