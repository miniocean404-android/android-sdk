package com.miniocean404.sdk.shared.network

/**
 * 生成可直接粘贴到 shell 的 cURL。
 *
 * @param record 要复制的记录
 * @returns 单行 cURL 命令；失败记录也会包含当前已知的请求信息
 */
public fun buildCurl(record: NetworkRecord): String {
    val parts = mutableListOf("curl")
    if (record.method != "GET") {
        parts += listOf("-X", quoteForShell(record.method))
    }
    record.requestHeaders.forEach { header ->
        parts += listOf("-H", quoteForShell("${header.name}: ${header.value}"))
    }
    val body = record.requestBody
    if (!body.isNullOrEmpty()) {
        val bodyValue =
            if (record.requestBodyTruncated) {
                body.substringBefore("\n… 已截断")
            } else {
                body
            }
        parts += listOf("--data-raw", quoteForShell(bodyValue))
    }
    parts += quoteForShell(record.url)
    return parts.joinToString(" ")
}

/**
 * 用 POSIX 单引号转义参数，内部单引号使用 `'\\''` 连接。
 *
 * @param value 原始参数
 * @returns 可安全放进 shell 的字符串
 */
public fun quoteForShell(value: String): String {
    if (value.isEmpty()) return "''"
    return "'" + value.replace("'", "'\\''") + "'"
}
