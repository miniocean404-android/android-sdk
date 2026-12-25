package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.network.NetworkHeader
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.MediaType
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.ForwardingSink
import okio.buffer
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

internal data class CapturedBody(
    val text: String?,
    val truncated: Boolean = false,
    val pendingRead: Boolean = false,
)

internal object SafeNetworkCapture {
    fun url(value: HttpUrl): String = NetworkRedaction.url(value)

    fun headers(value: Headers): List<NetworkHeader> = NetworkRedaction.headers(value.map { (name, field) -> NetworkHeader(name, field) })

    fun requestBody(
        request: Request,
        limitBytes: Int,
    ): CapturedBody {
        val body = request.body ?: return CapturedBody(null)
        return try {
            if (body.isOneShot() || body.isDuplex()) return CapturedBody("[omitted: streaming upload]")
            if (!identity(request.headers)) return CapturedBody("[omitted: encoded body]")
            val type = body.contentType()
            if (!supported(type)) return CapturedBody("[omitted: unsupported media type]")
            val length = body.contentLength()
            if (length < 0) return CapturedBody("[omitted: unknown upload length]")
            if (length > limitBytes) return tooLarge()
            if (length == 0L) return CapturedBody(null)

            val bytes = Buffer()
            val bounded =
                object : ForwardingSink(bytes) {
                    override fun write(
                        source: Buffer,
                        byteCount: Long,
                    ) {
                        if (byteCount > limitBytes - bytes.size) throw CaptureLimitExceeded()
                        super.write(source, byteCount)
                    }
                }.buffer()
            body.writeTo(bounded)
            bounded.flush()
            decode(bytes.readByteArray(), type, limitBytes)
        } catch (_: CaptureLimitExceeded) {
            tooLarge()
        } catch (_: IOException) {
            CapturedBody("[omitted: unreadable upload]")
        } catch (_: RuntimeException) {
            CapturedBody("[omitted: unreadable upload]")
        }
    }

    /** Null means the eligible body will be captured as the caller reads it. */
    fun responseBody(
        response: Response,
        limitBytes: Int,
    ): CapturedBody? {
        if (response.request.method == "HEAD" || response.code in 100..199 ||
            response.code in listOf(204, 205, 304)
        ) {
            return CapturedBody(null)
        }
        if (response.request.method == "CONNECT" && response.isSuccessful) return CapturedBody(null)
        return try {
            val type = response.body.contentType()
            if (response.body.contentLength() == 0L) return CapturedBody(null)
            if (!identity(response.headers)) return CapturedBody("[omitted: encoded body]", pendingRead = true)
            if (!supported(type)) return CapturedBody("[omitted: unsupported media type]", pendingRead = true)
            if (limitBytes <= 0 ||
                (response.body.contentLength() > limitBytes && type?.subtype != "x-www-form-urlencoded")
            ) {
                return tooLarge().copy(pendingRead = true)
            }
            null
        } catch (_: RuntimeException) {
            CapturedBody("[omitted: unreadable response]", pendingRead = true)
        }
    }

    fun responsePrefix(
        bytes: ByteArray,
        type: MediaType?,
        limitBytes: Int,
    ): CapturedBody {
        if (bytes.size <= limitBytes) return decode(bytes, type, limitBytes)
        // Only complete form fields can be sanitized independently from a truncated document.
        if (type?.subtype == "x-www-form-urlencoded") {
            val end = (limitBytes - 1 downTo 0).firstOrNull { bytes[it] == '&'.code.toByte() }
            if (end != null) return decode(bytes.copyOf(end), type, limitBytes).copy(truncated = true)
        }
        return tooLarge()
    }

    private fun decode(
        bytes: ByteArray,
        type: MediaType?,
        limitBytes: Int,
    ): CapturedBody {
        if (bytes.isEmpty()) return CapturedBody(null)
        val value =
            try {
                Charsets.UTF_8
                    .newDecoder()
                    .decode(ByteBuffer.wrap(bytes))
                    .toString()
            } catch (_: CharacterCodingException) {
                return CapturedBody("[omitted: invalid UTF-8]")
            }
        return CapturedBody(NetworkRedaction.body(value, type?.toString(), limitBytes))
    }

    private fun identity(headers: Headers): Boolean = headers.values("Content-Encoding").all { it.equals("identity", ignoreCase = true) }

    private fun supported(type: MediaType?): Boolean {
        if (type == null || !type.parameter("charset").let { it == null || it.equals("utf-8", ignoreCase = true) }) return false
        return type.subtype == "json" || type.subtype.endsWith("+json") ||
            (type.type == "text" && type.subtype == "plain") ||
            (type.type == "application" && type.subtype == "x-www-form-urlencoded")
    }

    private fun tooLarge(): CapturedBody = CapturedBody("[omitted: body exceeds limit]", truncated = true)

    private class CaptureLimitExceeded : IOException()
}
