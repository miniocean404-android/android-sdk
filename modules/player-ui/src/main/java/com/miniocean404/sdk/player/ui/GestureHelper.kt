package com.miniocean404.sdk.player.ui

import com.miniocean404.sdk.player.PlayerKv

internal object GestureHelper {
    @JvmStatic
    fun isControlDisabled(): Boolean = PlayerKv.get(PlayerUiKvKeys.GESTURE_CONTROL_DISABLED, false)

    @JvmStatic
    fun setControlDisabled(disabled: Boolean) {
        PlayerKv.put(PlayerUiKvKeys.GESTURE_CONTROL_DISABLED, disabled)
    }
}
