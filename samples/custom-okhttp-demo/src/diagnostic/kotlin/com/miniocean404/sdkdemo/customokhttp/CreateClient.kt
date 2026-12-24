package com.miniocean404.sdkdemo.customokhttp

import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import okhttp3.OkHttpClient

internal fun ClientFactory.create(): OkHttpClient =
    builder()
        .apply {
            DebugNetwork.install(this, snapshot.environmentId, snapshot.partitionKey, precedingInterceptors = 1)
        }.build()
