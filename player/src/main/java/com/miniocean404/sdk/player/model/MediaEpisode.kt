package com.miniocean404.sdk.player.model

public data class MediaEpisode(
    val name: String?,
    val url: String?,
    val artwork: String?,
    val durationMs: Long?,
    val badge: String?,
) {
    public constructor(name: String?, url: String?) : this(name, url, null, null, null)
}
