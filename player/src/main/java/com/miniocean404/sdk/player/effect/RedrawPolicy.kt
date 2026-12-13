package com.miniocean404.sdk.player.effect

internal object RedrawPolicy {
    @JvmStatic
    fun shouldRedrawOnGeometry(
        sizeChanged: Boolean,
        playing: Boolean,
        redrawReady: Boolean,
    ): Boolean = sizeChanged && !playing && redrawReady

    @JvmStatic
    fun shouldRedrawOnParams(
        playing: Boolean,
        redrawReady: Boolean,
    ): Boolean = !playing && redrawReady
}
