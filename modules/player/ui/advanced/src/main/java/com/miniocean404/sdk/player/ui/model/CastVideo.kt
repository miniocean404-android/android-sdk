package com.miniocean404.sdk.player.ui.model

import java.util.HashMap

public class CastVideo(
    public val url: String,
    public val name: String?,
    rawHeaders: HashMap<String, String>?,
    public val position: Long,
) {
    public val headers: HashMap<String, String> = rawHeaders ?: HashMap()
}
