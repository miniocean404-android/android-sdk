package com.miniocean404.sdk.infrastructure.environment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class EnvironmentSnapshotTest {
    @Test
    fun serviceAddressesPreserveExplicitPortsAndEncodedUrlComponents() {
        val explicit = ServiceAddress.parse("https://[::1]:443/api%2Fv1?q=x%26y")
        assertEquals(443, explicit.explicitPort)
        assertEquals("http://[::1]:443/api%2Fv1?q=x%26y", explicit.withScheme("http").url.toString())
        val implicit = ServiceAddress.parse("https://example.test/api")
        assertNull(implicit.explicitPort)
        assertEquals(80, implicit.withScheme("http").url.port)
        listOf("ftp://example.test", "https://user@example.test/", "https://example.test:0/").forEach {
            assertThrows(IllegalArgumentException::class.java) { ServiceAddress.parse(it) }
        }
    }

    @Test
    fun partitionFollowsTheFrozenEffectiveMappingAndIdentity() {
        val address = ServiceAddress.parse("https://example.test/api")
        val redirects = mutableSetOf("api")
        val binding = ServiceBinding(address, address, "account", allowedRedirectServiceIds = redirects)
        val services = mutableMapOf("api" to binding)
        val original = EnvironmentSnapshot("production", services, "identity")
        redirects.clear()
        services.clear()
        assertEquals(setOf("api"), original.service("api").allowedRedirectServiceIds)
        val normalized = ServiceAddress.parse("https://EXAMPLE.test:443/api")
        val equivalent = ServiceBinding(normalized, address, "account", allowedRedirectServiceIds = setOf("api"))

        fun key(
            identity: String,
            service: ServiceBinding,
        ) = EnvironmentSnapshot("production", mapOf("api" to service), identity).partitionKey
        assertEquals(original.partitionKey, key("identity", equivalent))
        assertNotEquals(original.partitionKey, key("other", equivalent))
        assertNotEquals(original.partitionKey, key("identity", ServiceBinding(address, address, "other")))
        assertThrows(IllegalArgumentException::class.java) { original.service("unknown") }
    }
}
