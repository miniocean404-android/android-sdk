package com.miniocean404.sdk.shared.network

import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkModuleTest {
    @Test
    fun `仅调试版提供网络记录入口并安装记录拦截器`() {
        val recorder = NetworkModule.provideRecordingInterceptor(NoOpNetworkRecordStore)
        val client = NetworkModule.provideOkHttpClient(recorder)

        assertEquals(BuildConfig.DEBUG, NetworkInspectorAvailability.debugEnabled)
        assertEquals(BuildConfig.DEBUG, client.interceptors.any { it is NetworkRecordingInterceptor })
    }
}
