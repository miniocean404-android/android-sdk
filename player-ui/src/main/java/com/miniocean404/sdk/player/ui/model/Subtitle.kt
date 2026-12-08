package com.miniocean404.sdk.player.ui.model

public class Subtitle {
    public var name: String? = null

    public var url: String? = null

    @get:JvmName("getIsZip")
    @set:JvmName("setIsZip")
    public var isZip: Boolean = false

    override fun toString(): String = "Subtitle{name='$name', url='$url', isZip=$isZip}"
}
