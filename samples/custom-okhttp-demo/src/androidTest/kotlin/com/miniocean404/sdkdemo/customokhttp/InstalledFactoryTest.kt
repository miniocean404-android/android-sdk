package com.miniocean404.sdkdemo.customokhttp

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class InstalledFactoryTest {
    @Test
    fun installedAppRecordsLoopbackRequest() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as DiagnosticApplication
        val worker = Executors.newSingleThreadExecutor()
        try {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                server.soTimeout = 5000
                val served =
                    worker.submit<String> {
                        server.accept().use { socket ->
                            socket.soTimeout = 5000
                            val input = socket.getInputStream().bufferedReader()
                            val request = input.readLine()
                            while (requireNotNull(input.readLine()).isNotEmpty()) Unit
                            socket.getOutputStream().write(
                                "HTTP/1.1 200 OK\r\nContent-Length: 8\r\nConnection: close\r\n\r\nreceived".toByteArray(),
                            )
                            request
                        }
                    }
                val before = app.recordCount()
                assertEquals("received", app.fetch("http://127.0.0.1:${server.localPort}/check"))
                assertEquals("GET /check HTTP/1.1", served.get(5, TimeUnit.SECONDS))
                assertEquals(before + 1, app.recordCount())
            }
        } finally {
            worker.shutdownNow()
        }
    }
}
