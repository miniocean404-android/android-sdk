package com.miniocean404.sdk.fileserver

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.InputStream

/**
 * 区间请求解析结果。
 */
public sealed interface RangeResult {
    public data class Satisfiable(
        val start: Long,
        val endInclusive: Long,
    ) : RangeResult

    public data object Unsatisfiable : RangeResult

    public data object NotRequested : RangeResult
}

/**
 * 解析单区间 `Range: bytes=start-end`，用于视频拖拽与音频拖动。
 *
 * 只支持单区间；多区间、语法错误或起始位置越界返回不可满足。
 *
 * @param header Range 头原文，可为空
 * @param size 文件总字节数
 */
public fun parseRange(
    header: String?,
    size: Long,
): RangeResult {
    if (header.isNullOrBlank()) return RangeResult.NotRequested
    if (!header.startsWith("bytes=")) return RangeResult.NotRequested
    val spec = header.removePrefix("bytes=").trim()
    if (spec.contains(',')) return RangeResult.Unsatisfiable
    val parts = spec.split('-', limit = 2)
    if (parts.size != 2) return RangeResult.Unsatisfiable
    val startText = parts[0].trim()
    val endText = parts[1].trim()
    if (startText.isEmpty()) {
        val suffix = endText.toLongOrNull() ?: return RangeResult.Unsatisfiable
        if (suffix <= 0 || size <= 0) return RangeResult.Unsatisfiable
        val start = (size - suffix).coerceAtLeast(0)
        return RangeResult.Satisfiable(start, size - 1)
    }
    val start = startText.toLongOrNull() ?: return RangeResult.Unsatisfiable
    val end = if (endText.isEmpty()) size - 1 else endText.toLongOrNull() ?: return RangeResult.Unsatisfiable
    if (start < 0 || start >= size || end < start) return RangeResult.Unsatisfiable
    return RangeResult.Satisfiable(start, end.coerceAtMost(size - 1))
}

/**
 * 为文件生成流式响应。大文件只打开输入流，不整体读入内存。
 *
 * @param file 已校验的文件
 * @param rangeHeader 浏览器 Range 头
 * @param asAttachment 是否用附件下载
 */
public fun fileResponse(
    file: File,
    rangeHeader: String?,
    asAttachment: Boolean,
    mimeType: String = mimeTypeFor(file.name),
): NanoHTTPD.Response =
    mediaStreamResponse(file.length(), mimeType, rangeHeader, file::inputStream).apply {
        if (asAttachment && status != NanoHTTPD.Response.Status.RANGE_NOT_SATISFIABLE) {
            addHeader("Content-Disposition", contentDisposition(file.name))
        }
    }

/** 每个请求重开调用方选定的媒体流，区间相对于该媒体的开头。 */
public fun mediaStreamResponse(
    size: Long,
    mimeType: String,
    rangeHeader: String?,
    openStream: () -> InputStream,
): NanoHTTPD.Response {
    val range = parseRange(rangeHeader, size)
    if (range is RangeResult.Unsatisfiable) {
        return NanoHTTPD
            .newFixedLengthResponse(
                NanoHTTPD.Response.Status.RANGE_NOT_SATISFIABLE,
                NanoHTTPD.MIME_PLAINTEXT,
                "请求范围超出文件大小",
            ).apply {
                addHeader("Content-Range", "bytes */$size")
                addHeader("Accept-Ranges", "bytes")
            }
    }
    val stream: InputStream
    val length: Long
    val status: NanoHTTPD.Response.IStatus
    if (range is RangeResult.Satisfiable) {
        stream = openStream()
        try {
            var remaining = range.start
            while (remaining > 0) {
                val skipped = stream.skip(remaining)
                if (skipped > 0) {
                    remaining -= skipped
                } else if (stream.read() >= 0) {
                    remaining--
                } else {
                    throw java.io.EOFException("媒体流在请求的区间之前结束")
                }
            }
        } catch (error: java.io.IOException) {
            stream.close()
            throw error
        }
        length = range.endInclusive - range.start + 1
        status = NanoHTTPD.Response.Status.PARTIAL_CONTENT
    } else {
        stream = openStream()
        length = size
        status = NanoHTTPD.Response.Status.OK
    }
    return NanoHTTPD.newFixedLengthResponse(status, mimeType, stream, length).apply {
        addHeader("Accept-Ranges", "bytes")
        addHeader("X-Content-Type-Options", "nosniff")
        addHeader("Cache-Control", "no-store")
        if (range is RangeResult.Satisfiable) {
            addHeader("Content-Range", "bytes ${range.start}-${range.endInclusive}/$size")
        }
    }
}

/**
 * 生成兼容中文文件名的附件头。
 */
public fun contentDisposition(fileName: String): String {
    val fallback =
        fileName
            .map { character ->
                if (character.code in 0x20..0x7E && character != '"' && character != '\\') character else '_'
            }.joinToString("")
    val encoded =
        java.net.URLEncoder
            .encode(fileName, "UTF-8")
            .replace("+", "%20")
    return "attachment; filename=\"$fallback\"; filename*=UTF-8''$encoded"
}
