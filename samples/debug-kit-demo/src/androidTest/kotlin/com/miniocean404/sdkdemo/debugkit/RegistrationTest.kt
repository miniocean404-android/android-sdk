package com.miniocean404.sdkdemo.debugkit

import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.debugkit.environment.ProtocolChoice
import com.miniocean404.sdk.debugkit.environment.SerialSelection
import com.miniocean404.sdk.debugkit.environment.SerialSource
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.net.InetAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class RegistrationTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SampleApplication

    @Test
    fun firstRegistrationUsesTheRestoredProcessSnapshotAndDatabase() =
        runBlocking {
            val business = app.business()
            val snapshot = app.environmentStartup.await()
            assertSame(
                snapshot,
                app.debugKit.session.environmentStartup
                    .requireReady(),
            )
            assertSame(snapshot, business.snapshot)
            assertEquals(snapshot.partitionKey, app.database.partition().key())
            val args = InstrumentationRegistry.getArguments()
            val expectedEnvironment = args.getString("environment") ?: "production"
            val expectedSerial = args.getString("serial") ?: "HOST-0000"
            assertEquals(expectedEnvironment, snapshot.environmentId)
            verifyRegistration(business, expectedSerial, args.getString("mockStatus")?.toInt())
        }

    @Test
    fun localRegistrationChangesIdentityAndRestoresTheOriginalPartition() =
        runBlocking {
            val kit = app.debugKit
            val active = app.environmentStartup.await()
            val base =
                requireNotNull(kit.session.config.value).copy(
                    enabled = true,
                    environmentId = "test",
                    protocol = ProtocolChoice.HTTP,
                    serviceProtocols = emptyMap(),
                    serviceOverrides = emptyMap(),
                )
            val partitions =
                listOf("A" to "TEST-0001", "B" to "TEST-0002", "A" to "TEST-0001").map { (id, expected) ->
                    val config = base.copy(serial = SerialSelection(SerialSource.PRESET, id))
                    val snapshot = kit.session.preview(config)
                    app.createBusiness(snapshot, config).use { business -> verifyRegistration(business, expected) }
                    snapshot.partitionKey
                }
            assertNotEquals(partitions[0], partitions[1])
            assertEquals(partitions[0], partitions[2])
            assertSame(active, app.environmentStartup.requireReady())
        }

    private fun verifyRegistration(
        business: RegistrationClient,
        expectedSerial: String,
        mockStatus: Int? = null,
    ) {
        val target =
            business.snapshot
                .service("api")
                .target.url
        val loopback = InetAddress.getByName("127.0.0.1")
        val builder =
            OkHttpClient.Builder().proxy(Proxy.NO_PROXY).dns(
                object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        require(hostname == target.host)
                        return listOf(loopback)
                    }
                },
            )
        MockWebServer().use { server ->
            if (target.isHttps) {
                val certificate = HeldCertificate.Builder().addSubjectAlternativeName(target.host).build()
                val serverTrust = HandshakeCertificates.Builder().heldCertificate(certificate).build()
                val clientTrust = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
                server.useHttps(serverTrust.sslSocketFactory())
                builder.sslSocketFactory(clientTrust.sslSocketFactory(), clientTrust.trustManager)
            }
            server.start(loopback, target.port)
            server.enqueue(MockResponse.Builder().code(204).build())
            assertEquals(mockStatus ?: 204, business.register(builder))
            if (mockStatus != null) {
                assertEquals(0, server.requestCount)
                return
            }
            val request = requireNotNull(server.takeRequest(3, TimeUnit.SECONDS))
            val path = target.encodedPath.trimEnd('/') + "/register"
            assertEquals(path, request.url.encodedPath)
            assertEquals(expectedSerial, request.url.queryParameter("device_sn"))
            assertEquals(expectedSerial, request.headers["X-Device-SN"])
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec("sample-fixture-key".toByteArray(), "HmacSHA256"))
            val proof = mac.doFinal("GET\n$path\n$expectedSerial".toByteArray()).toHexString()
            assertEquals(proof, request.headers["X-Demo-Signature"])
            assertEquals(1, server.requestCount)
        }
    }
}
