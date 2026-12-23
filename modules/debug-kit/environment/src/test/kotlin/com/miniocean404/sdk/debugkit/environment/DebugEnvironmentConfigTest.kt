package com.miniocean404.sdk.debugkit.environment

import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DebugEnvironmentConfigTest {
    private val production = EnvironmentDefinition("Host", mapOf("api" to "https://example.test"))
    private val presets = EnvironmentPresets(1, "host", mapOf("host" to production))
    private val user = EnvironmentDefinition("Office", mapOf("api" to "https://office.test:443/api"))

    @Test
    fun upgradesPreserveEditedEnvironmentsAndRejectConflictingOrUnknownServices() {
        val config =
            presets.defaults().copy(
                environmentId = "office",
                customEnvironments = mapOf("office" to user),
                protocol = ProtocolChoice.HTTPS,
                serviceProtocols = mapOf("api" to ProtocolChoice.HTTP),
                serial = SerialSelection(SerialSource.PRESET, "lab"),
                mode = EnvironmentMode.TEST,
                mockEnabled = mapOf("office" to true),
            )
        val updated = presets.copy(version = 2)
        val migrated = config.migrate(updated)
        assertEquals(config.copy(presetVersion = 2), migrated)
        val result =
            migrated.resolve(updated, "device") { _, target ->
                ServiceBinding(ServiceAddress.parse("https://example.test"), target, allowCleartext = true)
            }
        assertEquals(
            "http://office.test:443/api",
            result
                .service("api")
                .target.url
                .toString(),
        )
        assertThrows(IllegalArgumentException::class.java) { config.migrate(updated.copy(environments = mapOf("office" to user))) }
        assertThrows(IllegalArgumentException::class.java) {
            config.copy(serviceOverrides = mapOf("other" to "https://other.test")).migrate(updated)
        }
        assertThrows(IllegalArgumentException::class.java) { config.copy(environmentId = "removed").migrate(updated) }
    }

    @Test
    fun renameAndModeDoNotChangePartitionWhileEffectiveProtocolDoes() {
        val config = presets.defaults()

        fun partition(
            config: DebugEnvironmentConfig,
            catalog: EnvironmentPresets = presets,
        ): String =
            config
                .resolve(catalog, "host-identity") { _, target ->
                    ServiceBinding(ServiceAddress.parse("https://example.test"), target, allowCleartext = true)
                }.partitionKey
        val original = partition(config)
        val renamed = presets.copy(environments = mapOf("host" to production.copy(displayName = "Renamed")))
        assertEquals(original, partition(config.copy(mode = EnvironmentMode.PRODUCTION), renamed))
        val edited = config.copy(protocol = ProtocolChoice.HTTP)
        assertNotEquals(original, partition(edited))
        assertEquals(original, partition(edited.copy(enabled = false)))
        assertEquals(original, partition(edited.copy(protocol = ProtocolChoice.FOLLOW)))
    }
}
