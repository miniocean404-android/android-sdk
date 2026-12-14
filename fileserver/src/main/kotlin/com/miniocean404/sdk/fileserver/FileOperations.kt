package com.miniocean404.sdk.fileserver

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 目录条目快照，供 Web 列表展示。
 */
public data class FileEntry(
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val modifiedMillis: Long,
)

/**
 * 读取目录条目，不跟随符号链接。
 *
 * @param directory 已校验的目录
 * @returns 目录内容；不可读时抛出带上下文的异常
 */
public fun listDirectory(directory: File): List<FileEntry> {
    if (!directory.isDirectory) throw IOException("不是目录：${directory.name}")
    val children = directory.listFiles() ?: throw IOException("无法读取目录：${directory.name}")
    return children
        .filterNot { isSymlink(it) || isUploadTempName(it.name) }
        .map { file ->
            FileEntry(
                name = file.name,
                isDirectory = file.isDirectory,
                sizeBytes = if (file.isFile) file.length() else 0,
                modifiedMillis = file.lastModified(),
            )
        }.sortedWith(compareByDescending<FileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
}

/**
 * 创建目录。目标已存在时返回失败，避免把“已存在”误报为成功。
 *
 * @param parent 已校验的父目录
 * @param name 用户提交的目录名
 */
public fun createDirectory(
    parent: File,
    name: String,
): File {
    val safeName = sanitizeEntryName(name) ?: throw IllegalArgumentException("目录名非法")
    val target = File(parent, safeName)
    if (target.exists()) throw IOException("同名条目已存在")
    if (!target.mkdir()) throw IOException("创建目录失败")
    return target
}

/**
 * 删除条目。目录递归删除，符号链接只删除链接本身。
 *
 * @param file 已校验的条目
 */
public fun deleteEntry(file: File) {
    if (!file.exists()) throw IOException("条目已不存在")
    if (isSymlink(file)) {
        if (!file.delete()) throw IOException("删除符号链接失败")
        return
    }
    if (file.isDirectory) {
        val children = file.listFiles() ?: throw IOException("无法读取待删除目录")
        children.forEach(::deleteEntry)
    }
    if (!file.delete()) throw IOException("删除失败")
}

/**
 * 批量删除，逐项返回成功或失败，避免一项失败吞掉其余结果。
 *
 * @param targets 已校验的条目
 * @returns 每个条目的结果
 */
public fun deleteEntries(targets: List<File>): List<OperationResult> =
    targets.map { file ->
        runCatching { deleteEntry(file) }
            .fold(
                onSuccess = { OperationResult(file.name, success = true, message = "已删除") },
                onFailure = { error -> OperationResult(file.name, success = false, message = error.message ?: "删除失败") },
            )
    }

/**
 * 重命名条目。拒绝替换已有目标。
 *
 * @param source 已校验的原条目
 * @param newName 用户输入的新名称
 */
public fun renameEntry(
    source: File,
    newName: String,
): File {
    val safeName = sanitizeEntryName(newName) ?: throw IllegalArgumentException("名称非法")
    val target = File(source.parentFile, safeName)
    if (!canRenameTo(source, target)) throw IOException("目标名称已存在或不在同一目录")
    if (isSymlink(source)) throw IOException("不支持重命名符号链接")
    if (!source.renameTo(target)) throw IOException("重命名失败")
    return target
}

/**
 * 复制上传流到临时文件，成功后再原子移动到目标。中断时删除临时文件。
 *
 * @param source 请求体流
 * @param targetDirectory 目标目录
 * @param fileName 最终文件名
 * @param maxBytes 单文件上限
 * @param declaredLength Content-Length；未知时传 -1
 * @returns 写入后的目标文件与字节数
 */
public fun receiveUpload(
    source: java.io.InputStream,
    targetDirectory: File,
    fileName: String,
    maxBytes: Long,
    declaredLength: Long,
    replaceExisting: Boolean = false,
): UploadResult {
    if (declaredLength > maxBytes) return UploadResult.TooLarge(declaredLength)
    val temp =
        runCatching { File.createTempFile(UPLOAD_TEMP_PREFIX, UPLOAD_TEMP_SUFFIX, targetDirectory) }
            .getOrElse { error -> return UploadResult.Failed("无法创建临时文件：${error.message ?: "目录不可写"}") }
    var written = 0L
    try {
        temp.outputStream().buffered().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var remaining = declaredLength
            while (declaredLength < 0 || remaining > 0) {
                val requested = if (remaining < 0) buffer.size else minOf(buffer.size.toLong(), remaining).toInt()
                val read = source.read(buffer, 0, requested)
                if (read < 0) {
                    if (declaredLength >= 0 && remaining > 0) {
                        throw IOException("连接提前关闭，还缺 $remaining 字节")
                    }
                    break
                }
                if (read == 0) continue
                if (written + read > maxBytes) {
                    throw UploadTooLargeException(written + read)
                }
                written += read
                output.write(buffer, 0, read)
                if (declaredLength >= 0) remaining -= read
            }
        }
    } catch (error: UploadTooLargeException) {
        temp.delete()
        return UploadResult.TooLarge(error.totalBytes)
    } catch (error: IOException) {
        temp.delete()
        return UploadResult.Failed("上传中断：${error.message ?: "连接关闭"}")
    }
    return try {
        val target = File(targetDirectory, fileName)
        val options =
            if (replaceExisting) {
                arrayOf(StandardCopyOption.REPLACE_EXISTING)
            } else {
                emptyArray()
            }
        Files.move(temp.toPath(), target.toPath(), *options)
        UploadResult.Written(target, written)
    } catch (error: java.nio.file.FileAlreadyExistsException) {
        temp.delete()
        UploadResult.Failed("目标文件已发生变化，请刷新目录后重试")
    } catch (error: IOException) {
        temp.delete()
        UploadResult.Failed("写入目标失败：${error.message ?: "未知错误"}")
    }
}

