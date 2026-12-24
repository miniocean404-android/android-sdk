package com.miniocean404.sdk.debugkit.environment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SerialPolicyTest {
    private val host = SerialSelection()
    private val first = SerialSelection(SerialSource.PRESET, "lab-a")
    private val second = SerialSelection(SerialSource.PRESET, "lab-b")
    private val custom = SerialSelection(SerialSource.CUSTOM, "TEST-999")
    private val presets = mapOf("lab-a" to "TEST-101", "lab-b" to "TEST-102")

    @Test
    fun switchingSourcesUsesStableIdentitiesAndRestoringHostReusesOriginalPartition() {
        var hostValue = "HOST-123"
        val policy = SerialPolicy({ hostValue }, presets, setOf("api")) { true }
        val original = policy.identity(host)
        hostValue = "HOST-456"

        assertEquals("HOST-123", policy.value(host))
        assertEquals("TEST-101", policy.value(first))
        assertEquals("TEST-102", policy.value(second))
        assertNotEquals(original, policy.identity(first))
        assertNotEquals(policy.identity(first), policy.identity(second))
        assertEquals(policy.identity(first), policy.identity(SerialSelection(SerialSource.CUSTOM, "TEST-101")))
        assertFalse(policy.identity(first).contains("TEST-101"))
        assertEquals(original, policy.identity(host))
        assertEquals(setOf("HOST-123", "TEST-101", "TEST-102", "TEST-999"), policy.redactions(custom))
    }

    @Test
    fun restrictsOverridesToAuthorizedServicesAndValidDeviceValues() {
        val allowed = mutableSetOf("api")
        val policy = SerialPolicy({ "HOST-123" }, presets, allowed) { it.matches(Regex("[A-Z]+-[0-9]+")) }
        allowed += "cdn"
        assertTrue(policy.allowed("api"))
        assertFalse(policy.allowed("cdn"))
        val invalid = SerialSelection(SerialSource.CUSTOM, "invalid-secret")
        val error = assertThrows(IllegalArgumentException::class.java) { policy.value(invalid) }
        assertFalse(error.message.orEmpty().contains("invalid-secret"))
        assertThrows(IllegalArgumentException::class.java) { policy.value(SerialSelection(SerialSource.PRESET, "missing")) }
        assertThrows(IllegalArgumentException::class.java) { SerialSelection(SerialSource.CUSTOM, "  ") }

        val unbound = SerialPolicy({ "HOST-123" }, presets, emptySet()) { true }
        assertEquals("HOST-123", unbound.value(host))
        assertThrows(IllegalArgumentException::class.java) { unbound.value(first) }
        assertThrows(IllegalArgumentException::class.java) { unbound.value(custom) }
    }
}
