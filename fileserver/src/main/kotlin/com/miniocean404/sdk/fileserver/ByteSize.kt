package com.miniocean404.sdk.fileserver

/**
 * 把字节数格式化为界面可读的大小。
 */
public fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = -1
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return "%.1f %s".format(value, units[unit])
}

/**
 * 解析用户输入的上传上限，支持 `4GB`、`512MB` 或纯数字字节。
 */
public fun parseByteSize(input: String): Long? {
    val text = input.trim().uppercase()
    val match = Regex("^(\\d+(?:\\.\\d+)?)\\s*(B|KB|MB|GB|TB)?$").matchEntire(text) ?: return null
    val number = match.groupValues[1].toDoubleOrNull() ?: return null
    val multiplier =
        when (match.groupValues[2]) {
            "", "B" -> 1L
            "KB" -> 1024L
            "MB" -> 1024L * 1024
            "GB" -> 1024L * 1024 * 1024
            "TB" -> 1024L * 1024 * 1024 * 1024
            else -> return null
        }
    return (number * multiplier).toLong()
}
