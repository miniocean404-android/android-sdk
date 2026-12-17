package com.miniocean404.sdk.player.port

import org.json.JSONObject

public interface PlayFetcher {
    public val playResults: kotlinx.coroutines.flow.Flow<JSONObject?>

    public val preloadResults: kotlinx.coroutines.flow.Flow<JSONObject?>

    public fun getPlay(
        sourceKey: String?,
        flag: String?,
        progressKey: String?,
        url: String?,
        subtitleCacheKey: String?,
    )

    public fun getPlayForPreload(
        sourceKey: String?,
        playFlag: String?,
        progressKey: String?,
        url: String?,
        subtitleKey: String?,
    )

    public fun cancelPlayRequest()
}
