package com.miniocean404.sdk.player.host

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import com.miniocean404.sdk.player.KernelPlayer

public interface PlayerRenderView {
    public fun attachToPlayer(player: KernelPlayer)

    public fun setVideoSize(
        videoWidth: Int,
        videoHeight: Int,
    )

    public fun setVideoRotation(degree: Int)

    public fun setScaleType(scaleType: Int)

    public fun getView(): View

    public fun doScreenShot(): Bitmap?

    public fun release()
}

public abstract class PlayerRenderViewFactory {
    public abstract fun createRenderView(context: Context): PlayerRenderView
}
