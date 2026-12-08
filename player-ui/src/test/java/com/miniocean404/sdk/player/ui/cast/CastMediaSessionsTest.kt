package com.miniocean404.sdk.player.ui.cast

import com.miniocean404.sdk.player.ui.model.CastDevice
import com.miniocean404.sdk.player.ui.model.CastVideo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.InetAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CastMediaSessionsTest {
    private val localVideo = CastVideo("content://example.test/selected.mp4", "本地视频", null, 2_000L)
    private val address = InetAddress.getByName("127.0.0.1")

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
                    sessions.withVideo(localVideo, address, CastMediaPublisher { _, _ -> publication { oldClosed.complete(Unit) } }) { _, _ ->
                        oldStarted.complete(Unit)
                        awaitCancellation()
                    }
                }
            oldStarted.await()
            old.cancel()
            sessions.withVideo(localVideo, address, CastMediaPublisher { _, _ ->
                assertTrue(oldClosed.isCompleted)
                publication {}
            }) { _, _ -> }
            old.join()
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
