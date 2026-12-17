package com.miniocean404.sdk.player.host

import android.content.Context

public class EngineTextureRenderViewFactory : PlayerRenderViewFactory() {
    public companion object {
        @JvmStatic
        public fun create(): EngineTextureRenderViewFactory = EngineTextureRenderViewFactory()
    }

    override fun createRenderView(context: Context): PlayerRenderView = EngineTextureRenderView(context)
}
