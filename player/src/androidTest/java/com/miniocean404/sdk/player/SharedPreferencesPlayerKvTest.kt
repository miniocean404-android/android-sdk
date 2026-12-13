package com.miniocean404.sdk.player

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedPreferencesPlayerKvTest {
    @Test
    fun settingsAndTrackMemorySurviveBackendRecreation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "player_kv_test_${System.nanoTime()}"
        try {
            val first = SharedPreferencesPlayerKv(context.getSharedPreferences(name, Context.MODE_PRIVATE))
            first.put("decode", "软解码")
            first.put("scale", 3)
            first.put("progress", 42_000L)
            first.put("speed", 1.5f)
            first.put("danmu", false)

            val recreated = SharedPreferencesPlayerKv(context.getSharedPreferences(name, Context.MODE_PRIVATE))
            assertEquals("软解码", recreated.get("decode", "硬解码"))
            assertEquals(3, recreated.get("scale", 0))
            assertEquals(42_000L, recreated.get("progress", 0L))
            assertEquals(1.5f, recreated.get("speed", 1f))
            assertFalse(recreated.get("danmu", true))
            recreated.delete("progress")
            assertFalse(recreated.contains("progress"))
        } finally {
            context.deleteSharedPreferences(name)
        }
    }
}
