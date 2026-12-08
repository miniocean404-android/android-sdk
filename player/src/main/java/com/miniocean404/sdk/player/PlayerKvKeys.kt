package com.miniocean404.sdk.player

public object PlayerKvKeys {
    public const val PLAY_RENDER: String = "play_render"
    public const val EXO_DECODE: String = "exo_decode"
    public const val PLAY_SCALE: String = "play_scale"
    internal const val LIVE_PLAY_SCALE = "live_play_scale"
    internal const val PLAYER_IS_LIVE = "player_is_live"
    public const val PLAY_TYPE: String = "play_type"
    public const val M3U8_PURIFY: String = "m3u8_purify"
    public const val AUTO_SWITCH_LINE: String = "auto_switch_line"
    public const val AUTO_SWITCH_LINE_DEFAULT: Boolean = true
    public const val KERNEL_PREWARM: String = "kernel_prewarm"
    public const val KERNEL_PREWARM_DEFAULT: Boolean = true
    public const val PLAY_TUNNEL: String = "play_tunnel"
    public const val PLAY_PREFER_AAC: String = "play_prefer_aac"
    internal const val EXO_VIDEO_DYNAMIC_SCHEDULING = "exo_video_dynamic_scheduling"
    internal const val EXO_VIDEO_DYNAMIC_SCHEDULING_DEFAULT = true
    public const val BUFFER_TIMES: String = "buffer_times"
    public const val BUFFER_TIMES_DEFAULT: Int = 3
    public const val PLAY_CACHE: String = "play_cache"
    internal const val EXO_CACHE_SIZE_MB = "exo_cache_size_mb"
    internal const val EXO_CACHE_SIZE_MB_DEFAULT = 512
    internal const val DOH_URL = "doh_url"
    internal const val ISO_LPCM = "player_iso_lpcm"
    internal const val ISO_LPCM_DEFAULT = true
    internal const val ISO_TRUEHD_CORE = "player_iso_truehd_core"
    internal const val ISO_TRUEHD_CORE_DEFAULT = true
    internal const val ISO_PGS = "player_iso_pgs"
    internal const val ISO_PGS_DEFAULT = true
    public const val ANIME4K_ENABLED: String = "anime4k_enabled"
    public const val ANIME4K_TIER: String = "anime4k_tier"
    public const val ANIME4K_SHARPEN: String = "anime4k_sharpen"
    public const val ANIME4K_DEBLUR: String = "anime4k_deblur"
    public const val PICTURE_PRESET: String = "picture_preset"
    internal const val PICTURE_SATURATION = "picture_saturation"
    internal const val PICTURE_CONTRAST = "picture_contrast"
    internal const val PICTURE_BRIGHTNESS = "picture_brightness"
    internal const val PICTURE_GAMMA = "picture_gamma"
    internal const val PICTURE_HUE = "picture_hue"
    internal const val PICTURE_TEMPERATURE = "picture_temperature"
    internal const val PICTURE_SHARPNESS = "picture_sharpness"
    internal const val PICTURE_SHADOW_LIFT = "picture_shadow_lift"
    public const val PRELOAD_NEXT_EPISODE: String = "preload_next_episode"
    public const val PRELOAD_DURATION: String = "preload_duration"
    public const val PRELOAD_DURATION_DEFAULT: Int = 60
}
