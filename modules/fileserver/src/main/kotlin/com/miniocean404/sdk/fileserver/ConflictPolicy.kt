package com.miniocean404.sdk.fileserver

import java.io.File

/**
 * 上传同名文件时的处理策略。
 */
public enum class ConflictPolicy {
    Overwrite,
    Rename,
    Skip,
}

/**
 * 冲突处理结果。
 */
public sealed interface ConflictResolution {
    /**
     * 可以写入的目标文件。
     */
    public data class Write(
        val file: File,
    ) : ConflictResolution

    /**
     * 按用户选择跳过，不产生写入。
     */
    public data object Skipped : ConflictResolution

    /**
     * 目标已存在且调用方尚未选择策略，需要询问用户。
     */
    public data object Conflict : ConflictResolution
}

/**
 * 根据当前目录内容决定目标文件名。
 *
 * `Rename` 使用 `名称 (1).扩展名` 递增，最多尝试 [MAX_RENAME_ATTEMPTS] 次。
 * 目标存在且没有明确策略时返回冲突，由调用方询问用户。
 *
 * @param directory 目标目录
 * @param fileName 原始文件名
 * @param policy 用户选择的冲突策略；`null` 表示尚未选择
 * @returns 可写入文件、跳过或冲突
 */
public fun resolveConflict(
    directory: File,
    fileName: String,
    policy: ConflictPolicy?,
): ConflictResolution {
    val initial = File(directory, fileName)
    if (!initial.exists()) return ConflictResolution.Write(initial)
    return when (policy) {
        null -> ConflictResolution.Conflict
        ConflictPolicy.Overwrite -> ConflictResolution.Write(initial)
        ConflictPolicy.Skip -> ConflictResolution.Skipped
        ConflictPolicy.Rename -> resolveRenamedTarget(directory, fileName)
    }
}

/**
 * 生成不冲突的递增文件名。
 *
 * @param directory 目标目录
 * @param fileName 原始文件名
 * @returns 可写入的新文件，达到上限时返回跳过
 */
public fun resolveRenamedTarget(
    directory: File,
    fileName: String,
): ConflictResolution {
    val dot = fileName.lastIndexOf('.')
    val base = if (dot > 0) fileName.substring(0, dot) else fileName
    val extension = if (dot > 0) fileName.substring(dot) else ""
    for (index in 1..MAX_RENAME_ATTEMPTS) {
        val candidate = File(directory, "$base ($index)$extension")
        if (!candidate.exists()) return ConflictResolution.Write(candidate)
    }
    return ConflictResolution.Skipped
}

/**
 * 重命名时的冲突检查：目标已存在则拒绝，避免无声覆盖。
 *
 * @param source 原条目
 * @param target 目标条目
 */
public fun canRenameTo(
    source: File,
    target: File,
): Boolean = source.exists() && !target.exists() && source.parentFile == target.parentFile

private const val MAX_RENAME_ATTEMPTS = 999
