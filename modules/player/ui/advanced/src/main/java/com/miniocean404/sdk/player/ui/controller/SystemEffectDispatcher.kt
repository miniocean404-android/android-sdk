package com.miniocean404.sdk.player.ui.controller

import android.app.Activity
import android.media.AudioManager
import com.miniocean404.sdk.player.ui.setPlayerWindowBrightness

internal sealed interface SystemEffect {
    data class Brightness(
        val value: Float,
    ) : SystemEffect

    data class Volume(
        val index: Int,
    ) : SystemEffect
}

internal class SystemEffectDispatcher(
    private val activity: () -> Activity?,
    private val audio: () -> AudioManager?,
) {
    fun dispatch(effect: SystemEffect) {
        when (effect) {
            is SystemEffect.Brightness -> applyBrightness(effect.value)
            is SystemEffect.Volume -> applyVolume(effect.index)
        }
    }

    private fun applyBrightness(value: Float) {
        activity()?.setPlayerWindowBrightness(value)
    }

    private fun applyVolume(index: Int) {
        audio()?.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0)
    }
}
