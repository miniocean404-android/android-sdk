package com.miniocean404.sdkdemo.customokhttp

import android.app.Application
import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import okhttp3.Request
import java.net.Proxy

class DiagnosticApplication : Application() {
    private val client by lazy {
        ClientFactory(EnvironmentSnapshot("local", emptyMap(), "sample"), emptyList())
            .create()
            .newBuilder()
            .proxy(Proxy.NO_PROXY)
            .build()
    }

    fun fetch(url: String): String {
        val request = Request.Builder().url(url).build()
        return client.newCall(request).execute().use { it.body.string() }
    }

    fun recordCount(): Int = DebugNetwork.records.value.size
}
