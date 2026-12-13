package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.model.PlaybackMedia
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

public sealed interface SleepChoice {
    public data object Off : SleepChoice

    public data object CurrentEpisode : SleepChoice

    public data class Duration(
        val minutes: Int,
    ) : SleepChoice {
        init {
            require(minutes in 1..1439) { "定时时长必须在 1 分钟至 23 小时 59 分钟内" }
        }
    }
}

/** 计时属于播放会话。界面重建、暂停和切集都不能重设已确认的截止时刻。 */
public class PlaybackSleepTimer internal constructor(
    private val scope: CoroutineScope,
    private val elapsedMillis: () -> Long,
    private val stopPlayback: () -> Unit,
) {
    private val selection = MutableStateFlow<SleepChoice>(SleepChoice.Off)
    public val choice: StateFlow<SleepChoice> = selection.asStateFlow()
    private var job: Job? = null
    private var deadline: Long? = null

    public fun select(value: SleepChoice) {
        job?.cancel()
        job = null
        deadline = null
        selection.value = value
        if (value is SleepChoice.Duration) {
            val end = elapsedMillis() + value.minutes * 60_000L
            deadline = end
            job =
                scope.launch {
                    delay((end - elapsedMillis()).coerceAtLeast(0L))
                    stopIfDue()
                }
        }
    }

    internal fun onMediaChanged(
        previous: PlaybackMedia?,
        next: PlaybackMedia,
    ) {
        if (previous == null || previous.id != next.id || previous.name != next.name) {
            select(SleepChoice.Off)
        } else if (choice.value == SleepChoice.CurrentEpisode) {
            val before =
                previous.series
                    ?.get(previous.playFlag)
                    ?.getOrNull(previous.playIndex)
                    ?.name
            val after =
                next.series
                    ?.get(next.playFlag)
                    ?.getOrNull(next.playIndex)
                    ?.name
            val sameEpisode =
                when {
                    previous.sourceKey == next.sourceKey && previous.playFlag == next.playFlag -> {
                        previous.playIndex == next.playIndex &&
                            before == after
                    }

                    before.isNullOrBlank() || after.isNullOrBlank() -> {
                        false
                    }

                    else -> {
                        EpisodeMatcher.episodeMatchScore(before, EpisodeMatcher.extractEpisodeNumber(before), after) >= 80
                    }
                }
            if (!sameEpisode) select(SleepChoice.Off)
        }
    }

    internal fun onEpisodeEnd(): Boolean {
        if (selection.value != SleepChoice.CurrentEpisode) return stopIfDue()
        expire()
        return true
    }

    internal fun stopIfDue(): Boolean {
        val end = deadline ?: return false
        if (elapsedMillis() < end) return false
        expire()
        return true
    }

    private fun expire() {
        select(SleepChoice.Off)
        stopPlayback()
    }
}
