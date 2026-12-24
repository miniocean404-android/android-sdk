package com.miniocean404.sdk.debugkit.environment

import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProtocolPolicyTest {
    @Test
    fun cleartextRequiresTheExactHostGrantPlatformPermissionAndApprovedSerial() {
        val allowed = "http://loopback.example:8080/v1/?scope=test"
        val denied = "http://denied.example/"
        val policy = ProtocolPolicy(mapOf("api" to setOf(allowed, denied)), setOf("api"))

        fun validate(
            url: String,
            id: String = "api",
            serial: Boolean = true,
        ) = policy.validate(id, ServiceAddress.parse(url), serial)

        validate(allowed)
        validate("https://denied.example/", serial = false)
        assertThrows(IllegalArgumentException::class.java) { validate(allowed, serial = false) }
        assertThrows(IllegalArgumentException::class.java) { validate(allowed, id = "files") }
        assertThrows(IllegalArgumentException::class.java) { validate(allowed.replace(":8080", ":8081")) }
        assertThrows(IllegalArgumentException::class.java) { validate(allowed.replace("/v1/", "/v2/")) }
        assertThrows(IllegalArgumentException::class.java) { validate(allowed.replace("scope=test", "scope=prod")) }
        assertThrows(IllegalArgumentException::class.java) { validate(denied) }
    }

    @Test
    fun savedProtocolChoicesResolveTheSameAddressesAfterReopening() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val services = mapOf("api" to "https://loopback.example/v1/%2F?q=%2B", "files" to "http://files.example:80/v2/")
            val presets = EnvironmentPresets(1, "test", mapOf("test" to EnvironmentDefinition("测试", services)))
            val draft = presets.defaults().copy(protocol = ProtocolChoice.HTTP, serviceProtocols = mapOf("files" to ProtocolChoice.HTTPS))
            val version = System.nanoTime().ushr(1) + 1
            EnvironmentConfigStore(context).save(version, draft)
            val restored = EnvironmentConfigStore(context).read(version)
            assertEquals(draft, restored)
            val snapshot =
                restored.resolve(presets, "test-device") { _, target ->
                    ServiceBinding(target, target, allowCleartext = !target.url.isHttps)
                }
            assertEquals(
                "http://loopback.example/v1/%2F?q=%2B",
                snapshot
                    .service("api")
                    .target.url
                    .toString(),
            )
            assertEquals(
                80,
                snapshot
                    .service("api")
                    .target.url.port,
            )
            assertEquals(
                "https://files.example:80/v2/",
                snapshot
                    .service("files")
                    .target.url
                    .toString(),
            )
        }
}
