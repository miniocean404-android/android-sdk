package com.miniocean404.sdk.shared.network

import com.miniocean404.sdk.infrastructure.auth.PartitionedSessions
import com.miniocean404.sdk.infrastructure.auth.SessionData
import com.miniocean404.sdk.infrastructure.auth.SessionKey
import com.miniocean404.sdk.infrastructure.auth.SessionStore
import com.miniocean404.sdk.infrastructure.auth.StoredSession
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.ManagedRoute
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import okhttp3.Cookie
import okhttp3.Headers.Companion.headersOf
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

class ManagedNetworkFactoryTest {
    @Test
    fun routesWholeEncodedSegmentsBeforeApplicationInterceptorsAndPreservesTheQuery() {
        withServer({ exchange ->
            exchange.respond(
                200,
                exchange.requestURI.toASCIIString() + "|" + exchange.requestHeaders.getFirst("X-Common"),
            )
        }) { port ->
            val observed = mutableListOf<ManagedRoute?>()
            val recorded = mutableListOf<String?>()
            val source = ServiceAddress.parse("https://business.invalid/original")
            val target = ServiceAddress.parse("http://127.0.0.1:$port/moved?preset=%2B%26&q=1")
            val snapshot = EnvironmentSnapshot("test", mapOf("api" to ServiceBinding(source, target, allowCleartext = true)), "device")
            ManagedNetworkFactory(
                snapshot,
                permitsCleartext = { true },
                afterRouting =
                    listOf(
                        Interceptor { chain ->
                            observed += chain.request().tag(ManagedRoute::class.java)
                            chain.proceed(
                                chain
                                    .request()
                                    .newBuilder()
                                    .header("X-Common", "active")
                                    .build(),
                            )
                        },
                    ),
                onNetworkRequest = { recorded += it.header("X-Common") },
            ).use { factory ->
                val client = factory.create()
                val request = Request.Builder().url("https://business.invalid/original/x%2Fy//?q=x%26y&q=2").build()
                client.newCall(request).execute().use {
                    assertEquals("/moved/x%2Fy//?preset=%2B%26&q=1&q=x%26y&q=2|active", it.body.string())
                }
                val media =
                    factory.create(
                        OkHttpClient.Builder().callTimeout(15, java.util.concurrent.TimeUnit.SECONDS),
                        recordable = false,
                    )
                assertEquals(15_000, media.callTimeoutMillis)
                media
                    .newCall(
                        request,
                    ).execute()
                    .use { assertEquals("/moved/x%2Fy//?preset=%2B%26&q=1&q=x%26y&q=2|active", it.body.string()) }
                assertEquals(List(2) { ManagedRoute("api", "/x%2Fy//") }, observed)
                assertEquals(listOf("active"), recorded)
            }
        }
    }

    @Test
    fun derivedApplicationInterceptorsCannotChangeTheAuthorizedHop() {
        val handled = AtomicInteger()
        val handler: (HttpExchange) -> Unit = { exchange ->
            handled.incrementAndGet()
            exchange.respond(200, "received")
        }
        withServer(handler) { other ->
            withServer(handler) { port ->
                val target = ServiceAddress.parse("http://127.0.0.1:$port/api")
                val binding = ServiceBinding(target, target, "test", allowCleartext = true)
                val snapshot = EnvironmentSnapshot("test", mapOf("api" to binding), "test")
                ManagedNetworkFactory(snapshot, permitsCleartext = { true }, signatureHeaderNames = setOf("X-Stamp")).use { factory ->
                    val request = Request.Builder().url(target.url).build()
                    val client = factory.create(recordable = false)
                    val changes =
                        listOf<(Request.Builder) -> Request.Builder>(
                            { it.url("http://127.0.0.1:$other/api") },
                            { it.url("http://127.0.0.1:$port/api/different") },
                            { it.header("X-Stamp", "different") },
                        )
                    for (change in changes) {
                        val derived =
                            client
                                .newBuilder()
                                .addInterceptor { chain ->
                                    chain.proceed(change(chain.request().newBuilder()).build())
                                }.build()
                        val error = assertThrows(IOException::class.java) { derived.newCall(request).execute().close() }
                        assertEquals("Request changed after hop authorization", error.message)
                    }
                    assertEquals(0, handled.get())
                    client
                        .newBuilder()
                        .build()
                        .newCall(request)
                        .execute()
                        .use { assertEquals(200, it.code) }
                    assertEquals(1, handled.get())
                }
            }
        }
    }

