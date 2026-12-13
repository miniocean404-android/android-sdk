package com.miniocean404.sdk.player.port

import com.miniocean404.sdk.player.model.SourceInfo

public interface DanmakuGateway {
    public fun canSearch(source: SourceInfo?): Boolean

    public fun search(
        vodName: String,
        seriesName: String,
        callback: SearchCallback,
    )

    public fun cancelSearch()

    public interface SearchCallback {
        public fun onFound(url: String)

        public fun onNotFound()
    }
}
