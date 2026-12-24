package com.miniocean404.sdkdemo.asmokhttp

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.ProxySelector
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CaptureTest {
    @Test
    fun installedApplicationRecordsEachEligibleRequestExactlyOnce() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as CaptureApplication
        val expected = mapOf("independent" to 1, "explicit" to 1, "derived" to 1, "excluded" to 0)
        // The test APK uses platform sockets so QA may freely shrink the target's OkHttp.
        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 15000
            val executor = Executors.newSingleThreadExecutor()
            val previousProxy = ProxySelector.getDefault()
            try {
                // Exercise the no-argument constructor without routing loopback traffic to the device's HTTP proxy.
                ProxySelector.setDefault(null)
                val received =
                    executor.submit<List<String>> {
                        expected.map {
                            server.accept().use { socket ->
                                socket.soTimeout = 5000
                                val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                                val requestLine = checkNotNull(reader.readLine())
                                while (checkNotNull(reader.readLine()).isNotEmpty()) {
                                    // Consume the headers before closing the connection.
                                }
                                val response = "HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: 2\r\n\r\nok"
                                socket.getOutputStream().write(response.toByteArray(Charsets.US_ASCII))
                                requestLine
                            }
                        }
                    }
                expected.forEach { (factory, count) ->
                    assertEquals(factory, count, app.fetch(factory, "http://127.0.0.1:${server.localPort}/$factory"))
                }
                assertEquals(expected.keys.map { "GET /$it HTTP/1.1" }, received.get(5, TimeUnit.SECONDS))
            } finally {
                ProxySelector.setDefault(previousProxy)
                executor.shutdownNow()
            }
        }
    }
}
