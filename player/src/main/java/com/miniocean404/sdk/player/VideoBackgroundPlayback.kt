package com.miniocean404.sdk.player

public object VideoBackgroundPlayback {
    private const val KEY = "video_background_playback"

    public var enabled: Boolean
        get() = PlayerKv.get(KEY, true)
        set(value) {
            check(PlayerKv.put(KEY, value)) { "无法保存后台播放偏好：$KEY=$value" }
        }
}
