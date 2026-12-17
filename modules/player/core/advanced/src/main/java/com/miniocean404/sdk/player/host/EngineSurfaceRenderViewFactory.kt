package com.miniocean404.sdk.player.host

import android.content.Context

internal class EngineSurfaceRenderViewFactory : PlayerRenderViewFactory() {
    internal companion object {
        @JvmStatic
        fun create(): EngineSurfaceRenderViewFactory = EngineSurfaceRenderViewFactory()
    }

    override fun createRenderView(context: Context): PlayerRenderView = EngineSurfaceRenderView(context)
}
