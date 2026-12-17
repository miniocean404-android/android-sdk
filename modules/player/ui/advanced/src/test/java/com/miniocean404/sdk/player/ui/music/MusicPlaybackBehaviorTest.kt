package com.miniocean404.sdk.player.ui.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MusicPlaybackBehaviorTest {
    @Test
    fun completionRespectsQueueModeAndBoundaries() {
        assertEquals(2, MusicPlayMode.SINGLE.nextIndex(2, 3))
        assertEquals(0, MusicPlayMode.LIST.nextIndex(2, 3))
        assertEquals(2, MusicPlayMode.ORDER.nextIndex(1, 3))
        assertNull(MusicPlayMode.ORDER.nextIndex(2, 3))
        assertNull(MusicPlayMode.LIST.nextIndex(0, 0))
    }

    @Test
    fun lyricFormatsKeepSeekTimesAndCleanDisplayText() {
        assertEquals(
            listOf(LyricLine(1_200L, "副歌"), LyricLine(2_340L, "副歌")),
            MusicLrc.parse("[00:01.2][00:02.34]<00:02.34>副歌"),
        )
        assertEquals(
            listOf(LyricLine(3_500L, "第一行\n第二行")),
            MusicLrc.parse("1\n00:00:03,500 --> 00:00:04,000\n<b>第一行</b><br>第二行"),
        )
        assertEquals(
            listOf(LyricLine(4_560L, "歌词,尾句")),
            MusicLrc.parse("[Script Info]\nDialogue: 0,0:00:04.56,0:00:08.00,Default,,0,0,0,,{\\b1}歌词,尾句"),
        )
    }
}
