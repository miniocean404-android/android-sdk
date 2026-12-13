package com.miniocean404.sdk.player

import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.nio.charset.Charset

internal object AdBlocker {
    private val AD_HOSTS = ArrayList<String>()

    @JvmStatic
    fun clear() {
        AD_HOSTS.clear()
    }

    @JvmStatic
    fun isEmpty(): Boolean = AD_HOSTS.isEmpty()

    @JvmStatic
    fun addAdHost(host: String) {
        AD_HOSTS.add(host)
    }

    @JvmStatic
    fun hasHost(host: String): Boolean = AD_HOSTS.contains(host)

    @JvmStatic
    fun isAd(url: String): Boolean {
        val lower = url.lowercase()
        for (adHost in AD_HOSTS) {
            if (lower.contains(adHost)) {
                return true
            }
        }
        return false
    }

    @JvmStatic
    fun createEmptyResource(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream("".toByteArray(Charset.defaultCharset())))
}
