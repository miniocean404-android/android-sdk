package com.miniocean404.sdk.debugkit.core.logcat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogWindowTest {
    @Test
    fun filtersPidLevelTagAndKeywordBeforeRetainingMaskedLines() {
        val window = LogWindow(setOf("DEVICE123"), 101)
        val matching = "12-23 08:10:00.101 101 202 W Player: DEVICE123 paused"
        listOf(
            matching,
            matching.replace(" 101 ", " 100 "),
            matching.replace(" W ", " I "),
            matching.replace("Player", "Audio"),
            matching.replace("paused", "ready"),
        ).forEach {
            window.add(it, "W", "player", "PAUSED")
        }
        assertEquals(listOf(matching.replace("DEVICE123", "●")), window.snapshot("").lines)
    }

    @Test
    fun unlimitedSnapshotRetainsBoundedTailAndReportsTruncation() {
        val window = LogWindow(emptySet(), 101)
        repeat(5000) { window.add("12-23 08:10:00.101 101 202 I Test: " + "x".repeat(100) + it, "", "", "") }
        val result = window.snapshot("")
        assertTrue(result.lines.sumOf { it.length } <= 262144)
        assertTrue(result.lines.last().endsWith("4999"))
        assertTrue(result.status.contains("不完整"))
    }
}
