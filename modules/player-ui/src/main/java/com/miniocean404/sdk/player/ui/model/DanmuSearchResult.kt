package com.miniocean404.sdk.player.ui.model

public class DanmuSearchResult(
    name: String?,
    url: String?,
    isBuiltIn: Boolean,
) {
    private val rawName: String? = name
    private val rawUrl: String? = url
    private val builtIn: Boolean = isBuiltIn

    public val name: String
        get() = if (rawName.isNullOrEmpty()) url else rawName

    public val url: String
        get() = rawUrl ?: ""

    public val isBuiltIn: Boolean
        get() = builtIn
}
