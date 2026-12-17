import com.android.build.api.dsl.LibraryExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidExtension

buildscript {
    dependencies {
        // 与消费应用的内置 Kotlin 使用同一编译器版本。
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

val sdkVersion = providers.gradleProperty("sdkVersion").orElse("0.1.0-SNAPSHOT")
val sdkRepository = providers.gradleProperty("sdkRepository").map { file(it) }

subprojects {
    group = "com.miniocean404.sdk"
    version = sdkVersion.get()

    pluginManager.withPlugin("com.android.library") {
        pluginManager.apply("maven-publish")
        // 网络记录依赖库的 BuildConfig.DEBUG，二进制接入也要匹配宿主构建类型。
        val componentName = if (path == ":shared:network") "networkVariants" else "release"

        extensions.configure<LibraryExtension> {
            compileSdk =
                libs.versions.compileSdk
                    .get()
                    .toInt()
            defaultConfig.minSdk =
                libs.versions.minSdk
                    .get()
                    .toInt()
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            if (componentName == "release") {
                publishing.singleVariant(componentName) { withSourcesJar() }
            } else {
                publishing.multipleVariants(componentName) {
                    includeBuildTypeValues("debug", "release")
                    withSourcesJar()
                }
            }
        }

        extensions.configure<KotlinAndroidExtension> {
            jvmToolchain(
                libs.versions.java
                    .get()
                    .toInt(),
            )
            compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
            explicitApi()
        }

        extensions.configure<PublishingExtension> {
            publications.register<MavenPublication>("release") {
                artifactId = project.name
                pom {
                    licenses {
                        license {
                            name = "GNU Affero General Public License v3.0 only"
                            url = "https://www.gnu.org/licenses/agpl-3.0.html"
                        }
                    }
                }
            }
            if (sdkRepository.isPresent) {
                repositories.maven {
                    name = "sdk"
                    url = sdkRepository.get().toURI()
                }
            }
        }
        afterEvaluate {
            extensions.configure<PublishingExtension> {
                publications.named<MavenPublication>("release") {
                    from(components[componentName])
                }
            }
        }
    }
}

val ktlintDependencies = configurations.dependencyScope("ktlintDependencies")
val ktlintClasspath =
    configurations.resolvable("ktlintClasspath") {
        extendsFrom(ktlintDependencies.get())
        attributes.attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.SHADOWED))
    }

dependencies {
    add(ktlintDependencies.name, libs.ktlint.cli)
}

val ktlintSources =
    listOf(
        "*.gradle.kts",
        "modules/*/*.gradle.kts",
        "modules/*/src/**/*.kt",
        "modules/*/*/*.gradle.kts",
        "modules/*/*/src/**/*.kt",
        "modules/player/*/*/*.gradle.kts",
        "modules/player/*/*/src/**/*.kt",
        "samples/*.gradle.kts",
        "samples/*/*.gradle.kts",
        "samples/*/src/**/*.kt",
        "!**/.scratch/**",
    )

mapOf("ktlintCheck" to emptyList(), "ktlintFormat" to listOf("--format")).forEach { (taskName, options) ->
    tasks.register<JavaExec>(taskName) {
        group = "verification"
        description = if (options.isEmpty()) "检查 Kotlin 源码和 Gradle 脚本格式。" else "格式化 Kotlin 源码和 Gradle 脚本。"
        classpath = ktlintClasspath.get()
        mainClass.set("com.pinterest.ktlint.Main")
        args(options + "--relative" + ktlintSources)
    }
}
