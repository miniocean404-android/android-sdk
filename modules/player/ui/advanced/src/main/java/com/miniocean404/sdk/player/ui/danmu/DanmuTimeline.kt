package com.miniocean404.sdk.player.ui.danmu

import com.miniocean404.sdk.player.ui.DanmuMode
import com.miniocean404.sdk.player.ui.model.Danmu

private const val SELECTED_INTERVAL_MS = 2_000L
private const val CURRENT_WINDOW_MS = 5_000L
private const val TYPE_TOP = 5
private const val TYPE_EFFECT = 7
private val spoilerMarkers = listOf("剧透:", "剧透：", "【剧透】", "[剧透]", "spoiler:")

internal data class DanmuFilters(
    val top: Boolean,
    val effects: Boolean,
    val spoiler: Boolean,
    val blockedWords: List<String>,
) {
    fun localSendResult(
        mode: DanmuMode,
        cue: DanmuCue,
    ): DanmuSendResult {
        if (mode == DanmuMode.OFF) return DanmuSendResult.ModeOff
        return rejection(cue) ?: DanmuSendResult.Sent
    }

    fun rejection(cue: DanmuCue): DanmuSendResult? =
        when {
            !top && cue.type == TYPE_TOP -> DanmuSendResult.TopDisabled
            !effects && cue.type == TYPE_EFFECT -> DanmuSendResult.EffectsDisabled
            spoiler && spoilerMarkers.any { cue.text.contains(it, ignoreCase = true) } -> DanmuSendResult.Spoiler
            blockedWords.any { cue.text.contains(it, ignoreCase = true) } -> DanmuSendResult.BlockedWord
            else -> null
        }
}

internal enum class DanmuSendResult {
    Sent,
    Unavailable,
    Empty,
    ModeOff,
    TopDisabled,
    EffectsDisabled,
    Spoiler,
    BlockedWord,
}

public enum class DanmuPosition(
    internal val type: Int,
) {
    SCROLL(1),
    TOP(5),
    BOTTOM(4),
}

internal data class DanmuCue(
    val timeMs: Long,
    val type: Int,
    val size: Float,
    val color: Int,
    val text: String,
    val selected: Boolean,
    val local: Boolean,
    val skinColor: Int?,
)

internal class DanmuTimeline(
    source: List<Danmu.Data>,
) {
    private val cues =
        source
            .mapNotNull { data ->
                val fields = data.getParam().split(',', limit = 5)
                if (fields.size < 4) return@mapNotNull null
                val seconds = fields[0].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: return@mapNotNull null
                val type = fields[1].toIntOrNull() ?: return@mapNotNull null
                val size = fields[2].toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: return@mapNotNull null
                val color = fields[3].toLongOrNull()?.toInt() ?: return@mapNotNull null
                DanmuCue((seconds * 1000).toLong(), type, size, color, data.getText(), data.selected, false, data.skinColor)
            }.sortedBy(DanmuCue::timeMs)

    val size: Int get() = cues.size

    fun filtered(
        mode: DanmuMode,
        filters: DanmuFilters,
        local: List<DanmuCue>,
    ): VisibleDanmuTimeline {
        if (mode == DanmuMode.OFF) return VisibleDanmuTimeline(emptyList())
        val allowed =
            (if (local.isEmpty()) cues else (cues + local).sortedBy(DanmuCue::timeMs))
                .filter { filters.rejection(it) == null }
        if (mode == DanmuMode.FULL) return VisibleDanmuTimeline(allowed)
        val selected =
            allowed.filterNot(DanmuCue::local).groupBy { it.timeMs / SELECTED_INTERVAL_MS }.values.map { bucket ->
                bucket.firstOrNull { it.selected }
                    ?: bucket.firstOrNull { cue -> cue.text.count(Char::isLetterOrDigit) >= 4 }
                    ?: bucket.first()
            }
        return VisibleDanmuTimeline((selected + allowed.filter(DanmuCue::local)).sortedBy(DanmuCue::timeMs))
    }
}

internal class VisibleDanmuTimeline(
    val cues: List<DanmuCue>,
) {
    fun at(positionMs: Long): List<DanmuCue> {
        val fromMs = (positionMs - CURRENT_WINDOW_MS).coerceAtLeast(0L)
        val index = cues.binarySearchBy(fromMs, selector = DanmuCue::timeMs)
        var start = if (index < 0) -index - 1 else index
        while (start > 0 && cues[start - 1].timeMs == fromMs) start--
        return cues
            .asSequence()
            .drop(start)
            .takeWhile { it.timeMs <= positionMs }
            .toList()
    }
}
