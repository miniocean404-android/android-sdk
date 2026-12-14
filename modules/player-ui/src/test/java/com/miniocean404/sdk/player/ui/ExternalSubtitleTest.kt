package com.miniocean404.sdk.player.ui

import com.miniocean404.sdk.player.ui.subtitle.DefaultSubtitleEngine
import com.miniocean404.sdk.player.ui.subtitle.SubtitleFinder
import com.miniocean404.sdk.player.ui.subtitle.format.FormatSRT
import org.junit.Assert.assertEquals
import org.junit.Test

class ExternalSubtitleTest {
    @Test fun repeatedDelayChangesKeepTheOriginalCueBoundary() {
        val engine = DefaultSubtitleEngine()
        val file = "1\n00:00:07,000 --> 00:00:09,000\nP01 07-09".byteInputStream()
        val captions =
            FormatSRT()
                .parseFile("cue.srt", file)
                .captions!!
                .values
                .toList()
        for ((delay, firstMs) in listOf(-500 to 6_500L, -500 to 6_500L, 0 to 7_000L, 500 to 7_500L, 0 to 7_000L)) {
            engine.setSubtitleDelay(delay)
            assertEquals(null, SubtitleFinder.find(engine.subtitleTimeAt(firstMs - 1), captions))
            assertEquals("P01 07-09<br />", SubtitleFinder.find(engine.subtitleTimeAt(firstMs), captions)?.content)
        }
    }

    @Test fun unterminatedFinalCueStillAppearsAtElevenSeconds() {
        val srt =
            "1\n00:00:07,000 --> 00:00:09,000\nP01 07-09\n\n" +
                "2\n00:00:11,000 --> 00:00:13,000\nP01 11-13"
        for (ending in listOf("", "\n", "\n\n")) {
            val file = (srt + ending).byteInputStream()
            val captions =
                FormatSRT()
                    .parseFile("baseline-cues.srt", file)
                    .captions!!
                    .values
                    .toList()
            assertEquals("P01 07-09<br />", SubtitleFinder.find(7_000, captions)?.content)
            assertEquals("P01 11-13<br />", SubtitleFinder.find(11_000, captions)?.content)
        }
    }
}
