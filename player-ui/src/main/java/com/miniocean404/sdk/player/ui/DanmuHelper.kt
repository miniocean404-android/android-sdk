package com.miniocean404.sdk.player.ui

import android.graphics.Color
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.ui.danmu.DanmuFilters

public enum class DanmuMode { FULL, SELECTED, OFF }

public object DanmuHelper {
    internal fun getMode(): DanmuMode =
        when {
            !isOpen() -> DanmuMode.OFF
            PlayerKv.get(PlayerUiKvKeys.DANMU_SELECTED, false) -> DanmuMode.SELECTED
            else -> DanmuMode.FULL
        }

    public fun setMode(mode: DanmuMode) {
        PlayerKv.put(PlayerUiKvKeys.DANMU_SELECTED, mode == DanmuMode.SELECTED)
        setOpen(mode != DanmuMode.OFF)
    }

    internal fun cycleMode(): DanmuMode {
        val next =
            when (getMode()) {
                DanmuMode.FULL -> DanmuMode.SELECTED
                DanmuMode.SELECTED -> DanmuMode.OFF
                DanmuMode.OFF -> DanmuMode.FULL
            }
        setMode(next)
        return next
    }

    private val PALETTE =
        arrayOf(
            "#ffffff",
            "#70f3ff",
            "#44cef6",
            "#3eede7",
            "#00e079",
            "#2edfa3",
            "#bce672",
            "#fff143",
            "#ffa631",
            "#ff7500",
            "#ff4e20",
            "#ff2d51",
            "#ef7a82",
            "#ff0097",
            "#b0a4e3",
            "#4b5cc4",
        )

    @JvmStatic
    internal fun isOpen(): Boolean = PlayerKv.get(PlayerUiKvKeys.DANMU_OPEN, true)

    @JvmStatic
    public fun setOpen(open: Boolean) {
        PlayerKv.put(PlayerUiKvKeys.DANMU_OPEN, open)
    }

    @JvmStatic
    public fun getMaxLine(): Int = PlayerKv.get(PlayerUiKvKeys.DANMU_MAX_LINE, 3)

    @JvmStatic
    public fun setMaxLine(line: Int) {
        PlayerKv.put(PlayerUiKvKeys.DANMU_MAX_LINE, clamp(line, 1, 15))
    }

    @JvmStatic
    public fun getSpeed(): Float = PlayerKv.get(PlayerUiKvKeys.DANMU_SPEED, 1.5f)

    @JvmStatic
    public fun setSpeed(speed: Float) {
        PlayerKv.put(PlayerUiKvKeys.DANMU_SPEED, speed)
    }

    @JvmStatic
    public fun getAlpha(): Float = PlayerKv.get(PlayerUiKvKeys.DANMU_ALPHA, 0.9f)

    @JvmStatic
    public fun setAlpha(alpha: Float) {
        PlayerKv.put(PlayerUiKvKeys.DANMU_ALPHA, Math.max(0.1f, Math.min(alpha, 1.0f)))
    }

    @JvmStatic
    public fun getSizeScale(): Float = PlayerKv.get(PlayerUiKvKeys.DANMU_SIZE_SCALE, 0.8f)

    @JvmStatic
    public fun setSizeScale(scale: Float) {
        PlayerKv.put(PlayerUiKvKeys.DANMU_SIZE_SCALE, Math.max(0.6f, Math.min(scale, 2.0f)))
    }

    @JvmStatic
    public fun useRandomColor(): Boolean = PlayerKv.get(PlayerUiKvKeys.DANMU_RANDOM_COLOR, false)

    @JvmStatic
    internal fun setRandomColor(randomColor: Boolean) {
        PlayerKv.put(PlayerUiKvKeys.DANMU_RANDOM_COLOR, randomColor)
    }

    @JvmStatic
    internal fun randomColor(): Int {
        val index = (Math.random() * PALETTE.size).toInt()
        return Color.parseColor(PALETTE[index])
    }

    internal fun filters() =
        DanmuFilters(
            top = PlayerKv.get(PlayerUiKvKeys.DANMU_TOP, true),
            effects = PlayerKv.get(PlayerUiKvKeys.DANMU_EFFECTS, true),
            spoiler = PlayerKv.get(PlayerUiKvKeys.DANMU_SPOILER, false),
            blockedWords = PlayerKv.get(PlayerUiKvKeys.DANMU_BLOCKED_WORDS, "").lines().filter(String::isNotBlank),
        )

    internal fun setFilters(filters: DanmuFilters) {
        PlayerKv.put(PlayerUiKvKeys.DANMU_TOP, filters.top)
        PlayerKv.put(PlayerUiKvKeys.DANMU_EFFECTS, filters.effects)
        PlayerKv.put(PlayerUiKvKeys.DANMU_SPOILER, filters.spoiler)
        PlayerKv.put(PlayerUiKvKeys.DANMU_BLOCKED_WORDS, filters.blockedWords.joinToString("\n"))
    }

    internal fun showSourceColor(): Boolean = PlayerKv.get(PlayerUiKvKeys.DANMU_SOURCE_COLOR, true)

    internal fun showSkin(): Boolean = PlayerKv.get(PlayerUiKvKeys.DANMU_SKIN, true)

    internal fun setShowSkin(show: Boolean) {
        PlayerKv.put(PlayerUiKvKeys.DANMU_SKIN, show)
    }

    internal fun setShowSourceColor(show: Boolean) {
        PlayerKv.put(PlayerUiKvKeys.DANMU_SOURCE_COLOR, show)
    }

    @JvmStatic
    internal fun reset() {
        PlayerKv.delete(PlayerUiKvKeys.DANMU_RANDOM_COLOR)
        PlayerKv.delete(PlayerUiKvKeys.DANMU_SPEED)
        PlayerKv.delete(PlayerUiKvKeys.DANMU_SIZE_SCALE)
        PlayerKv.delete(PlayerUiKvKeys.DANMU_MAX_LINE)
        PlayerKv.delete(PlayerUiKvKeys.DANMU_ALPHA)
        PlayerKv.delete(PlayerUiKvKeys.DANMU_SOURCE_COLOR)
        PlayerKv.delete(PlayerUiKvKeys.DANMU_SKIN)
        PlayerKv.delete(PlayerUiKvKeys.DANMU_TOP)
        PlayerKv.delete(PlayerUiKvKeys.DANMU_EFFECTS)
        PlayerKv.delete(PlayerUiKvKeys.DANMU_SPOILER)
    }

    private fun clamp(
        value: Int,
        min: Int,
        max: Int,
    ): Int = Math.max(min, Math.min(value, max))
}
