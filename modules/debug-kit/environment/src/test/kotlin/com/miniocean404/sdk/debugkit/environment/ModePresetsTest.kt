package com.miniocean404.sdk.debugkit.environment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ModePresetsTest {
    private val lab = EnvironmentDefinition("测试", mapOf("api" to "https://lab.example", "file" to "https://files.lab.example"))
    private val prod = EnvironmentDefinition("正式", mapOf("api" to "https://example.com", "file" to "https://files.example.com"))
    private val presets = EnvironmentPresets(1, "prod", mapOf("prod" to prod, "lab" to lab))

    @Test
    fun customToProductionThenTestPreservesHistoryAndRestoresTargetChoices() {
        val modes = ModePresets("lab", "device-1", mapOf("api" to ProtocolChoice.HTTP))
        val original =
            presets.defaults().copy(
                environmentId = "office",
                customEnvironments = mapOf("office" to lab),
                serviceOverrides = mapOf("file" to "https://other.example"),
                serial = SerialSelection(SerialSource.CUSTOM, "my-device"),
                mockEnabled = mapOf("prod" to true, "lab" to true),
            )
        val production = modes.select(presets, original, EnvironmentMode.PRODUCTION)
        assertEquals("prod", production.environmentId)
        assertEquals(original.customEnvironments, production.customEnvironments)
        assertEquals(emptyMap<String, String>(), production.serviceOverrides)
        assertEquals(SerialSelection(), production.serial)
        assertEquals(ProtocolChoice.HTTPS, production.protocol)
        assertEquals(mapOf("prod" to false, "lab" to true), production.mockEnabled)
        assertEquals(EnvironmentMode.PRODUCTION, modes.actual(presets, production))
        val test = modes.select(presets, production, EnvironmentMode.TEST)
        assertEquals("lab", test.environmentId)
        assertEquals(ProtocolChoice.HTTPS, test.protocol)
        assertEquals(mapOf("api" to ProtocolChoice.HTTP), test.serviceProtocols)
        assertEquals(SerialSelection(SerialSource.PRESET, "device-1"), test.serial)
        assertEquals(true, test.mockEnabled["lab"])
        assertEquals(EnvironmentMode.TEST, modes.actual(presets, test))
        assertEquals(EnvironmentMode.CUSTOM, modes.actual(presets, test.copy(serial = SerialSelection())))
    }

    @Test
    fun missingPresetsCannotProduceACandidateAndColdStartPolicyWins() {
        val first = presets.defaults()
        val modes = ModePresets("lab")
        assertThrows(IllegalArgumentException::class.java) { ModePresets(null).select(presets, first, EnvironmentMode.TEST) }
        val test = modes.select(presets, first, EnvironmentMode.TEST)
        assertEquals(false, test.mockEnabled["lab"] == true)
        assertEquals(SerialSelection(), test.serial)
        val forced = test.copy(disableMockOnColdStart = true, mockEnabled = mapOf("lab" to true))
        assertEquals(false, modes.select(presets, forced, EnvironmentMode.TEST).mockEnabled["lab"])
    }
}
