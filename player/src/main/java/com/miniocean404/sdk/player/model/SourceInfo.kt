package com.miniocean404.sdk.player.model

public data class SourceInfo(
    val key: String,
    val name: String,
    val type: Int,
    val danmakuEnabled: Boolean,
    val playerType: Int = 0,
    val playTimeoutSeconds: Int = 15,
    val clickSelector: String? = null,
)
