package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.network.DebugNetworkRecordStore
import com.miniocean404.sdk.debugkit.core.network.InMemoryNetworkRecordPersistence
import com.miniocean404.sdk.debugkit.core.network.NetworkFailureStage
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ChunkedCaptureTest {
    @Test
    fun readsFirstChunkBeforeServerFinishesAndRecordsRedactedJsonAtEof() {
        readChunkedResponse(toggleCapture = false)
    }

    @Test
    fun disablingCaptureBeforeFirstChunkInvalidatesTheOldCallAfterReenable() {
        readChunkedResponse(toggleCapture = true)
    }

    private fun readChunkedResponse(toggleCapture: Boolean) {
        val first = """{"token":"private","""
        val last = """"message":"收到"}"""
        val clientReadFirst = CountDownLatch(1)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                it.responseHeaders.add("Content-Type", "application/json")
                it.sendResponseHeaders(200, 0)
                it.responseBody.write(first.toByteArray())
                it.responseBody.flush()
                if (clientReadFirst.await(3, TimeUnit.SECONDS)) it.responseBody.write(last.toByteArray())
            }
        }
        server.start()
        try {
            val store = DebugNetworkRecordStore(InMemoryNetworkRecordPersistence())
            val client =
                OkHttpClient
                    .Builder()
                    .addInterceptor(NetworkRecordingInterceptor(store))
                    .callTimeout(6, TimeUnit.SECONDS)
                    .build()
            val request = Request.Builder().url("http://127.0.0.1:${server.address.port}/").build()
            client.newCall(request).execute().use { response ->
                val source = response.body.source()
                if (toggleCapture) store.setPersistenceEnabled(false)
                assertEquals(first, source.readUtf8(first.length.toLong()))
                if (toggleCapture) store.setPersistenceEnabled(true)
                clientReadFirst.countDown()
                assertEquals(last, source.readUtf8())
            }
            if (toggleCapture) {
                assertTrue("A call from before capture was disabled reappeared in history", store.records.value.isEmpty())
                client.newCall(request).execute().use { response ->
                    store.setPersistenceEnabled(false)
                    store.setPersistenceEnabled(true)
                    assertEquals(first + last, response.body.string())
                }
                assertTrue("A call that missed both switch transitions reappeared in history", store.records.value.isEmpty())
                client.newCall(request).execute().use { assertEquals(first + last, it.body.string()) }
            }
            val record = store.records.value.single()
            assertEquals("""{"token":"[redacted]","message":"收到"}""", record.responseBody)
            assertFalse(record.responseBodyTruncated)
            assertNull(record.failureStage)
        } finally {
            clientReadFirst.countDown()
            server.stop(0)
        }
    }

    @Test
    fun closingChunkedJsonBeforeEofOmitsTheBodyAndRecordsOnce() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                it.responseHeaders.add("Content-Type", "application/json")
                it.sendResponseHeaders(200, 0)
                it.responseBody.write("""{"message":"private"}""".toByteArray())
            }
        }
        server.start()
        try {
            val store = DebugNetworkRecordStore(InMemoryNetworkRecordPersistence())
            val client =
                OkHttpClient
                    .Builder()
                    .addInterceptor(NetworkRecordingInterceptor(store))
                    .callTimeout(6, TimeUnit.SECONDS)
                    .build()
            val request = Request.Builder().url("http://127.0.0.1:${server.address.port}/").build()
            for (cancel in listOf(false, true)) {
                store.clear()
                val call = client.newCall(request)
                val response = call.execute()
                response.use {
                    assertEquals("{", it.body.source().readUtf8(1))
                    if (cancel) call.cancel()
                }
                response.close()
                val record = store.records.value.single()
                assertTrue(record.responseBodyTruncated)
                assertFalse(record.responseBody.orEmpty().contains("private"))
                assertEquals(if (cancel) NetworkFailureStage.Cancelled else null, record.failureStage)
            }
        } finally {
            server.stop(0)
        }
    }
}