/**
 * 上传结果。
 */
public sealed interface UploadResult {
    public data class Written(
        val file: File,
        val bytes: Long,
    ) : UploadResult

    public data class TooLarge(
        val bytes: Long,
    ) : UploadResult

    public data class Failed(
        val message: String,
    ) : UploadResult
}

/**
 * 单项操作结果，允许批量操作分别反馈。
 */
public data class OperationResult(
    val name: String,
    val success: Boolean,
    val message: String,
)

/**
 * 判断条目是否为符号链接。
 */
public fun isSymlink(file: File): Boolean = runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

private class UploadTooLargeException(
    val totalBytes: Long,
) : IOException("上传超过单文件上限")

private fun isUploadTempName(name: String): Boolean = name.startsWith(UPLOAD_TEMP_PREFIX) && name.endsWith(UPLOAD_TEMP_SUFFIX)

private const val UPLOAD_TEMP_PREFIX = ".minitool-upload-"
private const val UPLOAD_TEMP_SUFFIX = ".part"

/**
 * 判断文件是否可按媒体类型预览。
 */
public fun previewKind(fileName: String): String? {
    val extension = fileName.substringAfterLast('.', "").lowercase()
    return when (extension) {
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "avif" -> "image"
        "mp4", "m4v", "webm", "mkv", "mov", "3gp" -> "video"
        "mp3", "m4a", "aac", "wav", "ogg", "flac", "opus" -> "audio"
        "txt", "md", "json", "xml", "csv", "log" -> "text"
        else -> null
    }
}

/**
 * 根据扩展名返回 MIME 类型。
 */
public fun mimeTypeFor(fileName: String): String =
    when (fileName.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "js", "mjs" -> "text/javascript; charset=utf-8"
        "json" -> "application/json; charset=utf-8"
        "txt", "md", "log", "csv" -> "text/plain; charset=utf-8"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "avif" -> "image/avif"
        "bmp" -> "image/bmp"
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "3gp" -> "video/3gpp"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "wav" -> "audio/wav"
        "ogg", "opus" -> "audio/ogg"
        "flac" -> "audio/flac"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }
