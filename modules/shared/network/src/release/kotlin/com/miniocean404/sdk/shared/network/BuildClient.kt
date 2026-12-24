package com.miniocean404.sdk.shared.network

import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import okhttp3.OkHttpClient

internal fun unmanagedClient(builder: OkHttpClient.Builder): OkHttpClient = builder.build()

@Suppress("UNUSED_PARAMETER")
internal fun buildClient(
    builder: OkHttpClient.Builder,
    snapshot: EnvironmentSnapshot?,
    recordable: Boolean,
): OkHttpClient = builder.build()
