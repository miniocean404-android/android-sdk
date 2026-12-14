package com.miniocean404.sdk.player.ui

import com.miniocean404.sdk.player.PlayerKv

public object LongPressPlaybackSpeed {
    public fun read(): Float =
        PlayerKv.get<Number>(PlayerUiKvKeys.LONG_PRESS_SPEED)?.toFloat()
            ?: PlayerUiKvKeys.LONG_PRESS_SPEED_DEFAULT.toFloat()

    public fun save(speed: Float) {
        require(speed.isFinite() && speed in 0.25f..10f) { "无效的长按播放倍率：$speed" }
        check(PlayerKv.put(PlayerUiKvKeys.LONG_PRESS_SPEED, speed)) { "无法保存长按播放倍率：$speed" }
    }
}