    @Test
    fun crossOriginRedirectSelectsNewCredentialsAndBusinessHeaders() {
        val wires = mutableListOf<String>()
        withServer({ exchange ->
            exchange.respond(200, exchange.headersSummary())
        }) { second ->
            withServer({ exchange ->
                exchange.responseHeaders.add("Location", "http://127.0.0.1:$second/b/end")
                exchange.respond(307, exchange.headersSummary())
            }) { first ->
                val a = ServiceAddress.parse("http://127.0.0.1:$first/a")
                val b = ServiceAddress.parse("http://127.0.0.1:$second/b")
                val snapshot =
                    EnvironmentSnapshot(
                        "dev",
                        mapOf(
                            "a" to ServiceBinding(a, a, "scope-a", true, true, setOf("b")),
                            "b" to ServiceBinding(b, b, "scope-b", true, true),
                        ),
                        "unit",
                    )
                val sessions = PartitionedSessions(snapshot, MemoryStore())
                for (id in listOf("a", "b")) {
                    val cookie =
                        Cookie
                            .Builder()
                            .hostOnlyDomain("127.0.0.1")
                            .path("/$id")
                            .name("sid")
                            .value(id)
                            .build()
                    sessions.signIn("alice", id, SessionData(id, Long.MAX_VALUE, listOf(cookie), allowCleartextForTesting = true))
                }
                ManagedNetworkFactory(
                    snapshot,
                    sessions,
                    { "alice" },
                    { true },
                    deviceSerial = { id, _ -> BusinessSerial(id, testOnly = true) },
                    signatureHeaderNames = setOf("X-Sign"),
                    signTestHttp = { id, request -> headersOf("X-Sign", id + request.url.encodedPath) },
                    onNetworkRequest = { request -> wires += request.header("X-Sign").orEmpty() },
                ).use { factory ->
                    val request =
                        Request
                            .Builder()
                            .url("http://127.0.0.1:$first/a/start?secret=test")
                            .header("X-Private", "caller")
                            .header("X-Sign", "caller")
                            .header("Authorization", "caller")
                            .header("Cookie", "sid=caller")
                            .build()
                    factory.create().newCall(request).execute().use {
                        assertEquals(307, it.priorResponse?.code)
                        assertEquals("Bearer b|sid=b|b|b/b/end|null|/b/end", it.body.string())
                    }
                    assertEquals(listOf("a/a/start", "b/b/end"), wires)
                }
            }
        }
    }

    @Test
    fun rejectedDestinationsLoopsAndOneShotBodiesNeverReachAnotherServer() {
        val received = AtomicInteger()
        withServer({ exchange ->
            received.incrementAndGet()
            exchange.respond(200, "unexpected")
        }) { second ->
            withServer({ exchange ->
                exchange.responseHeaders.add(
                    "Location",
                    when (exchange.requestURI.path) {
                        "/api/loop" -> "/api/loop"
                        "/api/body" -> "/api/moved"
                        else -> "http://127.0.0.1:$second/untrusted"
                    },
                )
                exchange.respond(307, "redirect")
            }) { first ->
                val base = ServiceAddress.parse("http://127.0.0.1:$first/api")
                val snapshot = EnvironmentSnapshot("test", mapOf("api" to ServiceBinding(base, base, allowCleartext = true)), "d")
                ManagedNetworkFactory(snapshot, permitsCleartext = { true }).use { factory ->
                    val client = factory.create()

                    fun rejects(
                        path: String,
                        message: String,
                        body: RequestBody? = null,
                    ) {
                        val request =
                            Request
                                .Builder()
                                .url("http://127.0.0.1:$first$path")
                                .apply { if (body != null) post(body) }
                                .build()
                        val error = assertThrows(IOException::class.java) { client.newCall(request).execute().close() }
                        assertEquals(message, error.message)
                    }
                    rejects("/api/other", "Unregistered redirect destination")
                    rejects("/api/loop", "Redirect loop or limit reached")
                    rejects("/api2/out", "Unregistered cleartext destination")
                    rejects(
                        "/api/body",
                        "Redirect requires replaying a non-repeatable request body",
                        object : RequestBody() {
                            override fun contentType() = null

                            override fun isOneShot() = true

                            override fun writeTo(sink: BufferedSink) {
                                sink.writeUtf8("once")
                            }
                        },
                    )
                    factory.stopAcceptingRequests()
                    rejects("/api/other", "Network factory is stopping")
                }
                ManagedNetworkFactory(snapshot).use { factory ->
                    val request = Request.Builder().url(base.url).build()
                    assertEquals(
                        "Cleartext destination is not permitted",
                        assertThrows(IOException::class.java) {
                            factory
                                .create()
                                .newCall(request)
                                .execute()
                                .close()
                        }.message,
                    )
                }
            }
        }
        assertEquals(0, received.get())
    }

