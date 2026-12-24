package com.miniocean404.sdkdemo.customokhttp

import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.sun.net.httpserver.HttpServer
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class ClientFactoryTest {
    @Test
    fun recordsOnlyInstalledClientsAndStopsBeforeBusinessInterceptorsOnMock() {
        val arrivals = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                arrivals.incrementAndGet()
                val body = (it.requestHeaders.getFirst("X-Order") ?: "ordinary").toByteArray()
                it.sendResponseHeaders(200, body.size.toLong())
                it.responseBody.write(body)
            }
        }
        server.start()
        val snapshot = EnvironmentSnapshot("qa", emptyMap(), "device")
        val stages = mutableListOf<String>()
        val first =
            Interceptor { chain ->
                assertSame(snapshot, chain.request().tag(EnvironmentSnapshot::class.java))
                stages += "first"
                chain.proceed(
                    chain
                        .request()
                        .newBuilder()
                        .header("X-Order", "1")
                        .build(),
                )
            }
        val second =
            Interceptor { chain ->
                stages += "second"
                val request = chain.request()
                chain.proceed(request.newBuilder().header("X-Order", request.header("X-Order") + "2").build())
            }
        val request = Request.Builder().url("http://127.0.0.1:${server.address.port}/").build()

        fun fetch(client: OkHttpClient): String = client.newCall(request).execute().use { it.body.string() }
        try {
            DebugNetwork.store.clear()
            assertEquals("ordinary", fetch(OkHttpClient()))
            assertEquals(0, DebugNetwork.records.value.size)
            val client = ClientFactory(snapshot, listOf(first, second)).create()
            assertEquals("12", fetch(client))
            assertEquals(1, DebugNetwork.records.value.size)
            val derived =
                client
                    .newBuilder()
                    .apply {
                        repeat(2) { DebugNetwork.install(this, snapshot.environmentId, snapshot.partitionKey, precedingInterceptors = 1) }
                    }.build()
            assertEquals("12", fetch(derived))
            assertEquals(2, DebugNetwork.records.value.size)
            DebugNetwork.mockInterceptor =
                Interceptor { chain ->
                    assertSame(snapshot, chain.request().tag(EnvironmentSnapshot::class.java))
                    Response
                        .Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("mock".toResponseBody())
                        .build()
                }
            assertEquals("mock", fetch(derived))
            assertEquals(3, arrivals.get())
            assertEquals(listOf("first", "second", "first", "second"), stages)
            assertEquals(3, DebugNetwork.records.value.size)
            DebugNetwork.records.value.forEach {
                assertEquals(snapshot.environmentId, it.environmentId)
                assertEquals(snapshot.partitionKey, it.partitionKey)
            }
        } finally {
            server.stop(0)
            DebugNetwork.mockInterceptor = null
            DebugNetwork.store.clear()
        }
    }
}
