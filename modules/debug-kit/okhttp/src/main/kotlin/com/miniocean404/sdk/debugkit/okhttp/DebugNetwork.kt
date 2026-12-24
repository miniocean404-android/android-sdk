package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.network.DebugNetworkRecordStore
import com.miniocean404.sdk.debugkit.core.network.InMemoryNetworkRecordPersistence
import com.miniocean404.sdk.debugkit.core.network.NetworkRecord
import com.miniocean404.sdk.debugkit.core.network.NetworkRecordStore
import kotlinx.coroutines.flow.StateFlow
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request

public object DebugNetwork {
    private var activeStore: NetworkRecordStore? = null

    public val store: NetworkRecordStore
        @Synchronized get() = activeStore ?: DebugNetworkRecordStore(InMemoryNetworkRecordPersistence()).also { activeStore = it }

    public val records: StateFlow<List<NetworkRecord>>
        get() = store.records

    /** Bind during startup, before any observer or request obtains the shared store. */
    @Synchronized
    public fun bindStore(store: NetworkRecordStore) {
        check(activeStore == null || activeStore === store) { "Bind the network store before opening the inspector or recording requests" }
        activeStore = store
    }

    @Volatile
    public var mockInterceptor: Interceptor? = null

    public fun markMock(
        request: Request,
        ruleName: String,
    ) {
        request.tag(ExchangeTrace::class.java)?.mockRuleName = ruleName
    }

    /** precedingInterceptors counts trusted routing steps that must run before recording and Mock. */
    public fun install(
        builder: OkHttpClient.Builder,
        environmentId: String? = null,
        partitionKey: String? = null,
        precedingInterceptors: Int = 0,
    ) {
        val application = builder.interceptors()
        application.removeAll { it is NetworkRecordingInterceptor && it.captureOnly }
        if (application.none { it is NetworkRecordingInterceptor }) {
            application.add(precedingInterceptors, NetworkRecordingInterceptor(environmentId = environmentId, partitionKey = partitionKey))
        }
        if (!application.contains(mockStage)) {
            application.add(application.indexOfFirst { it is NetworkRecordingInterceptor } + 1, mockStage)
        }
        if (!builder.networkInterceptors().contains(WireCapture)) builder.addNetworkInterceptor(WireCapture)
    }

    /** JVM entry point for capture-only callers that cannot identify authentication stages. */
    @JvmStatic
    public fun installCapture(builder: OkHttpClient.Builder): OkHttpClient.Builder {
        val application = builder.interceptors()
        if (application.none { it is NetworkRecordingInterceptor }) {
            application.add(0, NetworkRecordingInterceptor(captureOnly = true))
        }
        if (!builder.networkInterceptors().contains(WireCapture)) builder.addNetworkInterceptor(WireCapture)
        return builder
    }

    private val mockStage =
        Interceptor { chain ->
            mockInterceptor?.intercept(chain) ?: chain.proceed(chain.request())
        }
}
