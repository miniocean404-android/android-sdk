package com.miniocean404.sdk.player

public object VideoOrientation {
    @JvmStatic
    public fun isPortrait(
        width: Int,
        height: Int,
    ): Boolean = width > 0 && height > width

    @JvmStatic
    public fun isUsableSize(
        width: Int,
        height: Int,
    ): Boolean = width > 0 && height > 0
}
