package com.miniocean404.sdk.debugkit.ui

import android.content.Intent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickEntryTest {
    @Test
    fun externalRequestsRequireAnEnabledEntryAndNoPayload() {
        val enabled = EntryOptions(shortcut = true)
        assertTrue(enabled.accepts(Intent(SHORTCUT_ACTION)))
        assertFalse(EntryOptions().accepts(Intent(SHORTCUT_ACTION)))
        assertFalse(enabled.accepts(Intent(NOTIFICATION_ACTION)))
        assertFalse(enabled.accepts(Intent(SHORTCUT_ACTION).putExtra("environment", "prod")))
        assertFalse(enabled.accepts(Intent("clean")))
    }

    @Test
    fun shakeRequiresAccelerationAndRespectsMonotonicCooldown() {
        val gate = ShakeGate()
        assertFalse(gate.accept(0f, 0f, 9.81f, 100L, 2, 2))
        assertTrue(gate.accept(25f, 0f, 0f, 100L, 2, 2))
        assertFalse(gate.accept(25f, 0f, 0f, 2099L, 2, 2))
        assertTrue(gate.accept(25f, 0f, 0f, 2100L, 2, 2))
    }
}
