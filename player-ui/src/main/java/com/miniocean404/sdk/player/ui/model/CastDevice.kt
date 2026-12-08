package com.miniocean404.sdk.player.ui.model

import android.text.TextUtils

public class CastDevice(
    public val type: Int,
    public val id: String?,
    public val name: String?,
) {
    public fun getDisplayName(): String = (if (type == TYPE_DLNA) "DLNA  " else "TVBox  ") + name

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CastDevice) return false
        return type == other.type && TextUtils.equals(id, other.id)
    }

    override fun hashCode(): Int = (type * 31) + (id?.hashCode() ?: 0)

    public companion object {
        const val TYPE_TVBOX = 1
        const val TYPE_DLNA = 2

        fun dlna(device: org.fourthline.cling.model.meta.RemoteDevice): CastDevice =
            CastDevice(TYPE_DLNA, device.identity.udn.identifierString, device.details.friendlyName)

        @JvmStatic
        fun tvbox(host: String?): CastDevice = CastDevice(TYPE_TVBOX, host, "TVBox $host")
    }
}
