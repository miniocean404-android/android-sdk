package com.miniocean404.sdk.player.ui.cast

import com.miniocean404.sdk.player.ui.model.CastDevice
import com.miniocean404.sdk.player.ui.model.CastVideo
import com.miniocean404.sdk.player.ui.state.CastSelection
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CastMediaSessionsTest {
    private val localVideo = CastVideo("content://example.test/selected.mp4", "本地视频", null, 2_000L)
    private val address = InetAddress.getByName("127.0.0.1")

    @Test fun castEntryFollowsCurrentMediaAndKeepsRemoteControlsWithoutAPublisher(): Unit =
        runBlocking {
            val ui = PlayerUiState()
            val playback = CastPlayback()
            val selection = CastSelection(localVideo) {}
            for (url in listOf(localVideo.url, "file:///storage/video.mp4", "FILE:/storage/video.mp4", "/storage/video.mp4")) {
                ui.updateCastMedia(url, null)
                ui.openCastSheet(playback.state.value.active) { selection }
                assertNull(url, ui.castSheet)
            }

            playback.start(CastDevice(CastDevice.TYPE_DLNA, "receiver", "电视"), "正在投屏") { it(null) }
            ui.openCastSheet(playback.state.value.active) { selection }
            val controls = requireNotNull(ui.castSheet)
            assertNull(controls.select())
            ui.updateCastMedia(localVideo.url, CastMediaPublisher { _, _ -> publication {} })
            assertSame(selection, controls.select())
        }

    @Test fun changingEpisodesRechecksAnOpenCastSheetWithoutAPublisher(): Unit =
        runBlocking {
            val ui = PlayerUiState()
            ui.updateCastMedia(null, null)
            var video = localVideo
            ui.openCastSheet(null) { CastSelection(video) {} }
            val sheet = requireNotNull(ui.castSheet)
            for (url in listOf("http://example.test/first", "https://example.test/next")) {
                video = CastVideo(url, "网络剧集", null, 0)
                ui.updateCastMedia(video.url, null)
                assertSame(video, sheet.select()?.video)
                video = localVideo
                ui.updateCastMedia(video.url, null)
                assertNull(sheet.select())
            }
        }

    @Test fun aFailedStartClosesThePublication(): Unit =
        runBlocking {
            var closed = false
            val publisher =
                CastMediaPublisher { uri, discoveredAddress ->
                    assertEquals(localVideo.url, uri.toString())
                    assertEquals(address, discoveredAddress)
                    publication { closed = true }
                }
            try {
                CastMediaSessions().withVideo(localVideo, address, publisher) { video, _ ->
                    assertEquals("http://127.0.0.1/video", video.url)
                    assertEquals(2_000L, video.position)
                    throw IOException("接收端拒绝播放")
                }
                throw AssertionError("必须返回接收端错误")
            } catch (error: IOException) {
                assertEquals("接收端拒绝播放", error.message)
            }
            assertTrue(closed)
        }

    @Test fun theNextReceiverWaitsForThePreviousPublicationToClose(): Unit =
        runBlocking {
            val sessions = CastMediaSessions()
            val oldStarted = CompletableDeferred<Unit>()
            val oldClosed = CompletableDeferred<Unit>()
            val old =
                launch {
                    sessions.withVideo(
                        localVideo,
                        address,
                        CastMediaPublisher {
                            _,
                            _,
                            ->
                            publication { oldClosed.complete(Unit) }
                        },
                    ) { _, _ ->
                        oldStarted.complete(Unit)
                        awaitCancellation()
                    }
                }
            oldStarted.await()
            old.cancel()
            sessions.withVideo(
                localVideo,
                address,
                CastMediaPublisher { _, _ ->
                    assertTrue(oldClosed.isCompleted)
                    publication {}
                },
            ) { _, _ -> }
            old.join()
        }

    @Test fun aNewCastToTheSameReceiverWaitsForOldTransportCancellation(): Unit =
        runBlocking {
            val commands = CastTransportCommands()
            for (name in listOf("Pause", "Stop", "Seek")) {
                val sending = CompletableDeferred<Unit>()
                val aborting = CompletableDeferred<Unit>()
                val allowAbort = CountDownLatch(1)
                val aborted = CompletableDeferred<Unit>()
                val oldReply = CompletableDeferred<Unit>()
                val old =
                    launch {
                        commands.run(10_000) {
                            sending.complete(Unit)
                            try {
                                check(!allowAbort.await(5, TimeUnit.SECONDS))
                                error("$name 没有收到取消")
                            } catch (_: InterruptedException) {
                                aborting.complete(Unit)
                                check(allowAbort.await(5, TimeUnit.SECONDS))
                                aborted.complete(Unit)
                                ""
                            }
                        }
                        oldReply.complete(Unit)
                    }
                try {
                    withTimeout(5_000) { sending.await() }
                    old.cancel()
                    withTimeout(5_000) { aborting.await() }
                    val newPlay = CompletableDeferred<Unit>()
                    val next =
                        launch(start = CoroutineStart.UNDISPATCHED) {
                            commands.run(5_000) {
                                assertTrue("$name 仍可能抵达同一台电视", aborted.isCompleted)
                                newPlay.complete(Unit)
                                ""
                            }
                        }
                    assertFalse(newPlay.isCompleted)
                    allowAbort.countDown()
                    next.join()
                    old.join()
                    assertTrue(newPlay.isCompleted)
                    assertFalse(oldReply.isCompleted)
                } finally {
                    allowAbort.countDown()
                }
            }
        }

    @Test fun aStoppedReceiverReleasesItsMediaPublication(): Unit =
        runBlocking {
            var closed = false
            val playback = CastPlayback()
            playback.start(CastDevice(CastDevice.TYPE_DLNA, "receiver", "电视"), "第一集") { it(null) }
            CastMediaSessions().withVideo(localVideo, address, CastMediaPublisher { _, _ -> publication { closed = true } }) { _, _ ->
                playback.watchReceiver { Result.success("STOPPED") }
            }

            assertNull(playback.state.value.active)
            assertTrue(closed)
        }

    @Test fun publicHttpAndHttpsUrlsCastWithoutALocalPublisher(): Unit =
        runBlocking {
            val sessions = CastMediaSessions()
            listOf("http://example.test/episode", "https://example.test/episode").forEach { url ->
                val video = CastVideo(url, "剧集", null, 0)
                sessions.withVideo(video, null, null) { prepared, localUri ->
                    assertSame(video, prepared)
                    assertNull(localUri)
                }
            }
        }

    private fun publication(onClose: () -> Unit): CastMediaPublication =
        object : CastMediaPublication {
            override val url = "http://127.0.0.1/video"

            override fun close() = onClose()
        }
}
