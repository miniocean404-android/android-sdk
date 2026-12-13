package com.miniocean404.sdk.player.ui.cast

import com.miniocean404.sdk.player.ui.model.CastDevice
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CastPlaybackTest {
    @Test fun oldReceiverStatusDoesNotStopTheNewCastToTheSameDevice(): Unit =
        runBlocking {
            val playback = CastPlayback()
            val tv = CastDevice(CastDevice.TYPE_DLNA, "receiver", "电视")
            playback.start(tv, "第一集") { it(null) }
            var checks = 0
            playback.watchReceiver {
                assertEquals(1, ++checks)
                playback.control(CastCommand.Stop) { it(null) }
                playback.start(tv, "第一集") { it(null) }
                Result.success("STOPPED")
            }
            assertEquals(
                tv,
                playback.state.value.active
                    ?.device,
            )
        }

    @Test fun sustainedReceiverTimeoutEndsTheActiveCast(): Unit =
        runBlocking {
            val playback = CastPlayback()
            playback.start(CastDevice(CastDevice.TYPE_DLNA, "receiver", "电视"), "第一集") { it(null) }
            val offline = Result.failure<String>(IOException("接收端无响应"))
            var checks = 0
            playback.watchReceiver {
                when (++checks) {
                    1, 2 -> {
                        offline
                    }

                    3 -> {
                        Result.failure(IllegalStateException("设备不支持 GetTransportInfo"))
                    }

                    4 -> {
                        assertNotNull(playback.state.value.active)
                        Result.success("PAUSED_PLAYBACK")
                    }

                    5 -> {
                        assertTrue(
                            playback.state.value.active
                                ?.paused == true,
                        )
                        assertNull(playback.state.value.error)
                        Result.success("PLAYING")
                    }

                    6, 7, 8 -> {
                        offline
                    }

                    else -> {
                        throw AssertionError("断线后不应继续轮询")
                    }
                }
            }
            assertEquals(8, checks)
            assertNull(playback.state.value.active)
            assertEquals("接收端无响应", playback.state.value.error)
        }

    @Test fun lateStartReplyCannotRestoreThePreviousReceiver() {
        val playback = CastPlayback()
        val old = CastDevice(CastDevice.TYPE_DLNA, "old", "旧设备")
        val current = CastDevice(CastDevice.TYPE_DLNA, "current", "当前设备")
        lateinit var reply: (String?) -> Unit
        playback.start(old, "第一集") { reply = it }
        playback.start(current, "第二集") { it(null) }

        reply("旧设备未响应")

        assertEquals(
            "current",
            playback.state.value.active
                ?.device
                ?.id,
        )
        assertNull(playback.state.value.error)
    }

    @Test fun remoteControlsCommitOnlyAcknowledgedChanges() {
        val session = CastPlayback()
        val tv = CastDevice(CastDevice.TYPE_DLNA, "receiver", "电视")
        lateinit var reply: (String?) -> Unit
        session.start(tv, "第二集") { reply = it }
        assertTrue(session.state.value.pending)
        assertNull(session.state.value.active)
        reply(null)
        assertEquals(
            false,
            session.state.value.active
                ?.paused,
        )
        session.control(CastCommand.Pause) { reply = it }
        assertEquals(
            false,
            session.state.value.active
                ?.paused,
        )
        reply("设备拒绝暂停")
        assertEquals(
            false,
            session.state.value.active
                ?.paused,
        )
        assertEquals("设备拒绝暂停", session.state.value.error)
        session.control(CastCommand.Pause) { reply = it }
        reply(null)
        assertEquals(
            true,
            session.state.value.active
                ?.paused,
        )
        session.control(CastCommand.Resume) { reply = it }
        assertEquals(
            true,
            session.state.value.active
                ?.paused,
        )
        reply(null)
        assertEquals(
            false,
            session.state.value.active
                ?.paused,
        )
        session.control(CastCommand.Stop) { reply = it }
        reply("设备离线")
        assertNotNull(session.state.value.active)
        session.control(CastCommand.Stop) { reply = it }
        reply(null)
        assertNull(session.state.value.active)
        assertFalse(session.state.value.pending)
    }
}
