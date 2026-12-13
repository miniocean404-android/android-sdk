package com.miniocean404.sdk.player.ui

import android.app.Activity
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.PlayerKvKeys

public object SubtitleHelper {
    @JvmStatic
    internal fun getSubtitleTextAutoSize(activity: Activity?): Int {
        val screenSqrt = UiPlayerUtils.getSqrt(activity ?: return 16)
        var subtitleTextSize = 16
        if (screenSqrt > 7.0 && screenSqrt <= 13.0) {
            subtitleTextSize = 24
        } else if (screenSqrt > 13.0 && screenSqrt <= 50.0) {
            subtitleTextSize = 36
        } else if (screenSqrt > 50.0) {
            subtitleTextSize = 46
        }
        return subtitleTextSize
    }

    @JvmStatic
    public fun getTextSize(activity: Activity?): Int {
        val autoSize = getSubtitleTextAutoSize(activity)
        val subtitleConfigSize = PlayerKv.get(PlayerUiKvKeys.SUBTITLE_TEXT_SIZE, autoSize)
        return subtitleConfigSize
    }

    @JvmStatic
    internal fun setTextSize(size: Int) {
        PlayerKv.put(PlayerUiKvKeys.SUBTITLE_TEXT_SIZE, size)
    }

    @JvmStatic
    public fun getTimeDelay(): Int {
        val subtitleConfigTimeDelay = PlayerKv.get(PlayerUiKvKeys.SUBTITLE_TIME_DELAY, 0)
        return subtitleConfigTimeDelay
    }

    @JvmStatic
    public fun setTimeDelay(delay: Int) {
        PlayerKv.put(PlayerUiKvKeys.SUBTITLE_TIME_DELAY, delay)
    }

    @JvmStatic
    public fun getExoSubtitleScale(): Int = PlayerKv.get(PlayerUiKvKeys.SUBTITLE_EXO_SCALE, 100)

    @JvmStatic
    internal fun setExoSubtitleScale(scale: Int) {
        PlayerKv.put(PlayerUiKvKeys.SUBTITLE_EXO_SCALE, scale)
    }

    @JvmStatic
    public fun getExoSubtitlePosition(): Float = PlayerKv.get(PlayerUiKvKeys.SUBTITLE_EXO_POSITION, 0.0f)

    @JvmStatic
    public fun setExoSubtitlePosition(position: Float) {
        PlayerKv.put(PlayerUiKvKeys.SUBTITLE_EXO_POSITION, position)
    }

    @JvmStatic
    public fun reset() {
        PlayerKv.delete(PlayerUiKvKeys.SUBTITLE_TEXT_SIZE)
        PlayerKv.delete(PlayerUiKvKeys.SUBTITLE_TIME_DELAY)
        PlayerKv.delete(PlayerUiKvKeys.SUBTITLE_TEXT_STYLE)
        PlayerKv.delete(PlayerUiKvKeys.SUBTITLE_EXO_SCALE)
        PlayerKv.delete(PlayerUiKvKeys.SUBTITLE_EXO_POSITION)
    }
}
