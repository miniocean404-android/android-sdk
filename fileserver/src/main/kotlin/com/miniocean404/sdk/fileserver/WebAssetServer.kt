package com.miniocean404.sdk.fileserver

import fi.iki.elonen.NanoHTTPD
import java.io.InputStream

/** 打开包含资源根目录前缀的相对路径。资源缺失时返回 null。 */
public fun interface WebAssetReader {
    public fun open(path: String): InputStream?
}

/** 将宿主提供的静态 Web 资源作为 HTTP 响应返回。 */
public class WebAssetServer(
    private val assetReader: WebAssetReader,
    private val root: String = "web",
) {
    /**
     * 根据请求路径读取静态资源。
     *
     * 根路径和未知路径回落到 `index.html`，让前端路由自行处理。
     *
     * @param path 已解码的请求路径
     * @returns 静态响应，资源不存在时返回 404
     */
    public fun serve(path: String): NanoHTTPD.Response {
        val relative = path.trim('/').ifEmpty { "index.html" }
        val safe =
            splitSegments(relative)
                ?: return NanoHTTPD.newFixedLengthResponse(
                    NanoHTTPD.Response.Status.BAD_REQUEST,
                    NanoHTTPD.MIME_PLAINTEXT,
                    "非法资源路径",
                )
        val assetPath = (listOf(root) + safe).joinToString("/")
        val direct = assetReader.open(assetPath)
        val stream =
            direct
                ?: if (!assetPath.endsWith(".js") && !assetPath.endsWith(".css") && relative != "index.html") {
                    assetReader.open("$root/index.html")
                } else {
                    null
                }
                ?: return NanoHTTPD.newFixedLengthResponse(
                    NanoHTTPD.Response.Status.NOT_FOUND,
                    NanoHTTPD.MIME_PLAINTEXT,
                    "资源不存在",
                )
        val resolvedPath = if (direct != null) assetPath else "$root/index.html"
        return streamResponse(resolvedPath, stream)
    }

    private fun streamResponse(
        path: String,
        stream: InputStream,
    ): NanoHTTPD.Response {
        val mime =
            when {
                path.endsWith(".html") -> "text/html; charset=utf-8"
                path.endsWith(".js") -> "text/javascript; charset=utf-8"
                path.endsWith(".css") -> "text/css; charset=utf-8"
                path.endsWith(".svg") -> "image/svg+xml"
                path.endsWith(".png") -> "image/png"
                path.endsWith(".woff2") -> "font/woff2"
                path.endsWith(".json") -> "application/json; charset=utf-8"
                else -> "application/octet-stream"
            }
        return NanoHTTPD.newChunkedResponse(NanoHTTPD.Response.Status.OK, mime, stream).apply {
            addHeader("Cache-Control", if (path.endsWith("index.html")) "no-store" else "public, max-age=3600")
            addHeader("X-Content-Type-Options", "nosniff")
        }
    }
}
