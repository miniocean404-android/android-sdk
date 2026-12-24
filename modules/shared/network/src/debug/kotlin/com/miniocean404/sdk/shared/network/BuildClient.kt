package com.miniocean404.sdk.shared.network

import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import okhttp3.OkHttpClient

internal fun unmanagedClient(builder: OkHttpClient.Builder): OkHttpClient {
    DebugNetwork.install(builder)
    return builder.build()
}

internal fun buildClient(
    builder: OkHttpClient.Builder,
    snapshot: EnvironmentSnapshot?,
    recordable: Boolean,
): OkHttpClient {
    if (recordable) DebugNetwork.install(builder, snapshot?.environmentId, snapshot?.partitionKey, precedingInterceptors = 1)
    return builder.build()
}
