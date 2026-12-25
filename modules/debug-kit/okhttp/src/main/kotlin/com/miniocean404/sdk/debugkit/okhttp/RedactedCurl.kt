package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.network.MAX_BODY_LIMIT_BYTES
import com.miniocean404.sdk.debugkit.core.network.NetworkRecord

private val curlManagedHeaders = setOf("host", "content-length", "transfer-encoding", "connection", "accept-encoding")

public fun buildRedactedCurl(record: NetworkRecord): String {
    val parts = mutableListOf("curl")
    if (record.method != "GET") {
        parts += listOf("-X", shellQuote(NetworkRedaction.text(record.method)))
    }
    for (header in NetworkRedaction.headers(record.requestHeaders)) {
        if (header.name.lowercase() in curlManagedHeaders) continue
        parts += listOf("-H", shellQuote("${header.name}: ${header.value}"))
    }
    if (!record.requestBodyTruncated) {
        val type = record.requestHeaders.firstOrNull { it.name.equals("Content-Type", ignoreCase = true) }?.value
        val body = NetworkRedaction.body(record.requestBody, type, MAX_BODY_LIMIT_BYTES)
        if (!body.isNullOrEmpty() && !body.startsWith("[omitted:")) parts += listOf("--data-raw", shellQuote(body))
    }
    parts += listOf("--", shellQuote(NetworkRedaction.url(record.url)))
    return parts.joinToString(" ")
}

private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
