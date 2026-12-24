package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.mock.MockFailure
import com.miniocean404.sdk.debugkit.core.mock.MockHeader
import com.miniocean404.sdk.debugkit.core.mock.MockMatch
import com.miniocean404.sdk.debugkit.core.mock.MockPattern
import com.miniocean404.sdk.debugkit.core.mock.MockRule
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import com.miniocean404.sdk.shared.network.ManagedNetworkFactory
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class MockInterceptorTest {
    @Test
    fun localHitsAndFailuresBypassRefreshAndBusinessEndpoints() {
        val business = AtomicInteger()
        val refresh = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                if (it.requestURI.path == "/refresh") refresh.incrementAndGet() else business.incrementAndGet()
                it.sendResponseHeaders(200, 0)
            }
        }
        server.start()
        val previous = DebugNetwork.mockInterceptor
        val store = DebugNetwork.store
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val source = ServiceAddress.parse("https://service.invalid/api")
            val target = ServiceAddress.parse("$base/v2")
            val env = EnvironmentSnapshot("dev", mapOf("api" to ServiceBinding(source, target, allowCleartext = true)), "device")
            val rule =
                MockRule(
                    "one",
                    "local reply",
                    "dev",
                    MockPattern("GET"),
                    MockPattern("127.0.", MockMatch.PREFIX),
                    MockPattern("/v2/items/[0-9]+", MockMatch.REGEX),
                    status = 201,
                    headers = listOf(MockHeader("X-Source", "phone")),
                    body = "offline",
                )
            val rules = MutableStateFlow(listOf(rule))
            val interceptor = MockInterceptor(rules, { "dev" }, { true })
            val refreshClient = OkHttpClient()
            var tokenExpiresAt: Long? = null
            val auth =
                Interceptor { chain ->
                    if ((tokenExpiresAt ?: 0L) <= System.currentTimeMillis()) {
                        refreshClient.newCall(Request.Builder().url("$base/refresh").build()).execute().close()
                    }
                    chain.proceed(chain.request())
                }
            DebugNetwork.mockInterceptor = interceptor
            ManagedNetworkFactory(env, permitsCleartext = { true }, afterRouting = listOf(auth)).use { factory ->
                val client = factory.create()
                val request = Request.Builder().url("https://service.invalid/api/items/42").build()
                for (expiry in listOf(null, 1L)) {
                    tokenExpiresAt = expiry
                    rules.value = listOf(rule)
                    client.newCall(request).execute().use {
                        assertEquals(201, it.code)
                        assertEquals("phone", it.header("X-Source"))
                        assertEquals("offline", it.body.string())
                    }
                    assertEquals(
                        "local reply",
                        store.records.value
                            .first()
                            .mockRuleName,
                    )
                    assertEquals(
                        201,
                        store.records.value
                            .first()
                            .statusCode,
                    )
                    rules.value = listOf(rule.copy(failure = MockFailure.OFFLINE))
                    assertThrows(IOException::class.java) { client.newCall(request).execute().close() }
                    assertEquals(
                        "local reply",
                        store.records.value
                            .first()
                            .mockRuleName,
                    )
                    assertNotNull(
                        store.records.value
                            .first()
                            .failureStage,
                    )
                }
                assertEquals(0, refresh.get())
                assertEquals(0, business.get())
                client.newCall(request.newBuilder().url("https://service.invalid/api/other").build()).execute().close()
                assertEquals(1, refresh.get())
                assertEquals(1, business.get())
            }
        } finally {
            DebugNetwork.mockInterceptor = previous
            store.clear()
            server.stop(0)
        }
    }
}
