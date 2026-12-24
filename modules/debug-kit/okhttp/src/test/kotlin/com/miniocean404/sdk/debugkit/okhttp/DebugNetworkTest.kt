package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.network.NetworkFailureStage
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class DebugNetworkTest {
    @Test
    fun recordsFirstRequestAndDerivedClientOnceAndKeepsTheResponseReadable() {
        val gate = CountDownLatch(1)
        val received = CountDownLatch(1)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                if (it.requestURI.path == "/disconnect") return@use
                if (it.requestURI.path == "/wait") {
                    received.countDown()
                    gate.await(5, TimeUnit.SECONDS)
                }
                it.sendResponseHeaders(200, 2)
                it.responseBody.write("ok".toByteArray())
            }
        }
        server.start()
        val worker = Executors.newSingleThreadExecutor()
        val store = DebugNetwork.store
        try {
            store.clear()
            val builder = OkHttpClient.Builder()
            DebugNetwork.install(builder, "staging", "partition-A")
            val first = builder.build()
            val derived = first.newBuilder().apply { DebugNetwork.install(this, "staging", "partition-A") }.build()
            val request = Request.Builder().url("http://127.0.0.1:${server.address.port}/start?token=private").build()
            for (client in listOf(first, derived, OkHttpClient())) {
                client.newCall(request).execute().use { assertEquals("ok", it.body.string()) }
            }
            assertEquals(2, store.records.value.size)
            for (record in store.records.value) {
                assertEquals("staging", record.environmentId)
                assertEquals("partition-A", record.partitionKey)
                assertEquals(200, record.statusCode)
                assertTrue(record.durationMillis >= 0)
                assertFalse(record.url.contains("private"))
            }
            val disconnected = request.newBuilder().url(request.url.resolve("/disconnect?sn=private")!!).build()
            assertThrows(IOException::class.java) { first.newCall(disconnected).execute().close() }
            val failed = store.records.value.first()
            assertTrue(failed.failed)
            assertEquals("partition-A", failed.partitionKey)
            assertFalse(failed.toString().contains("private"))

            val call = first.newCall(request.newBuilder().url(request.url.resolve("/wait")!!).build())
            val cancelled = worker.submit { assertThrows(IOException::class.java) { call.execute().close() } }
            assertTrue(received.await(5, TimeUnit.SECONDS))
            call.cancel()
            cancelled.get(5, TimeUnit.SECONDS)
            assertEquals(
                NetworkFailureStage.Cancelled,
                store.records.value
                    .first()
                    .failureStage,
            )
            assertEquals(4, store.records.value.size)
        } finally {
            gate.countDown()
            server.stop(0)
            worker.shutdownNow()
            store.clear()
        }
    }
}
