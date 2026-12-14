package com.miniocean404.sdk.fileserver

import java.io.File
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * 一次路径解析的结果。
 */
public sealed interface PathResolution {
    /**
     * 路径合法，`file` 指向某个存储卷内的条目。
     */
    public data class Allowed(
        val volume: StorageVolume,
        val segments: List<String>,
        val file: File,
    ) : PathResolution

    /**
     * 路径不合法。原因只用于访问日志，不返回给浏览器。
     */
    public data class Rejected(
        val reason: RejectReason,
    ) : PathResolution
}

/**
 * 路径被拒绝的原因。日志只记录枚举，避免把用户输入原样写回。
 */
public enum class RejectReason {
    InvalidEncoding,
    Traversal,
    UnknownVolume,
    SymlinkEscape,
}

/**
 * 可对浏览器展示的存储卷。`root` 为设备上的真实目录，不通过网络暴露。
 */
public data class StorageVolume(
    val id: String,
    val label: String,
    val root: File,
)

/**
 * 把 HTTP 请求路径解码并规范化为存储卷内的相对路径。
 *
 * 规则：
 * - 只接受百分号编码后的 UTF-8，非法编码直接拒绝；
 * - 反斜杠按分隔符处理，连续分隔符折叠；
 * - 任何 `.`、`..` 段，控制字符或空段都视为越界；
 * - 解析后必须仍位于卷根目录下。
 *
 * @param rawPath 不含查询串的请求路径
 * @param volumes 当前允许的存储卷
 * @returns 合法路径及其落点，或拒绝原因
 */
public fun resolveRequestPath(
    rawPath: String,
    volumes: Collection<StorageVolume>,
): PathResolution {
    val decoded = decodePath(rawPath) ?: return PathResolution.Rejected(RejectReason.InvalidEncoding)
    val segments = splitSegments(decoded) ?: return PathResolution.Rejected(RejectReason.Traversal)
    if (segments.isEmpty()) {
        return PathResolution.Rejected(RejectReason.UnknownVolume)
    }
    val volume =
        volumes.firstOrNull { it.id == segments.first() }
            ?: return PathResolution.Rejected(RejectReason.UnknownVolume)
    val relative = segments.drop(1)
    val candidate = relative.fold(volume.root) { current, segment -> File(current, segment) }
    return if (isWithinRoot(volume.root, candidate)) {
        PathResolution.Allowed(volume, relative, candidate)
    } else {
        PathResolution.Rejected(RejectReason.Traversal)
    }
}

/**
 * 解码百分号路径并统一分隔符。
 *
 * @param rawPath 原始 URL 路径
 * @returns 解码后的路径，编码非法时返回 null
 */
public fun decodePath(rawPath: String): String? =
    try {
        URLDecoder
            .decode(rawPath.replace("+", "%2B"), StandardCharsets.UTF_8.name())
            .replace('\\', '/')
    } catch (error: IllegalArgumentException) {
        null
    }

/**
 * 把路径拆成段，拒绝空段、点段和控制字符。
 *
 * @param decodedPath 已解码的路径
 * @returns 路径段列表，非法段存在时返回 null
 */
public fun splitSegments(decodedPath: String): List<String>? {
    val normalized = decodedPath.trim('/')
    if (normalized.isEmpty()) return emptyList()
    val rawSegments = normalized.split('/')
    if (rawSegments.any { segment -> segment.isEmpty() || segment == "." || segment == ".." }) {
        return null
    }
    if (rawSegments.any { segment -> segment.any { character -> character.code < 0x20 || character.code == 0x7F } }) {
        return null
    }
    if (rawSegments.any { segment -> segment.contains(':') }) {
        return null
    }
    return rawSegments
}

/**
 * 判断文件是否仍位于根目录内部，按规范化绝对路径比较，不跟随最终符号链接。
 *
 * @param root 存储卷根目录
 * @param candidate 待检查文件
 */
public fun isWithinRoot(
    root: File,
    candidate: File,
): Boolean {
    if (!resolvesInsideRoot(root, candidate)) return false
    val rootPath = runCatching { root.canonicalFile }.getOrNull() ?: return false
    var current = candidate
    while (true) {
        if (isSymlink(current)) return false
        val parent = current.parentFile ?: break
        val canonicalParent = runCatching { parent.canonicalFile }.getOrNull() ?: return false
        if (canonicalParent == rootPath) break
        current = parent
    }
    return true
}

/**
 * 在拒绝路径逃逸时也检查符号链接，返回可用于日志的真实判定。
 *
 * @param root 存储卷根目录
 * @param candidate 待检查文件
 */
public fun resolvesInsideRoot(
    root: File,
    candidate: File,
): Boolean =
    runCatching {
        val realRoot = root.canonicalFile
        val realCandidate = candidate.canonicalFile
        realCandidate.toPath().startsWith(realRoot.toPath())
    }.getOrDefault(false)

private fun canonicalOrNull(file: File): File? = runCatching { file.canonicalFile }.getOrNull()

/**
 * 将用户输入的文件名规范化为单个合法路径段。
 *
 * 拒绝路径分隔符、`.`/`..`、控制字符和 Windows 保留字符，避免写入时跳出当前目录。
 *
 * @param rawName 浏览器提交的名称
 * @returns 合法名称；非法时返回 null
 */
public fun sanitizeEntryName(rawName: String): String? {
    val name = rawName.trim()
    if (name.isEmpty() || name == "." || name == "..") return null
    if (name.length > 255) return null
    if (name.any { character ->
            character.code < 0x20 ||
                character.code == 0x7F ||
                character in "\\/:*?\"<>|"
        }
    ) {
        return null
    }
    if (name.endsWith('.') || name.endsWith(' ')) return null
    return name
}
