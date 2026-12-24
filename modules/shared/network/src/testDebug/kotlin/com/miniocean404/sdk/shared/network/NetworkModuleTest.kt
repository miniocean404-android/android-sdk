package com.miniocean404.sdk.shared.network

import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import com.miniocean404.sdk.infrastructure.environment.EnvironmentOwner
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.EnvironmentStartup
import com.miniocean404.sdk.infrastructure.environment.ManagedRoute
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import okhttp3.Headers.Companion.headersOf
import okhttp3.Interceptor
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class NetworkModuleTest {
    @Test
    fun firstHiltRequestWaitsForStartupBeforeRecordingOrSending() {
        val waiting = CountDownLatch(1)
        val ready = CompletableDeferred<Unit>()
        val source = ServiceAddress.parse("https://business.example/api/")
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val target = ServiceAddress.parse("http://127.0.0.1:${server.address.port}/testing/")
        val snapshot = EnvironmentSnapshot("ready", mapOf("api" to ServiceBinding(source, target, allowCleartext = true)), "device")
        val owner =
            object : EnvironmentOwner {
                override val environmentStartup =
                    EnvironmentStartup {
                        waiting.countDown()
                        ready.await()
                        snapshot
                    }
            }
        val requests = AtomicInteger()
        server.createContext("/testing/probe") { exchange ->
            exchange.use {
                requests.incrementAndGet()
                it.sendResponseHeaders(204, -1)
            }
        }
        server.start()
        val matchedRoute = AtomicReference<ManagedRoute>()
        DebugNetwork.mockInterceptor =
            Interceptor { chain ->
                matchedRoute.set(chain.request().tag(ManagedRoute::class.java))
                chain.proceed(chain.request())
            }
        val worker = Executors.newSingleThreadExecutor()
        try {
            val request = Request.Builder().url("https://business.example/api/probe").build()
            val main = recordedClient(owner) { true }
            assertThrows(IOException::class.java) { main.newCall(request).execute().close() }
            val client = recordedClient(owner, permitsCleartext = { true }) { false }
            val pending = worker.submit<Int> { client.newCall(request).execute().use { it.code } }
            assertTrue(waiting.await(5, TimeUnit.SECONDS))
            assertEquals(0, requests.get())
            ready.complete(Unit)
            assertEquals(204, pending.get(5, TimeUnit.SECONDS).toInt())
            assertEquals(ManagedRoute("api", "/probe"), matchedRoute.get())
            assertEquals(
                snapshot.partitionKey,
                DebugNetwork.records.value
                    .first()
                    .partitionKey,
            )
            assertEquals(1, requests.get())
        } finally {
            ready.complete(Unit)
            DebugNetwork.mockInterceptor = null
            DebugNetwork.store.clear()
            worker.shutdownNow()
            server.stop(0)
        }
    }

    @Test
    fun factoryAndHiltClientShareRecordsAndMockRunsBeforeSigning() {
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

                DebugNetwork.mockInterceptor =
                    Interceptor { chain ->
                        DebugNetwork.markMock(chain.request(), "offline")
                        throw IOException("simulated")
                    }
                assertThrows(IOException::class.java) { client.newCall(request).execute().close() }
                assertEquals(
                    "offline",
                    store.records.value
                        .first()
                        .mockRuleName,
                )
                assertEquals(2, requests.get())
                assertEquals(2, signatures.get())

                factory
                    .create(recordable = false)
                    .newCall(request)
                    .execute()
                    .close()
                assertEquals(4, requests.get())
                assertEquals(2, store.records.value.size)
                val unmanaged = recordedClient(null) { false }
                assertThrows(IOException::class.java) { unmanaged.newCall(request).execute().close() }
                assertEquals(3, store.records.value.size)
            }
        } finally {
            DebugNetwork.mockInterceptor = null
            server.stop(0)
            store.clear()
        }
    }
}
