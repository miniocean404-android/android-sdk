package com.miniocean404.sdk.shared.network

import com.miniocean404.sdk.infrastructure.environment.EnvironmentOwner
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.EnvironmentStartup
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import com.sun.net.httpserver.HttpServer
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class HiltRoutingTest {
    @Test
    fun firstRequestUsesResolvedTargetAndRejectsRedirectBackToSource() {
        val origin = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val target = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val originCount = AtomicInteger()
        val targetCount = AtomicInteger()
        origin.createContext("/") { exchange ->
            exchange.use {
                originCount.incrementAndGet()
                it.sendResponseHeaders(200, -1)
            }
        }
        target.createContext("/test/") { exchange ->
            exchange.use {
                targetCount.incrementAndGet()
                if (it.requestURI.path == "/test/redirect") {
                    it.responseHeaders.add("Location", "http://127.0.0.1:${origin.address.port}/private")
                    it.sendResponseHeaders(302, -1)
                } else {
                    val bytes = "${it.requestURI.toASCIIString()}|${it.requestHeaders.getFirst("Authorization")}".toByteArray()
                    it.sendResponseHeaders(200, bytes.size.toLong())
                    it.responseBody.write(bytes)
                }
            }
        }
        origin.start()
        target.start()
        try {
            val from = ServiceAddress.parse("http://127.0.0.1:${origin.address.port}/prod/")
            val to = ServiceAddress.parse("http://127.0.0.1:${target.address.port}/test/")
            val owner =
                object : EnvironmentOwner {
                    override val environmentStartup = EnvironmentStartup {
                        EnvironmentSnapshot("stage", mapOf("api" to ServiceBinding(from, to, allowCleartext = true)), "device")
                    }
                }
            val client = recordedClient(owner, permitsCleartext = { true }) { false }
            val request = Request.Builder().url(from.url.resolve("first?q=a%2Fb")!!).header("Authorization", "source-only").build()
            client.newCall(request).execute().use { assertEquals("/test/first?q=a%2Fb|null", it.body.string()) }
            val redirect = Request.Builder().url(from.url.resolve("redirect")!!).build()
            assertThrows(IOException::class.java) { client.newCall(redirect).execute().close() }
            assertEquals(2, targetCount.get())
            assertEquals(0, originCount.get())
        } finally {
            origin.stop(0)
            target.stop(0)
        }
    }
}
