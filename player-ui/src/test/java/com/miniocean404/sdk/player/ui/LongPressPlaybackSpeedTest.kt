package com.miniocean404.sdk.player.ui

import com.miniocean404.sdk.player.PlayerKv
import org.junit.Assert.assertEquals
import org.junit.Test

class LongPressPlaybackSpeedTest {
    @Test
    fun readsLegacyIntegerAndSavesNewFractionUnderTheSamePreference() {
        val key = PlayerUiKvKeys.LONG_PRESS_SPEED
        val saved = PlayerKv.get<Number>(key)
        try {
            check(PlayerKv.put(key, 6))
            assertEquals(6f, LongPressPlaybackSpeed.read(), 0f)
            assertEquals(6, PlayerKv.get<Int>(key))

            LongPressPlaybackSpeed.save(1.75f)
            assertEquals(1.75f, LongPressPlaybackSpeed.read(), 0f)
            assertEquals(1.75f, PlayerKv.get<Float>(key))
        } finally {
            check(PlayerKv.put(key, saved))
        }
    }
}
