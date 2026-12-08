package com.miniocean404.sdk.player.ui.state

import com.miniocean404.sdk.player.EpisodeRepeat
import com.miniocean404.sdk.player.PlaybackSleepTimer
import kotlinx.coroutines.flow.StateFlow

internal interface PlayerMoreActions {
    val openAudioPlayback: (() -> Unit)?
    val sleepTimer: PlaybackSleepTimer
    val repeat: StateFlow<EpisodeRepeat>

    fun selectRepeat(value: EpisodeRepeat)

    fun forgetTracks()

    fun sourceQualities(): List<String>

    fun selectSourceQuality(index: Int)
}
