package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.mock.MockFailure
import com.miniocean404.sdk.debugkit.core.mock.MockPattern
import com.miniocean404.sdk.debugkit.core.mock.MockRule
import com.miniocean404.sdk.debugkit.core.network.DebugNetworkRecordStore
import com.miniocean404.sdk.debugkit.core.network.InMemoryNetworkRecordPersistence
import com.miniocean404.sdk.debugkit.core.network.NetworkFailureStage
import com.miniocean404.sdk.infrastructure.environment.ManagedRoute
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class MockScenariosTest {
    @Test
    fun orderedRulesMatchRoutedOrLogicalIdentityAndRecordSimulatedFailures() {
        val visits = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                visits.incrementAndGet()
                it.sendResponseHeaders(204, -1)
            }
        }
        server.start()
        val worker = Executors.newSingleThreadExecutor()
        try {
            val local = MockRule("a", "local", "qa", MockPattern("GET"), MockPattern("127.0.0.1"), MockPattern("/v2/items"), status = 201)
            val shared = local.copy(id = "b", name = "shared", serviceId = "catalog", path = MockPattern("/items"), status = 202)
            val rules = MutableStateFlow(listOf(local, shared))
            val records = DebugNetworkRecordStore(InMemoryNetworkRecordPersistence())
            var environment = "qa"
            val client =
                OkHttpClient
                    .Builder()
                    .addInterceptor(NetworkRecordingInterceptor(records))
                    .addInterceptor(MockInterceptor(rules, { environment }, { true }))
                    .build()
            val url = "http://127.0.0.1:${server.address.port}/v2/items"
            val raw = Request.Builder().url(url).build()
            val managed = raw.newBuilder().tag(ManagedRoute::class.java, ManagedRoute("catalog", "/items")).build()

            fun status(request: Request) = client.newCall(request).execute().use { it.code }

            assertEquals(201, status(managed))
            rules.value = listOf(shared, local)
            assertEquals(202, status(managed))
            environment = "prod"
            assertEquals(202, status(managed))
            assertEquals(204, status(raw))

            rules.value = listOf(shared.copy(delayMillis = 40))
            assertEquals(202, status(managed))
            assertTrue(
                records.records.value
                    .first()
                    .durationMillis >= 40,
            )
            rules.value = listOf(shared.copy(failure = MockFailure.TIMEOUT))
            assertThrows(SocketTimeoutException::class.java) { status(managed) }
            assertEquals(
                NetworkFailureStage.AwaitResponse,
                records.records.value
                    .first()
                    .failureStage,
            )
            rules.value = listOf(shared.copy(failure = MockFailure.OFFLINE))
            assertThrows(ConnectException::class.java) { status(managed) }
            assertEquals(
                NetworkFailureStage.Connect,
                records.records.value
                    .first()
                    .failureStage,
            )

            rules.value = listOf(shared.copy(delayMillis = 60_000))
            val entered = CountDownLatch(1)
            val delayed =
                client
                    .newBuilder()
                    .apply {
                        interceptors().add(1) { chain ->
                            entered.countDown()
                            chain.proceed(chain.request())
                        }
                    }.build()
                    .newCall(managed)
            val done = worker.submit { assertThrows(IOException::class.java) { delayed.execute().close() } }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            delayed.cancel()
            done.get(5, TimeUnit.SECONDS)
            assertEquals(
                NetworkFailureStage.Cancelled,
                records.records.value
                    .first()
                    .failureStage,
            )
            assertTrue(
                records.records.value
                    .take(3)
                    .all { it.mockRuleName == "shared" && it.attemptCount == 0 },
            )
            assertEquals(1, visits.get())
        } finally {
            worker.shutdownNow()
            server.stop(0)
        }
    }
}
