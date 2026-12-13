package com.miniocean404.sdk.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackForegroundHandoffTest {
    @Test
    fun invalidatedPlaybackStillHasAnAcceptedStartToComplete() {
        val handoff = PlaybackForegroundHandoff<String>()
        assertTrue(handoff.stage("old episode"))

        handoff.invalidatePlayback()

        assertTrue(handoff.isStarting)
        assertNull(handoff.claimAcceptedStart())
        assertFalse(handoff.isStarting)
        assertTrue(handoff.stage("new episode"))
    }

    @Test
    fun aNewPlaybackRequestUsesTheAlreadyAcceptedStart() {
        val handoff = PlaybackForegroundHandoff<String>()
        assertTrue(handoff.stage("old episode"))
        handoff.invalidatePlayback()

        assertFalse(handoff.stage("new episode"))
        assertFalse(handoff.stage("new episode with updated position"))

        assertEquals("new episode with updated position", handoff.claimAcceptedStart())
        assertFalse(handoff.isStarting)
    }

    @Test
    fun aPlatformRejectionDiscardsTheSnapshotAndAllowsAnotherStart() {
        val handoff = PlaybackForegroundHandoff<String>()
        assertTrue(handoff.stage("denied episode"))

        handoff.rejectStart()

        assertFalse(handoff.isStarting)
        assertTrue(handoff.stage("new episode"))
        assertEquals("new episode", handoff.claimAcceptedStart())
    }
}
