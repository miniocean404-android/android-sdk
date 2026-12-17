package com.miniocean404.sdk.player.ui

import com.miniocean404.sdk.player.effect.PictureEffectUnavailableReason
import com.miniocean404.sdk.player.effect.PicturePreset
import com.miniocean404.sdk.player.effect.PictureProfile
import com.miniocean404.sdk.player.ui.state.ParamsChoice
import com.miniocean404.sdk.player.ui.state.ParamsPanel
import com.miniocean404.sdk.player.ui.state.ParamsSheetState
import com.miniocean404.sdk.player.ui.state.PictureParamsState
import com.miniocean404.sdk.player.ui.state.PlaybackSpeedState
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerUiStateTest {
    @Test
    fun playbackModeMenuKeepsControlsActiveUntilDismissed() {
        val state = PlayerUiState()
        state.updatePlaybackModeMenuExpanded(true)
        assertTrue(state.overlayPanelOpen)

        state.clearOverlays()
        assertFalse(state.playbackModeMenuExpanded)
        assertFalse(state.overlayPanelOpen)
    }

    @Test
    fun paramsPanelsShareStateAndClearResetsMode() {
        val state = PlayerUiState()
        val sheet = paramsSheet()

        state.openParamsSheet(sheet, ParamsPanel.More)
        assertTrue(state.overlayPanelOpen)
        assertEquals(ParamsPanel.More, state.paramsPanel)
        assertSame(sheet, state.paramsSheet)

        state.openParamsSheet(sheet, ParamsPanel.Speed)
        assertTrue(state.overlayPanelOpen)
        assertEquals(ParamsPanel.Speed, state.paramsPanel)
        assertSame(sheet, state.paramsSheet)

        state.clearOverlays()
        assertFalse(state.overlayPanelOpen)
        assertEquals(ParamsPanel.More, state.paramsPanel)
        assertNull(state.paramsSheet)
    }

    @Test fun writingKeepsItsSourceWhenCancelledOrSent() {
        val ui = PlayerUiState()
        val composer = ui.danmuComposer
        composer.open()
        composer.close()
        assertFalse(ui.overlayPanelOpen)

        val more = paramsSheet()
        ui.openParamsSheet(more, ParamsPanel.More)
        composer.open()
        composer.insert("第二集")
        assertNull(ui.visibleParamsSheet)
        composer.close()
        assertSame(more, ui.visibleParamsSheet)
        composer.open()
        assertEquals("第二集", composer.draft.text)
        assertTrue(composer.send { _, _, _, _ -> true })
        assertSame(more, ui.visibleParamsSheet)
    }

    private fun paramsSheet(): ParamsSheetState {
        val choice = ParamsChoice(listOf("1.0x"), 0) {}
        val picture =
            PictureParamsState(
                preset = PicturePreset.Original,
                tuning = PictureProfile(),
                unavailableReason = PictureEffectUnavailableReason.None,
                anime4kTierText = "",
                anime4kEnabled = false,
                anime4kUnavailable = false,
                anime4kSharpen = 0f,
                anime4kDeblur = false,
                onAnime4kToggled = {},
                onAnime4kSharpenChanged = {},
                onAnime4kDeblurToggled = {},
                onPresetSelected = {},
                onTuningChanged = {},
                onReset = {},
                onCompareChanged = {},
            )
        return ParamsSheetState(
            speed = PlaybackSpeedState(1f) {},
            player = choice,
            scale = choice,
            picture = picture,
            timeStartText = "",
            timeEndText = "",
            onSetTimeStart = {},
            onSetTimeEnd = {},
            onResetTime = {},
            onSearchDanmu = null,
            skipMarks = true,
            onSkipMarks = {},
        )
    }
}
