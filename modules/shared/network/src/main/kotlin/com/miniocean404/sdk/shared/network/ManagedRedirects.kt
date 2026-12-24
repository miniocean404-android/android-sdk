package com.miniocean404.sdk.shared.network

import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.Request
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException

internal val redirectCodes = setOf(300, 301, 302, 303, 307, 308)

internal fun redirectUrl(
    current: HttpUrl,
    location: String,
): HttpUrl {
    val uri =
        try {
            URI(location)
        } catch (_: URISyntaxException) {
            // URI exceptions include the raw Location, which may contain credentials.
            throw IOException("Invalid redirect URL syntax")
        }
    if (uri.isOpaque || (uri.isAbsolute && uri.rawAuthority == null)) throw IOException("Invalid redirect authority")
    if (uri.rawUserInfo != null || uri.rawAuthority?.contains('@') == true) throw IOException("Redirect contains user info")
    val next = current.resolve(location) ?: throw IOException("Unsupported redirect URL")
    if (current.isHttps && !next.isHttps) throw IOException("HTTPS redirect downgrade is forbidden")
    return next.newBuilder().fragment(null).build()
}

internal fun redirectRequest(
    request: Request,
    url: HttpUrl,
    code: Int,
    serviceChanged: Boolean,
): Request {
    val builder = request.newBuilder().url(url)
    if (serviceChanged || request.url.host != url.host || request.url.port != url.port || request.url.scheme != url.scheme) {
        // A different origin receives only its own business headers and body-derived transport headers.
        builder.headers(Headers.Builder().build())
    }
    val get = (code == 303 && request.method != "HEAD") || (code in 300..302 && request.method == "POST")
    if (get) {
        builder
            .get()
            .removeHeader("Content-Type")
            .removeHeader("Content-Length")
            .removeHeader("Transfer-Encoding")
    } else if (request.body?.let { it.isOneShot() || it.isDuplex() } == true) {
        throw IOException("Redirect requires replaying a non-repeatable request body")
    }
    return builder.build()
}
