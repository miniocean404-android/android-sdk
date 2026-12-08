package com.miniocean404.sdk.player.host

internal interface TextureRenderHost {
    fun setOnSurfaceReadyListener(listener: Runnable?)

    fun setOutputSize(
        width: Int,
        height: Int,
    )
}
