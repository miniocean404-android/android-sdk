package com.miniocean404.sdkdemo.customokhttp

import okhttp3.OkHttpClient

internal fun ClientFactory.create(): OkHttpClient = builder().build()
