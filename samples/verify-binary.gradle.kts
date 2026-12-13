import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.artifacts.result.UnresolvedDependencyResult
import org.gradle.api.artifacts.type.ArtifactTypeDefinition
import java.security.MessageDigest
import java.util.Properties

val sdkGroup = "com.miniocean404.sdk"
val sdkVersion = providers.gradleProperty("sdkVersion").get()
val sdkSourceCommit = providers.gradleProperty("sdkSourceCommit")
val sdkRepository = rootProject.file(providers.gradleProperty("sdkRepository").get())
val sdkMetadata = providers.gradleProperty("sdkMetadata").getOrElse("gradle")
val evidenceFile = layout.buildDirectory.file("reports/sdk-binary/$sdkMetadata.txt")
val classpathNames = listOf("releaseCompileClasspath", "releaseRuntimeClasspath")
val directSdkModule = project.name.removeSuffix("-demo")

tasks.register("verifySdkBinary") {
    group = "verification"
    description = "核对独立 Release 宿主实际解析的 SDK 制品和发布清单。"
    notCompatibleWithConfigurationCache("验收任务读取 Gradle 的解析组件、变体和原始 AAR。")
    doLast {
        val report = evidenceFile.get().asFile
        check(!report.exists() || report.delete()) { "无法清理上次验收报告：$report" }
        val receiptFile = sdkRepository.resolve("sdk-publication.properties")
        val receipt = Properties().apply { receiptFile.inputStream().use { load(it) } }
        check(receipt.getProperty("group") == sdkGroup && receipt.getProperty("version") == sdkVersion) {
            "发布清单 ${receiptFile.absolutePath} 不匹配 $sdkGroup:$sdkVersion。"
        }
        val expectedCommit = sdkSourceCommit.orNull
        check(expectedCommit != null && expectedCommit.matches(Regex("[0-9a-f]{40}([0-9a-f]{24})?"))) {
            "请用 -PsdkSourceCommit 传入从候选检出独立取得的完整 Git SHA。"
        }
        val sourceCommit = receipt.getProperty("sourceCommit")
        check(sourceCommit == expectedCommit) {
            "发布清单的生产提交不符：$receiptFile，预期 $expectedCommit，实际 $sourceCommit。"
        }

        val lines = mutableListOf("预期提交 $expectedCommit", "生产提交 $sourceCommit", "候选仓库 ${sdkRepository.absolutePath}", "元数据模式 $sdkMetadata")
        val metadataExtension = if (sdkMetadata == "pom") "pom" else "module"
        for (classpathName in classpathNames) {
            val configuration = configurations.getByName(classpathName)
            val resolution = configuration.incoming.resolutionResult
            val expectedModules =
                when {
                    directSdkModule != "player-ui" -> setOf(directSdkModule)
                    classpathName == "releaseRuntimeClasspath" -> setOf("player-ui", "player", "adaptive")
                    else -> setOf("player-ui", "player")
                }
            val directSdkModules =
                resolution.root.dependencies
                    .filterIsInstance<ResolvedDependencyResult>()
                    .mapNotNull { it.selected.moduleVersion }
                    .filter { it.group == sdkGroup }
                    .map { it.name }
                    .toSet()
            check(directSdkModules == setOf(directSdkModule)) {
                "$classpathName 直接依赖 SDK $directSdkModules，预期只声明 $directSdkModule。"
            }
            lines += ""
            lines += "配置 $classpathName"
            lines += "直接 SDK 依赖 $directSdkModules"
            for (edge in resolution.allDependencies) {
                when (edge) {
                    is UnresolvedDependencyResult -> {
                        throw GradleException("无法解析 ${edge.attempted.displayName}", edge.failure)
                    }

                    is ResolvedDependencyResult -> {
                        lines += "${edge.from.id.displayName} -> ${edge.selected.id.displayName} (${edge.resolvedVariant.displayName})"
                    }
                }
            }
            val sdkComponents = resolution.allComponents.filter { it.moduleVersion?.group == sdkGroup }
            val actualModules = sdkComponents.mapNotNull { it.moduleVersion?.name }.toSet()
            check(actualModules == expectedModules) {
                "$classpathName 解析的 SDK 模块为 $actualModules，预期 $expectedModules。"
            }
            lines += "解析的 SDK 模块 $actualModules"
            val moduleIds =
                sdkComponents
                    .map { component ->
                        val id = component.id
                        check(id is ModuleComponentIdentifier && id.version == sdkVersion) {
                            "$classpathName 解析到 ${id.displayName}，预期为版本 $sdkVersion 的 ModuleComponentIdentifier。"
                        }
                        for (variant in component.variants) {
                            lines += "ModuleComponentIdentifier ${id.displayName} ${variant.displayName} ${variant.attributes}"
                        }
                        id
                    }.toSet()

            val artifacts =
                configuration.incoming
                    .artifactView {
                        componentFilter { it in moduleIds }
                        attributes.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "aar")
                    }.artifacts.artifacts
            check(artifacts.map { it.id.componentIdentifier }.toSet() == moduleIds) {
                "$classpathName 未为所有 SDK 组件解析到 AAR：$moduleIds"
            }

            for (artifact in artifacts) {
                val id = artifact.id.componentIdentifier as ModuleComponentIdentifier
                val aar = artifact.file
                check(aar.extension == "aar") { "${id.displayName} 解析到的文件不是 AAR：$aar" }
                val relativeMetadata = receipt.getProperty("${id.module}.$metadataExtension.path").orEmpty()
                val expectedMetadata = "${sdkGroup.replace('.', '/')}/${id.module}/$sdkVersion/${id.module}-$sdkVersion.$metadataExtension"
                check(relativeMetadata == expectedMetadata) {
                    "发布清单的 ${id.displayName} 元数据路径不符：$relativeMetadata，预期 $expectedMetadata"
                }
                // Gradle 只允许候选仓库的这个元数据来源。读取路径可与隔离缓存的解析日志交叉核对。
                val metadata = sdkRepository.resolve(relativeMetadata)
                for ((extension, file) in listOf("aar" to aar, metadataExtension to metadata)) {
                    val sha256 = sha256(file)
                    val expected = receipt.getProperty("${id.module}.$extension.sha256")
                    check(expected == sha256) {
                        "${id.displayName} 的 $extension SHA-256 不符：$file，预期 $expected，实际 $sha256"
                    }
                    lines += "${id.displayName} $extension $sha256 ${file.absolutePath}"
                }
            }
        }
        report.parentFile.mkdirs()
        report.writeText(lines.joinToString("\n", postfix = "\n"))
        logger.lifecycle("SDK 二进制验收证据：${report.absolutePath}")
    }
}

fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(8192)
        var count = input.read(buffer)
        while (count != -1) {
            digest.update(buffer, 0, count)
            count = input.read(buffer)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
