package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.network.NetworkHeader
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.Request
import okhttp3.Response

internal data class CapturedBody(val text: String?, val truncated: Boolean = false)

// Until a field has a safe disclosure policy, retain only the origin and omit payloads.
@Suppress("UNUSED_PARAMETER")
internal object SafeNetworkCapture {
    fun url(url: HttpUrl): String = url.redact()

    fun headers(headers: Headers): List<NetworkHeader> = emptyList()

    fun requestBody(request: Request, limitBytes: Int): CapturedBody = CapturedBody(null)

    fun responseBody(response: Response, limitBytes: Int): CapturedBody = CapturedBody(null)
}