    @Test
    fun httpsRejectsDowngradeEvenToAnotherRegisteredTestServiceAndLeavesUnrelatedHttpsAlone() {
        val password = "loopback".toCharArray()
        val keys =
            KeyStore.getInstance("PKCS12").apply {
                requireNotNull(ManagedNetworkFactoryTest::class.java.getResourceAsStream("/loopback-test.p12")).use { load(it, password) }
            }
        val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, password) }
        val tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(keys) }
        val ssl = SSLContext.getInstance("TLS").apply { init(km.keyManagers, tm.trustManagers, null) }
        val received = AtomicInteger()
        withServer({ exchange ->
            received.incrementAndGet()
            exchange.respond(200, "unexpected")
        }) { httpPort ->
            val https = HttpsServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            https.httpsConfigurator = HttpsConfigurator(ssl)
            https.createContext("/") { exchange ->
                exchange.use {
                    if (it.requestURI.path == "/api") {
                        it.responseHeaders.add("Location", "http://127.0.0.1:$httpPort/test")
                        it.respond(302, "redirect")
                    } else {
                        it.respond(200, it.headersSummary())
                    }
                }
            }
            https.start()
            try {
                val a = ServiceAddress.parse("https://127.0.0.1:${https.address.port}/api")
                val b = ServiceAddress.parse("http://127.0.0.1:$httpPort/test")
                val snapshot =
                    EnvironmentSnapshot(
                        "dev",
                        mapOf(
                            "a" to ServiceBinding(a, a, allowedRedirectServiceIds = setOf("b")),
                            "b" to ServiceBinding(b, b, allowCleartext = true),
                        ),
                        "test",
                    )
                ManagedNetworkFactory(snapshot, permitsCleartext = { true }).use { factory ->
                    val client =
                        factory.create(
                            OkHttpClient.Builder().sslSocketFactory(ssl.socketFactory, tm.trustManagers.single() as X509TrustManager),
                        )
                    val request = Request.Builder().url(a.url).build()
                    assertEquals(
                        "HTTPS redirect downgrade is forbidden",
                        assertThrows(IOException::class.java) {
                            client.newCall(request).execute().close()
                        }.message,
                    )
                    val unrelated =
                        request
                            .newBuilder()
                            .url(
                                a.url
                                    .newBuilder()
                                    .encodedPath("/api2")
                                    .build(),
                            ).build()
                    client.newCall(unrelated).execute().use { assertEquals("null|null|null|null|null|/api2", it.body.string()) }
                }
            } finally {
                https.stop(0)
            }
        }
        assertEquals(0, received.get())
    }

    private fun HttpExchange.headersSummary(): String =
        listOf("Authorization", "Cookie", "X-Device-SN", "X-Sign", "X-Private")
            .joinToString("|") { requestHeaders.getFirst(it) ?: "null" } + "|" + requestURI

    private class MemoryStore : SessionStore {
        private val records = mutableMapOf<SessionKey, StoredSession>()

        override fun read(key: SessionKey): StoredSession? = records[key]

        override fun save(
            key: SessionKey,
            session: StoredSession,
        ) {
            records[key] = session
        }

        override fun replace(
            key: SessionKey,
            revision: String,
            session: StoredSession,
        ): Boolean {
            if (read(key)?.revision != revision) return false
            save(key, session)
            return true
        }

        override fun removeAccount(
            partitionKey: String,
            accountId: String,
        ) {
            records.keys.removeAll { it.partitionKey == partitionKey && it.accountId == accountId }
        }
    }

    private fun withServer(
        handler: (HttpExchange) -> Unit,
        run: (Int) -> Unit,
    ) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange -> exchange.use(handler) }
        server.start()
        try {
            run(server.address.port)
        } finally {
            server.stop(0)
        }
    }

    private fun HttpExchange.respond(
        status: Int,
        text: String,
    ) {
        val bytes = text.toByteArray()
        sendResponseHeaders(status, bytes.size.toLong())
        responseBody.write(bytes)
    }
}
