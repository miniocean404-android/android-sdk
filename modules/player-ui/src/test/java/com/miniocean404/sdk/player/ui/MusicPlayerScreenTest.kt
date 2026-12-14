package com.miniocean404.sdk.player.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.miniocean404.sdk.player.ui.music.MusicGlassConfig
import com.miniocean404.sdk.player.ui.music.MusicPlayerScreen
import com.miniocean404.sdk.player.ui.music.MusicPlayerState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h915dp-port-mdpi")
class MusicPlayerScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun musicControlsAndQueueWorkWithOnlyMaterialThemeOnOlderAndroid() {
        val state =
            MusicPlayerState().apply {
                applyMeta("专辑", "第一首", "本地", "", listOf("第一首", "第二首"), 0, "album")
                applyTick(0L, 60_000L, buffering = false, playing = false)
            }
        var toggleCount = 0
        var selected: Int? = null
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                MusicPlayerScreen(
                    state = state,
                    glassConfig = MusicGlassConfig(true, 5f, 30f, 0.5f, true),
                    artworkColorScheme = null,
                    onBack = {},
                    onTogglePlay = { toggleCount++ },
                    onPrevious = {},
                    onNext = {},
                    onSeek = {},
                    onSelectQueue = { selected = it },
                    onCyclePlayMode = {},
                    onToggleCollect = {},
                    onCast = {},
                )
            }
        }
        compose.onNodeWithTag("avbox_music_back").assertIsDisplayed()
        compose.onNodeWithTag("avbox_music_play_pause").performClick()
        compose.onNodeWithTag("avbox_music_queue").performClick()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        compose.onNodeWithTag("avbox_music_queue_1").assertIsDisplayed().performClick()
        compose.onNodeWithTag("avbox_music_queue_1").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, toggleCount)
            assertEquals(1, selected)
        }
    }
}
