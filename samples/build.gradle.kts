import com.android.build.api.artifact.ScopedArtifact
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.api.variant.DeviceTestBuilder
import com.android.build.api.variant.ScopedArtifacts
import com.android.tools.r8.tracereferences.TraceReferences
import com.android.tools.r8.tracereferences.TraceReferencesCommand
import com.android.tools.r8.tracereferences.TraceReferencesKeepRules
import java.io.InputStream
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

buildscript {
    dependencies {
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

abstract class GenerateReleaseDeviceTestKeepRules : DefaultTask() {
    @get:Classpath
    abstract val applicationJars: ListProperty<RegularFile>

    @get:Classpath
    abstract val applicationDirectories: ListProperty<Directory>

    @get:Classpath
    abstract val deviceTestJars: ListProperty<RegularFile>

    @get:Classpath
    abstract val deviceTestDirectories: ListProperty<Directory>

    @get:Classpath
    abstract val bootClasspath: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val rulesDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val app = temporaryDir.resolve("application.jar")
        val test = temporaryDir.resolve("device-test.jar")
        val appClasses =
            writeClasses(
                app,
                applicationJars.get(),
                applicationDirectories.get(),
                emptySet(),
            )
        // AndroidTest APK 与目标 APK 共用的类由目标 APK 提供，测试输入只保留其余类。
        writeClasses(test, deviceTestJars.get(), deviceTestDirectories.get(), appClasses)

        val output = rulesDirectory.file("device-test.keep").get().asFile
        output.parentFile.mkdirs()
        val command =
            TraceReferencesCommand
                .builder()
                .addLibraryFiles(bootClasspath.files.map(File::toPath))
                .addTargetFiles(app.toPath())
                .addSourceFiles(test.toPath())
                .setConsumer(TraceReferencesKeepRules.builder().setOutputPath(output.toPath()).build())
                .build()

        val executor = Executors.newSingleThreadExecutor()
        try {
            TraceReferences.run(command, executor)
        } finally {
            executor.shutdown()
        }

        // 设备测试保留了 Kotlin 门面的包级父类，整个继承链仍须处于原包。
        output.appendText("\n-keeppackagenames kotlin.collections.CollectionsKt*,kotlin.text.StringsKt*\n")
    }

    private fun writeClasses(
        archive: File,
        jars: List<RegularFile>,
        directories: List<Directory>,
        excludedClasses: Set<String>,
    ): Set<String> {
        val entries = mutableSetOf<String>()
        ZipOutputStream(archive.outputStream().buffered()).use { output ->
            fun writeClass(
                name: String,
                open: () -> InputStream,
            ) {
                if (name.endsWith(".class") && name != "module-info.class" &&
                    !name.startsWith("META-INF/") && name !in excludedClasses && entries.add(name)
                ) {
                    output.putNextEntry(ZipEntry(name))
                    open().use { it.copyTo(output) }
                    output.closeEntry()
                }
            }

            for (directory in directories) {
                val root = directory.asFile
                for (file in root.walkTopDown().filter { it.isFile }) {
                    writeClass(file.relativeTo(root).invariantSeparatorsPath) { file.inputStream() }
                }
            }
            for (jar in jars) {
                ZipFile(jar.asFile).use { input ->
                    for (entry in input.entries()) {
                        writeClass(entry.name) { input.getInputStream(entry) }
                    }
                }
            }
        }
        check(entries.isNotEmpty()) { "无法生成设备测试保留规则，${archive.name} 没有可分析的类。" }
        return entries
    }
}

val qaDemos = listOfNotNull(project(":debug-kit-demo"), project(":custom-okhttp-demo"), findProject(":asm-okhttp-demo"))
val releaseDemos = listOf(project(":qrcode-demo"), project(":adaptive-demo"), project(":player-ui-demo"))
(releaseDemos + qaDemos).forEach { demo ->
    demo.pluginManager.withPlugin("com.android.application") {
        val androidComponents = demo.extensions.getByType<ApplicationAndroidComponentsExtension>()
        val testedType = if (demo in qaDemos) "qa" else "release"
        androidComponents.onVariants(androidComponents.selector().withBuildType(testedType)) { variant ->
            val deviceTest = variant.deviceTests[DeviceTestBuilder.ANDROID_TEST_TYPE] ?: return@onVariants
            val taskName = "generate${testedType.replaceFirstChar(Char::uppercaseChar)}DeviceTestKeepRules"
            val trace =
                demo.tasks.register<GenerateReleaseDeviceTestKeepRules>(taskName) {
                    bootClasspath.from(androidComponents.sdkComponents.bootClasspath)
                }

            variant.artifacts.forScope(ScopedArtifacts.Scope.ALL).use(trace).toGet(
                ScopedArtifact.CLASSES,
                GenerateReleaseDeviceTestKeepRules::applicationJars,
                GenerateReleaseDeviceTestKeepRules::applicationDirectories,
            )
            deviceTest.artifacts.forScope(ScopedArtifacts.Scope.ALL).use(trace).toGet(
                ScopedArtifact.CLASSES,
                GenerateReleaseDeviceTestKeepRules::deviceTestJars,
                GenerateReleaseDeviceTestKeepRules::deviceTestDirectories,
            )
            requireNotNull(variant.sources.keepRules).addGeneratedSourceDirectory(
                trace,
                GenerateReleaseDeviceTestKeepRules::rulesDirectory,
            )
        }
    }
}
