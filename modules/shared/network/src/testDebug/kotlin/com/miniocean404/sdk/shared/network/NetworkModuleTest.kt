package com.miniocean404.sdk.shared.network

import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import com.sun.net.httpserver.HttpServer
import okhttp3.Headers.Companion.headersOf
import okhttp3.Interceptor
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class NetworkModuleTest {
    @Test
    fun factoryAndLegacyInspectorShareRecordsAndMockRunsBeforeSigning() {
        val requests = AtomicInteger()
        val signatures = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                requests.incrementAndGet()
                if (it.requestURI.path == "/start") {
                    it.responseHeaders.add("Location", "/done")
                    it.sendResponseHeaders(302, -1)
                } else {
                    it.sendResponseHeaders(204, -1)
                }
            }
        }
        server.start()
        val store = DebugNetwork.store
        store.clear()
        try {
            val base = ServiceAddress.parse("http://127.0.0.1:${server.address.port}")
            val snapshot = EnvironmentSnapshot("test", mapOf("api" to ServiceBinding(base, base, "scope", allowCleartext = true)), "dev")
            ManagedNetworkFactory(
                snapshot,
                permitsCleartext = { true },
                signatureHeaderNames = setOf("X-Sign"),
                signTestHttp = { _, _ ->
                    signatures.incrementAndGet()
                    headersOf("X-Sign", "private")
                },
            ).use { factory ->
                val request = Request.Builder().url(base.url.resolve("/start")!!).build()
                val client = factory.create()
                client.newCall(request).execute().use { assertEquals(204, it.code) }
                val record = store.records.value.single()
                assertEquals(snapshot.partitionKey, record.partitionKey)
                assertEquals(1, record.redirectChain.size)
                assertEquals(2, record.attemptCount)
                assertEquals(2, requests.get())
                assertEquals(2, signatures.get())

                DebugNetwork.mockInterceptor = Interceptor { chain ->
                    DebugNetwork.markMock(chain.request(), "offline")
                    throw IOException("simulated")
                }
                assertThrows(IOException::class.java) { client.newCall(request).execute().close() }
                assertEquals("offline", store.records.value.first().mockRuleName)
                assertEquals(2, requests.get())
                assertEquals(2, signatures.get())

                factory.create(recordable = false).newCall(request).execute().close()
                assertEquals(4, requests.get())
                assertEquals(2, store.records.value.size)
                val legacy = NetworkModule.provideOkHttpClient(NetworkModule.provideRecordingInterceptor(store))
                assertThrows(IOException::class.java) { legacy.newCall(request).execute().close() }
                assertEquals(3, store.records.value.size)
            }
        } finally {
            DebugNetwork.mockInterceptor = null
            server.stop(0)
            store.clear()
        }
    }
}
