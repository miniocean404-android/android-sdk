package com.miniocean404.sdk.player.port

public interface MagnetHandler {
    public fun isMagnetUrl(url: String): Boolean

    public fun play(
        url: String,
        callback: Callback,
    ): Boolean

    public interface Callback {
        public fun status(
            code: Int,
            info: String,
        )

        public fun list(urlMap: MutableMap<Int, String>)

        public fun play(url: String)
    }
}
