package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.network.NetworkFailureStage
import com.miniocean404.sdk.debugkit.core.network.NetworkHeader
import com.sun.net.httpserver.HttpServer
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Headers.Companion.headersOf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class NetworkCaptureTest {
    @Test
    fun capturesReadableJsonAndExportsOnlyRedactedDataAcrossRedirects() {
        val serial = "DEBUG-DEVICE-413"
        val secret = "credential-915"
        val otp = "507472"
        val json =
            """{"otp":$otp,"Verification_Code":"$otp","activationPin":"$otp","name":"O'Reilly","device":"$serial",""" +
                """"nested":[{"access_token":"$secret"}]}"""
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                if (it.requestURI.path.startsWith("/first")) {
                    it.requestBody.readBytes()
                    it.responseHeaders.add("Location", "/next/$serial?ticket=$secret")
                    it.sendResponseHeaders(303, -1)
                } else {
                    it.responseHeaders.add("Content-Type", "application/json")
                    it.responseHeaders.add("Set-Cookie", "id=$secret")
                    it.sendResponseHeaders(200, json.toByteArray().size.toLong())
                    it.responseBody.write(json.toByteArray())
                }
            }
        }
        server.start()
        NetworkRedaction.replaceSerialNumbers(listOf(serial))
        NetworkRedaction.replaceSensitiveFields(setOf("activation_pin"))
        val store = DebugNetwork.store
        try {
            store.clear()
            val builder = OkHttpClient.Builder()
            DebugNetwork.install(builder, "capture", "partition")
            builder.addInterceptor { chain ->
                DebugNetwork.markMock(chain.request(), "verification_code=$otp")
                chain.proceed(chain.request())
            }
            val client = builder.build()
            val request =
                Request
                    .Builder()
                    .url("http://127.0.0.1:${server.address.port}/first/$serial?token=$secret")
                    .header("Authorization", "Bearer $secret")
                    .header("X-Business", serial)
                    .post(json.toRequestBody("application/json".toMediaType()))
                    .build()
            client.newCall(request).execute().use { assertEquals(json, it.body.string()) }
            val record = store.records.value.single()
            val curl = buildRedactedCurl(record)
            val directlyExported =
                buildRedactedCurl(
                    record.copy(
                        requestBody = json,
                        requestHeaders =
                            record.requestHeaders.filterNot { it.name.equals("Content-Length", true) } +
                                NetworkHeader("tRaNsFeR-EnCoDiNg", "chunked"),
                    ),
                )
            for (output in listOf(record.toString(), curl, directlyExported)) {
                assertFalse(output.contains(secret))
                assertFalse(output.contains(otp))
                assertFalse(output.contains(serial))
            }
            assertTrue(record.responseBody.orEmpty().contains("O'Reilly"))
            assertTrue(record.redirectChain.isNotEmpty())
            assertEquals("application/json", record.requestHeaders.single { it.name.equals("Content-Type", true) }.value)
            assertFalse(NetworkRedaction.body(json, "application/json", 8192).orEmpty().contains(otp))
            assertTrue(curl.contains("O'\\''Reilly"))
            for (command in listOf(curl, directlyExported)) {
                assertTrue(command.contains("-H 'Content-Type: application/json'", ignoreCase = true))
                for (header in listOf("Host", "Content-Length", "Transfer-Encoding", "Connection", "Accept-Encoding")) {
                    assertFalse("Exported $header", command.contains("-H '$header:", ignoreCase = true))
                }
            }
            val failing = client.newBuilder().addInterceptor { throw IOException(serial) }.build()
            org.junit.Assert.assertThrows(IOException::class.java) { failing.newCall(request).execute().close() }
            assertFalse(
                store.records.value
                    .first()
                    .toString()
                    .contains(serial),
            )
            assertFalse(NetworkRedaction.url("https://user:$secret@example.test/#$secret").contains(secret))
        } finally {
            store.clear()
            NetworkRedaction.replaceSerialNumbers(emptyList())
            NetworkRedaction.replaceSensitiveFields(emptySet())
            server.stop(0)
        }
    }

    @Test
    fun previewFailurePreservesTheReceivedPrefixAndReportsReadBody() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.responseHeaders.add("Connection", "close")
            exchange.sendResponseHeaders(200, 30)
            exchange.responseBody.write("abc".toByteArray())
            exchange.responseBody.flush()
            exchange.close()
        }
        server.start()
        try {
            val builder = OkHttpClient.Builder().readTimeout(2, TimeUnit.SECONDS)
            DebugNetwork.install(builder)
            val request = Request.Builder().url("http://127.0.0.1:${server.address.port}/").build()
            builder.build().newCall(request).execute().use { response ->
                val source = response.body.source()
                assertEquals("abc", source.readUtf8(3))
                org.junit.Assert.assertThrows(IOException::class.java) { source.readByte() }
            }
            assertEquals(
                NetworkFailureStage.ReadBody,
                DebugNetwork.records.value
                    .first()
                    .failureStage,
            )
        } finally {
            DebugNetwork.store.clear()
            server.stop(0)
        }
    }

    @Test
    fun truncatedMediaReportsReadFailureWithoutEagerReadingOrDuplicateRecords() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val releaseBody = CountDownLatch(1)
        server.createContext("/") { exchange ->
            exchange.responseHeaders.add("Content-Type", "video/mp4")
            exchange.responseHeaders.add("Connection", "close")
            exchange.sendResponseHeaders(200, 12)
            releaseBody.await(4, TimeUnit.SECONDS)
            exchange.responseBody.write("first".toByteArray())
            exchange.responseBody.flush()
            exchange.close()
        }
        server.start()
        val store = DebugNetwork.store
        try {
            store.clear()
            val builder = OkHttpClient.Builder().readTimeout(2, TimeUnit.SECONDS)
            DebugNetwork.install(builder)
            val request = Request.Builder().url("http://127.0.0.1:${server.address.port}/").build()
            builder.build().newCall(request).execute().use { response ->
                releaseBody.countDown()
                val source = response.body.source()
                assertEquals("first", source.readUtf8(5))
                org.junit.Assert.assertThrows(IOException::class.java) { source.readByte() }
            }
            assertEquals(
                NetworkFailureStage.ReadBody,
                store.records.value
                    .single()
                    .failureStage,
            )
        } finally {
            releaseBody.countDown()
            store.clear()
            server.stop(0)
        }
    }

    @Test
    fun closingUnreadMediaRecordsOnceAndDistinguishesCallCancellation() {
        val store = DebugNetwork.store
        MockWebServer().use { server ->
            server.start()
            val builder = OkHttpClient.Builder()
            DebugNetwork.install(builder)
            val client = builder.build()
            val request = Request.Builder().url(server.url("/video")).build()
            try {
                for (cancel in listOf(false, true)) {
                    store.clear()
                    server.enqueue(MockResponse(headers = headersOf("Content-Type", "video/mp4"), body = "data"))
                    val call = client.newCall(request)
                    val response = call.execute()
                    assertTrue(store.records.value.isEmpty())
                    if (cancel) call.cancel()
                    response.close()
                    response.close()
                    assertEquals(
                        if (cancel) NetworkFailureStage.Cancelled else null,
                        store.records.value
                            .single()
                            .failureStage,
                    )
                }
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun unsafeUploadsReachHttp2ServerExactlyOnce() {
        val store = DebugNetwork.store
        MockWebServer().use { server ->
            val h2 = listOf(Protocol.H2_PRIOR_KNOWLEDGE)
            server.protocols = h2
            server.start()
            val builder = OkHttpClient.Builder().protocols(h2).callTimeout(5, TimeUnit.SECONDS)
            DebugNetwork.install(builder)
            val client = builder.build()
            try {
                for (kind in listOf("one-shot", "duplex", "unknown", "oversize", "binary")) {
                    val payload = if (kind == "oversize") "x".repeat(store.bodyLimitBytes.value + 1) else "sensitive-upload"
                    var writes = 0
                    val body =
                        object : RequestBody() {
                            override fun isOneShot() = kind == "one-shot"

                            override fun isDuplex() = kind == "duplex"

                            override fun contentLength() = if (kind == "unknown") -1L else payload.length.toLong()

                            override fun contentType() =
                                (
                                    if (kind ==
                                        "binary"
                                    ) {
                                        "application/octet-stream"
                                    } else {
                                        "application/json"
                                    }
                                ).toMediaType()

                            override fun writeTo(sink: BufferedSink) {
                                writes++
                                sink.writeUtf8(payload)
                                if (isDuplex()) sink.close()
                            }
                        }
                    server.enqueue(MockResponse(body = "sent"))
                    val request =
                        Request
                            .Builder()
                            .url(server.url("/$kind"))
                            .post(body)
                            .build()
                    client.newCall(request).execute().use { assertEquals("sent", it.body.string()) }
                    assertEquals(payload, server.takeRequest(2, TimeUnit.SECONDS)?.body?.utf8())
                    assertEquals(kind, 1, writes)
                    assertFalse(
                        store.records.value
                            .first()
                            .requestBody
                            .orEmpty()
                            .contains(payload),
                    )
                }
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun rawResponsesRemainReadableWhenContentCannotBeSafelyInspected() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val store = DebugNetwork.store
        val serial = "测试-413"
        val payload = """{"token":"$serial","message":"${"汉".repeat(store.bodyLimitBytes.value)}"}"""
        server.createContext("/") { exchange ->
            exchange.use {
                val mode = it.requestURI.path.removePrefix("/")
                if (mode == "encoded") it.responseHeaders.add("Content-Encoding", "br")
                val mime =
                    when (mode) {
                        "sse" -> "text/event-stream"
                        "media" -> "video/mp4"
                        else -> "application/json"
                    }
                it.responseHeaders.add("Content-Type", mime)
                it.sendResponseHeaders(if (mode == "none") 204 else 200, if (mode == "none") -1L else 0L)
                if (mode != "none") it.responseBody.write(payload.toByteArray())
            }
        }
        server.start()
        try {
            val builder = OkHttpClient.Builder()
            DebugNetwork.install(builder)
            val client = builder.build()
            for (mode in listOf("sse", "media", "encoded", "none", "long")) {
                val request = Request.Builder().url("http://127.0.0.1:${server.address.port}/$mode").build()
                client.newCall(request).execute().use { assertEquals(if (mode == "none") "" else payload, it.body.string()) }
                val record = store.records.value.first()
                assertEquals(mode == "long", record.responseBodyTruncated)
                assertFalse(record.responseBody.orEmpty().contains(serial))
                assertFalse(record.responseBody.orEmpty().contains('\uFFFD'))
            }
        } finally {
            store.clear()
            server.stop(0)
        }
    }
}
