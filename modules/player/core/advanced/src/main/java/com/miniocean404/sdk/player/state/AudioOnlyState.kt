package com.miniocean404.sdk.player.state

internal enum class AudioOnlyState {
    OFF,
    FORCED,
    CONFIRMED,
}

internal object AudioOnlyRules {
    fun state(
        forced: Boolean,
        confirmed: Boolean,
        trackAudioOnly: () -> Boolean?,
    ): AudioOnlyState {
        if (confirmed || trackAudioOnly() == true) return AudioOnlyState.CONFIRMED
        return if (forced) AudioOnlyState.FORCED else AudioOnlyState.OFF
    }
}
