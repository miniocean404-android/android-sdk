package com.miniocean404.sdkdemo.asmokhttp

import okhttp3.OkHttpClient

internal object ClientFactories {
    fun independent(): OkHttpClient = OkHttpClient()

    fun derived(client: OkHttpClient): OkHttpClient = client.newBuilder().build()
}

internal object ExcludedFactory {
    fun create(): OkHttpClient = OkHttpClient.Builder().build()
}
