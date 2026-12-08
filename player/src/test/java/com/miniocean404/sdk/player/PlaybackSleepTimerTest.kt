package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.PlaybackMedia
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackSleepTimerTest {
    @Test fun episodeLoopKeepsTheSelectedEpisodeAndListLoopWrapsOnlyAtTheEnd() {
        assertEquals(1, EpisodeRepeat.Off.nextIndex(0, 2))
        assertEquals(null, EpisodeRepeat.Off.nextIndex(1, 2))
        assertEquals(0, EpisodeRepeat.Single.nextIndex(0, 2))
        assertEquals(1, EpisodeRepeat.List.nextIndex(0, 2))
        assertEquals(0, EpisodeRepeat.List.nextIndex(1, 2))
    }

    @Test fun episodeEndStopsOnceBeforeAdvancingAndExpiredDeadlineWinsTheSameRace() =
        runTest {
            var stops = 0
            val timer = PlaybackSleepTimer(this, { testScheduler.currentTime }) { stops++ }
            timer.select(SleepChoice.CurrentEpisode)
            assertEquals(true, timer.onEpisodeEnd())
            assertEquals(false, timer.onEpisodeEnd())
            timer.select(SleepChoice.Duration(1))
            advanceTimeBy(60_000)
            assertEquals(true, timer.onEpisodeEnd())
            runCurrent()
            assertEquals(2, stops)
        }

    @Test fun changingLinesKeepsCurrentEpisodeEvenWhenTheNewLineOrdersEpisodesDifferently() =
        runTest {
            val episodes = listOf(MediaEpisode("第1集", "a"), MediaEpisode("第2集", "b"))
            val film =
                PlaybackMedia(
                    "id",
                    "电影",
                    null,
                    "A",
                    1,
                    "source",
                    mapOf("A" to episodes, "B" to listOf(MediaEpisode("EP02", "c"), episodes.first())),
                )
            val otherLine = film.copy(sourceKey = "other-source", playFlag = "B", playIndex = 0)
            var stops = 0
            val timer = PlaybackSleepTimer(this, { testScheduler.currentTime }) { stops++ }
            timer.select(SleepChoice.CurrentEpisode)
            timer.onMediaChanged(film, otherLine)
            assertEquals(true, timer.onEpisodeEnd())
            assertEquals(1, stops)
            timer.select(SleepChoice.CurrentEpisode)
            timer.onMediaChanged(otherLine, otherLine.copy(playIndex = 1))
            assertEquals(SleepChoice.Off, timer.choice.value)
            timer.select(SleepChoice.Duration(30))
            timer.onMediaChanged(film, film.copy(playIndex = 0))
            assertEquals(SleepChoice.Duration(30), timer.choice.value)
            timer.onMediaChanged(film, film.copy(id = "other"))
            assertEquals(SleepChoice.Off, timer.choice.value)
        }

    @Test fun replacingAndCancellingDeadlinesStopsOnlyAtTheLastConfirmedTime() =
        runTest {
            var stops = 0
            val timer = PlaybackSleepTimer(this, { testScheduler.currentTime }) { stops++ }
            timer.select(SleepChoice.Duration(1))
            advanceTimeBy(59_000)
            timer.select(SleepChoice.Duration(30))
            advanceTimeBy(2_000)
            assertEquals(0, stops)
            timer.select(SleepChoice.Off)
            advanceTimeBy(30 * 60_000)
            assertEquals(0, stops)
            timer.select(SleepChoice.Duration(1))
            advanceTimeBy(60_000)
            runCurrent()
            assertEquals(1, stops)
            assertEquals(SleepChoice.Off, timer.choice.value)
        }
}
