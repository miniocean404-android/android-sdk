package com.miniocean404.sdk.player.ui

import com.miniocean404.sdk.player.PlayerKv

internal enum class HoldGestureSetting(
    val key: String,
    val defaultEnabled: Boolean,
) {
    Lock(PlayerUiKvKeys.HOLD_LOCK_ENABLED, true),
    Rewind(PlayerUiKvKeys.HOLD_REWIND_ENABLED, false),
    ;

    fun read(): Boolean = PlayerKv.get<Boolean>(key) ?: defaultEnabled

    fun save(enabled: Boolean) {
        check(PlayerKv.put(key, enabled)) { "无法保存播放器手势设置：$key=$enabled" }
    }
}
