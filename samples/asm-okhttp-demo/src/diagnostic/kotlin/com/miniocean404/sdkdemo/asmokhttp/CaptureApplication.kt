package com.miniocean404.sdkdemo.asmokhttp

import android.app.Application
import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import okhttp3.OkHttpClient
import okhttp3.Request

class CaptureApplication : Application() {
    fun fetch(
        factory: String,
        url: String,
    ): Int {
        val client =
            when (factory) {
                "independent" -> ClientFactories.independent()
                "explicit" -> explicitClient()
                "derived" -> ClientFactories.derived(explicitClient())
                "excluded" -> ExcludedFactory.create()
                else -> error("Unknown factory: $factory")
            }
        val before = DebugNetwork.records.value.count { it.url == url }
        client.newCall(Request.Builder().url(url).build()).execute().use {
            check(it.isSuccessful && it.body.string() == "ok") { "Unexpected loopback response: ${it.code}" }
        }
        return DebugNetwork.records.value.count { it.url == url } - before
    }

    private fun explicitClient(): OkHttpClient {
        val builder = OkHttpClient.Builder()
        DebugNetwork.install(builder)
        return builder.build()
    }
}
