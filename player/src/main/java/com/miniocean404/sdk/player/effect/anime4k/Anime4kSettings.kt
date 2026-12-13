package com.miniocean404.sdk.player.effect.anime4k

import androidx.annotation.StringRes
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.PlayerKvKeys
import com.miniocean404.sdk.player.R

internal const val ANIME4K_ASSET_DIR = "Anime4K/"

internal const val ANIME4K_CLAMP_HIGHLIGHTS = "Anime4K_Clamp_Highlights.glsl"

internal const val ANIME4K_DEBLUR_DOG = "Anime4K_Deblur_DoG.glsl"

private const val RESTORE_CNN_S = "Anime4K_Restore_CNN_S.glsl"
private const val RESTORE_CNN_M = "Anime4K_Restore_CNN_M.glsl"
private const val RESTORE_CNN_L = "Anime4K_Restore_CNN_L.glsl"
private const val UPSCALE_CNN_X2_S = "Anime4K_Upscale_CNN_x2_S.glsl"
private const val UPSCALE_CNN_X2_M = "Anime4K_Upscale_CNN_x2_M.glsl"
private const val UPSCALE_CNN_X2_L = "Anime4K_Upscale_CNN_x2_L.glsl"

public enum class Anime4kTier(
    @StringRes public val labelRes: Int,
    internal val restore: String?,
    internal val upscale: String?,
) {
    Light(R.string.sdk_player_player_anime4k_tier_light, RESTORE_CNN_S, null),
    Standard(R.string.sdk_player_player_anime4k_tier_standard, RESTORE_CNN_S, UPSCALE_CNN_X2_S),
    High(R.string.sdk_player_player_anime4k_tier_high, RESTORE_CNN_M, UPSCALE_CNN_X2_M),
    Ultra(R.string.sdk_player_player_anime4k_tier_ultra, RESTORE_CNN_L, UPSCALE_CNN_X2_L),
    UpscaleOnly(R.string.sdk_player_player_anime4k_tier_upscale, null, UPSCALE_CNN_X2_S),
    ;

    internal val assets: List<String> get() = listOfNotNull(restore, upscale)

    public companion object {
        public val default: Anime4kTier = Standard

        public fun current(): Anime4kTier {
            val name = PlayerKv.get(PlayerKvKeys.ANIME4K_TIER, default.name)
            return entries.firstOrNull { it.name == name } ?: default
        }
    }
}

public object Anime4kSettings {
    internal const val DEFAULT_SHARPEN = 1.00f

    @Volatile
    private var sharpenCached = -1f

    public fun enabled(): Boolean = PlayerKv.get(PlayerKvKeys.ANIME4K_ENABLED, false)

    public fun setEnabled(enabled: Boolean) {
        PlayerKv.put(PlayerKvKeys.ANIME4K_ENABLED, enabled)
    }

    public fun deblur(): Boolean = PlayerKv.get(PlayerKvKeys.ANIME4K_DEBLUR, false)

    public fun setDeblur(enabled: Boolean) {
        PlayerKv.put(PlayerKvKeys.ANIME4K_DEBLUR, enabled)
    }

    public fun sharpen(): Float {
        if (sharpenCached < 0f) {
            sharpenCached = PlayerKv.get(PlayerKvKeys.ANIME4K_SHARPEN, DEFAULT_SHARPEN).coerceIn(0f, 1f)
        }
        return sharpenCached
    }

    public fun setSharpen(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        sharpenCached = clamped
        PlayerKv.put(PlayerKvKeys.ANIME4K_SHARPEN, clamped)
    }
}

public object Anime4kStatus {
    @Volatile
    private var failed = false

    internal fun unavailable(): Boolean = failed

    internal fun onBuildSucceeded() {
        failed = false
    }

    internal fun onBuildFailed() {
        failed = true
    }

    @Volatile
    private var bypassed = false

    public fun bypass(): Boolean = bypassed

    internal fun setBypass(value: Boolean) {
        bypassed = value
    }
}
