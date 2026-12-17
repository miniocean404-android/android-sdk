package com.miniocean404.sdk.player.engine

internal object CodecPreferences {
    @Volatile
    private var preferSoftware = false

    @JvmStatic
    fun setPreferSoftwareDecode(prefer: Boolean) {
        preferSoftware = prefer
    }

    @JvmStatic
    fun isPreferSoftwareDecode(): Boolean = preferSoftware
}
