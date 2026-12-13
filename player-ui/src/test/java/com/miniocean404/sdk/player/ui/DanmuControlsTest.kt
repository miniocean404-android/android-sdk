package com.miniocean404.sdk.player.ui

import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.ui.danmu.DanmuCue
import com.miniocean404.sdk.player.ui.danmu.DanmuFilters
import com.miniocean404.sdk.player.ui.danmu.DanmuPosition
import com.miniocean404.sdk.player.ui.danmu.DanmuSendResult
import com.miniocean404.sdk.player.ui.danmu.DanmuTimeline
import com.miniocean404.sdk.player.ui.model.Danmu
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class DanmuControlsTest {
    @Test
    fun cycleKeepsModeAvailableAfterOpeningAnotherPlayer() {
        val previousOpen = PlayerKv.get<Boolean>(PlayerUiKvKeys.DANMU_OPEN)
        val previousSelected = PlayerKv.get<Boolean>("danmu_selected")
        try {
            DanmuHelper.setMode(DanmuMode.FULL)
            assertEquals(DanmuMode.SELECTED, DanmuHelper.cycleMode())
            assertEquals(DanmuMode.SELECTED, DanmuHelper.getMode())
            assertEquals(DanmuMode.OFF, DanmuHelper.cycleMode())
            assertEquals(DanmuMode.OFF, DanmuHelper.getMode())
            assertEquals(DanmuMode.FULL, DanmuHelper.cycleMode())
            assertEquals(DanmuMode.FULL, DanmuHelper.getMode())
        } finally {
            PlayerKv.put(PlayerUiKvKeys.DANMU_OPEN, previousOpen)
            PlayerKv.put("danmu_selected", previousSelected)
        }
    }

    @Test
    fun appliedTimelineSelectsFromRealUnmarkedCommentsAndRestoresAfterOffAndSeek() {
        val xml = File("../../app/src/androidTest/assets/player-danmu-public-7s-15s.xml")
        val nodes =
            DocumentBuilderFactory
                .newInstance()
                .newDocumentBuilder()
                .parse(xml)
                .getElementsByTagName("d")
        val timeline =
            DanmuTimeline(
                List(nodes.length) { index ->
                    val element = nodes.item(index) as Element
                    Danmu.Data(element.getAttribute("p"), element.textContent)
                },
            )
        val filters = DanmuFilters(top = true, effects = true, spoiler = false, blockedWords = emptyList())
        assertEquals(8, timeline.filtered(DanmuMode.FULL, filters, emptyList()).at(10_000).size)
        assertEquals(
            listOf(7197L, 8499L),
            timeline.filtered(DanmuMode.SELECTED, filters, emptyList()).at(10_000).map { it.timeMs },
        )
        assertEquals(0, timeline.filtered(DanmuMode.OFF, filters, emptyList()).at(10_000).size)
        assertEquals(9, timeline.filtered(DanmuMode.FULL, filters, emptyList()).at(13_000).size)
        assertEquals(
            listOf(8499L, 10768L, 12872L),
            timeline.filtered(DanmuMode.SELECTED, filters, emptyList()).at(13_000).map { it.timeMs },
        )
        assertEquals(
            listOf(7552L, 8741L),
            timeline
                .filtered(DanmuMode.SELECTED, filters.copy(top = false, blockedWords = listOf("经典")), emptyList())
                .at(10_000)
                .map { it.timeMs },
        )
    }

    @Test
    fun selectedTimelineKeepsStyledLocalCommentAlongsideMarkedSourceComment() {
        val timeline =
            DanmuTimeline(
                listOf(
                    Danmu.Data("8.1,1,25,16777215", "earlier normal comment"),
                    Danmu.Data("8.5,1,25,16777215", "source selected", true, 0xff00ffff.toInt()),
                ),
            )
        val local = DanmuCue(8_900L, DanmuPosition.TOP.type, 25f, 0xffffff, "my comment", false, true, 0xffff00ff.toInt())
        val filters = DanmuFilters(top = true, effects = true, spoiler = false, blockedWords = emptyList())

        val visible = timeline.filtered(DanmuMode.SELECTED, filters, listOf(local)).at(9_000)
        assertEquals(listOf("source selected", "my comment"), visible.map { it.text })
        assertEquals(listOf(0xff00ffff.toInt(), 0xffff00ff.toInt()), visible.map { it.skinColor })
        assertEquals(
            listOf("source selected"),
            timeline.filtered(DanmuMode.SELECTED, filters.copy(top = false), listOf(local)).at(9_000).map { it.text },
        )
    }

    @Test
    fun localSendUsesTheSameFiltersAsTheVisibleTimeline() {
        val filters = DanmuFilters(top = false, effects = true, spoiler = true, blockedWords = listOf("blocked"))
        val timeline = DanmuTimeline(emptyList())
        val top = DanmuCue(8_000L, DanmuPosition.TOP.type, 25f, 0xffffff, "top", false, true, null)
        val spoiler = top.copy(type = DanmuPosition.SCROLL.type, text = "SPOILER: ending")
        val blocked = spoiler.copy(text = "contains BLOCKED")
        val allowed = spoiler.copy(text = "allowed")

        assertEquals(DanmuSendResult.TopDisabled, filters.localSendResult(DanmuMode.FULL, top))
        assertEquals(DanmuSendResult.Spoiler, filters.localSendResult(DanmuMode.FULL, spoiler))
        assertEquals(DanmuSendResult.BlockedWord, filters.localSendResult(DanmuMode.SELECTED, blocked))
        assertEquals(DanmuSendResult.ModeOff, filters.localSendResult(DanmuMode.OFF, allowed))
        assertEquals(DanmuSendResult.Sent, filters.localSendResult(DanmuMode.SELECTED, allowed))
        assertEquals(
            listOf(allowed),
            timeline.filtered(DanmuMode.SELECTED, filters, listOf(top, spoiler, blocked, allowed)).at(8_000),
        )
    }

    @Test
    fun resetRestoresReferenceOpacity() {
        val previous = PlayerKv.get<Float>(PlayerUiKvKeys.DANMU_ALPHA)
        try {
            DanmuHelper.setAlpha(0.2f)
            DanmuHelper.reset()
            assertEquals(0.9f, DanmuHelper.getAlpha())
        } finally {
            PlayerKv.put(PlayerUiKvKeys.DANMU_ALPHA, previous)
        }
    }
}
