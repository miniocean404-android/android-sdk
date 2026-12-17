package com.miniocean404.sdk.player.model

public data class PlaybackMedia(
    val id: String,
    val name: String,
    val pic: String?,
    val playFlag: String?,
    val playIndex: Int,
    val sourceKey: String?,
    val series: Map<String?, List<MediaEpisode>>?,
    val playNote: String = "",
    val playerCfg: String = "",
)
