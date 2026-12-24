package com.miniocean404.sdkdemo.customokhttp

import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import okhttp3.Interceptor
import okhttp3.OkHttpClient

internal class ClientFactory(
    val snapshot: EnvironmentSnapshot,
    private val businessStages: List<Interceptor>,
) {
    fun builder(): OkHttpClient.Builder =
        OkHttpClient.Builder().apply {
            // 唯一的前置阶段只绑定本次启动的快照；可能鉴权、刷新令牌或访问网络的业务阶段都在其后。
            addInterceptor { chain ->
                chain.proceed(
                    chain
                        .request()
                        .newBuilder()
                        .tag(EnvironmentSnapshot::class.java, snapshot)
                        .build(),
                )
            }
            businessStages.forEach(::addInterceptor)
        }
}
