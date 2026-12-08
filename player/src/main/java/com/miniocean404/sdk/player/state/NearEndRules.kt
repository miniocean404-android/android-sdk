package com.miniocean404.sdk.player.state

internal object NearEndRules {
    fun shouldAdvance(
        positionMs: Long,
        durationMs: Long,
        skipEndSeconds: Int,
    ): Boolean {
        if (positionMs == 0L || durationMs == 0L) return false
        if (skipEndSeconds <= 0) return false
        return positionMs + skipEndSeconds * 1000L >= durationMs
    }
}
