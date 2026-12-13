package com.miniocean404.sdk.player

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSession
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.player.engine.EngineTrackSelection
import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.ParseOption
import com.miniocean404.sdk.player.model.PlaybackMedia
import com.miniocean404.sdk.player.model.SourceInfo
import com.miniocean404.sdk.player.port.DanmakuGateway
import com.miniocean404.sdk.player.port.PlayFetcher
import com.miniocean404.sdk.player.port.ProgressGateway
import com.miniocean404.sdk.player.port.SourceGateway
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class PlaybackCoreBehaviorTest {
    @Test
    fun reopeningDanmakuMatchesTheNewEpisodeAndPreservesTheManualSource() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val previousSource = PlayerGateways.source
        val previousProgress = PlayerGateways.progress
        val previousDanmaku = PlayerGateways.danmaku
        val requests = mutableListOf<Pair<String, DanmakuGateway.SearchCallback>>()
        var open = true
        try {
            PlayerGateways.source = TestSourceGateway()
            PlayerGateways.progress = TestProgressGateway()
            PlayerGateways.danmaku =
                object : DanmakuGateway {
                    override fun canSearch(source: SourceInfo?): Boolean = open

                    override fun search(
                        vodName: String,
                        seriesName: String,
                        callback: DanmakuGateway.SearchCallback,
                    ) {
                        requests += seriesName to callback
                    }

                    override fun cancelSearch() = Unit
                }
            instrumentation.runOnMainSync {
                val controller = PlaybackController()
                val fetch = PlaybackFetch(controller)
                val bridge =
                    Proxy.newProxyInstance(
                        PlaybackViewBridge::class.java.classLoader,
                        arrayOf(PlaybackViewBridge::class.java),
                    ) { _, method, args ->
                        when (method.name) {
                            "onSessionVodUpdated" -> Unit
                            "checkDanmu" -> controller.onDanmuChecked(args?.get(0) as String)
                            else -> error("Unexpected playback view call: ${method.name}")
                        }
                    } as PlaybackViewBridge
                val episodes =
                    listOf(
                        MediaEpisode("Episode 1", "first"),
                        MediaEpisode("Episode 2", "second"),
                        MediaEpisode("Episode 3", "third"),
                    )
                val media = PlaybackMedia("series", "Series", null, "test", 0, "source", mapOf("test" to episodes))

                controller.startSession(PlaybackSession(media, "source", false))
                controller.setProgressKey("episode-1")
                controller.attachViewBridge(bridge)
                fetch.resolveDanmuSource("built-in")
                assertEquals("built-in", controller.playDanmu())

                open = false
                controller.updateSelection("test", 1)
                controller.setProgressKey("episode-2")
                fetch.resolveDanmuSource("")
                assertTrue(requests.isEmpty())

                open = true
                fetch.resumeDanmuSearch()
                fetch.resumeDanmuSearch()
                assertEquals(listOf("Episode 2"), requests.map { it.first })

                controller.onDanmuChecked("manual")
                open = false
                fetch.resumeDanmuSearch()
                open = true
                fetch.resumeDanmuSearch()
                requests.single().second.onFound("late automatic result")
                assertEquals("manual", controller.playDanmu())
                assertEquals(1, requests.size)

                controller.updateSelection("test", 2)
                controller.setProgressKey("episode-3")
                fetch.resolveDanmuSource("")
                assertEquals(listOf("Episode 2", "Episode 3"), requests.map { it.first })
                requests.last().second.onFound("current automatic result")
                assertEquals("current automatic result", controller.playDanmu())
            }
        } finally {
            PlayerGateways.source = previousSource
            PlayerGateways.progress = previousProgress
            PlayerGateways.danmaku = previousDanmaku
        }
    }

    @Test
    fun trackSelectionKeepsMemoryAndClearsOnlySelectedType() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val contentKey = "core-test-${System.nanoTime()}"
        val media = copyAsset(context, instrumentation, "player-multitrack.mp4")
        val selector = DefaultTrackSelector(context)
        var player: ExoPlayer? = null
        var selection: EngineTrackSelection? = null
        try {
            instrumentation.runOnMainSync {
                val exo = ExoPlayer.Builder(context).setTrackSelector(selector).build()
                player = exo
                val created = EngineTrackSelection(RealTrackHost(context, selector, exo))
                selection = created
                created.setContentKey(contentKey)
                exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(media)))
                exo.prepare()
            }
            val trackSelection = checkNotNull(selection)
            val tracks = waitForTracks(instrumentation, trackSelection)
            check(tracks.getAudio().size >= 2) { "多音轨素材未映射出至少两条音频轨" }

            val firstAudio = checkNotNull(tracks.getAudio()[0].formatKey)
            val secondAudio = checkNotNull(tracks.getAudio()[1].formatKey)
            instrumentation.runOnMainSync { trackSelection.setTrack(tracks.getAudio()[1]) }
            assertEquals(secondAudio, TrackMemory.loadTrack(contentKey, C.TRACK_TYPE_AUDIO))

            val video = checkNotNull(tracks.getVideo().firstOrNull())
            instrumentation.runOnMainSync { trackSelection.selectTrack(video) }
            val parameters = selectorParameters(instrumentation, selector)
            assertEquals(2, parameters.overrides.size)
            assertTrue(parameters.overrides.values.any { it.type == C.TRACK_TYPE_AUDIO })
            assertTrue(parameters.overrides.values.any { it.type == C.TRACK_TYPE_VIDEO })
            assertNull(TrackMemory.loadTrack(contentKey, C.TRACK_TYPE_VIDEO))

            instrumentation.runOnMainSync { trackSelection.resetTrackSelection() }
            assertTrue(selectorParameters(instrumentation, selector).overrides.isEmpty())
            assertEquals(secondAudio, TrackMemory.loadTrack(contentKey, C.TRACK_TYPE_AUDIO))
            assertFalse(firstAudio == secondAudio)

            instrumentation.runOnMainSync { trackSelection.restoreTracks() }
            assertEquals(1, selectorParameters(instrumentation, selector).overrides.size)
        } finally {
            TrackMemory.delete(contentKey)
            instrumentation.runOnMainSync { player?.release() }
            media.delete()
        }
    }

    @Test
    fun serviceSessionActionsControlRealPlayerAndReleaseLocks() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(PlaybackService.isSupported(context))
        grantNotificationPermission(instrumentation)
        val media = copyAsset(context, instrumentation, "player-multitrack.mp4")
        val previousSource = PlayerGateways.source
        val previousProgress = PlayerGateways.progress
        var engine: PlaybackEngine? = null
        val launch = Intent(context, PlaybackCoreTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        instrumentation.runOnMainSync {
            PlayerSdk.initializePlayback(
                context.applicationContext as Application,
                PlayerSdk.PlaybackConfig(
                    preferences = SharedPreferencesPlayerKv(context.getSharedPreferences("player-core-test", Context.MODE_PRIVATE)),
                    cacheDirectory = { File(context.cacheDir, "player-core-test-cache") },
                    openApp = PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE),
                    notification =
                        PlayerSdk.PlaybackNotification(
                            channelId = "core_playback_test",
                            channelName = "Core playback test",
                            channelDescription = "Playback controls in the library test",
                            channelImportance = NotificationManager.IMPORTANCE_LOW,
                            id = TEST_NOTIFICATION_ID,
                            smallIcon = R.drawable.sdk_player_ic_notification_music,
                        ),
                ),
            )
        }
        val activity = instrumentation.startActivitySync(launch)
        try {
            PlayerGateways.source = TestSourceGateway()
            PlayerGateways.progress = TestProgressGateway()
            val activeEngine =
                FutureTask { PlaybackService.engine(context) }
                    .also { instrumentation.runOnMainSync(it) }
                    .get()
            engine = activeEngine
            instrumentation.runOnMainSync {
                activeEngine.controller().startVideoPlayback(
                    activeEngine.player(),
                    Uri.fromFile(media).toString(),
                    null,
                    true,
                    { activeEngine.release() },
                    "core-test",
                )
            }
            waitForPlaying(instrumentation, activeEngine)
            waitUntil(instrumentation, 5_000) { activeEngine.player().mediaPlayer != null }
            instrumentation.runOnMainSync { activeEngine.player().mediaPlayer?.setLooping(true) }
            waitUntil(instrumentation, 5_000) { hasServiceInstance() }

            instrumentation.runOnMainSync {
                PlaybackService.updateSession(context, activeEngine, "Invalidated start", "Multitrack", null, 0, 3_000, true)
                PlaybackService.forceStopSession(context)
            }
            waitUntil(instrumentation, 5_000) { !hasServiceInstance() }
            waitForNoNotification(context)

            instrumentation.runOnMainSync {
                PlaybackService.updateSession(context, activeEngine, "Old session", "Multitrack", null, 0, 3_000, true)
                PlaybackService.forceStopSession(context)
                PlaybackService.updateSession(context, activeEngine, "Core test", "Multitrack", null, 0, 3_000, true)
            }
            val notification = waitForNotification(context)
            assertEquals("Core test", notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
            assertNotNull(notification)
            assertEquals(3, notification.actions.size)
            assertArrayEquals(intArrayOf(0, 1, 2), notification.extras.getIntArray(EXTRA_COMPACT_ACTIONS))
            assertTrue(isWakeLockHeld())
            assertTrue(isWifiLockHeld())
            Thread.sleep(WAKE_LOCK_RENEWAL_CHECK_MS)
            assertTrue(isWakeLockHeld())

            instrumentation.runOnMainSync { notification.actions[1].actionIntent.send() }
            waitForPaused(instrumentation, activeEngine)
            waitForNoNotification(context)
            assertFalse(isWakeLockHeld())
            assertFalse(isWifiLockHeld())

            PlaybackService.updateSession(context, activeEngine, "Core test", "Multitrack", null, 0, 3_000, false)
            val playNotification = waitForNotification(context)
            instrumentation.runOnMainSync { playNotification.actions[1].actionIntent.send() }
            waitForPlaying(instrumentation, activeEngine)

            PlaybackService.updateSession(context, activeEngine, "Core test", "Multitrack", null, 0, 3_000, true)
            val controller = MediaController(context, notificationToken(waitForNotification(context)))
            instrumentation.runOnMainSync {
                assertTrue(controller.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE)))
                controller.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
            }
            waitForPaused(instrumentation, activeEngine)

            PlaybackService.updateSession(context, activeEngine, "Core test", "Multitrack", null, 0, 3_000, false)
            val playController = MediaController(context, notificationToken(waitForNotification(context)))
            instrumentation.runOnMainSync { playController.transportControls.play() }
            waitForPlaying(instrumentation, activeEngine)

            PlaybackService.updateSession(context, activeEngine, "Core test", "Multitrack", null, 0, 3_000, true)
            val seekController = MediaController(context, notificationToken(waitForNotification(context)))
            instrumentation.runOnMainSync { seekController.transportControls.seekTo(1_500) }
            waitUntil(instrumentation, 5_000) { activeEngine.player().currentPosition >= 1_200 }

            PlaybackService.updateSession(context, activeEngine, "Core test", "Multitrack", null, 0, 3_000, true)
            val stopController = MediaController(context, notificationToken(waitForNotification(context)))
            instrumentation.runOnMainSync { stopController.transportControls.stop() }
            waitForNoNotification(context)
            var stillPlaying = true
            instrumentation.runOnMainSync { stillPlaying = activeEngine.player().isPlaying }
            assertEquals(false, stillPlaying)
            assertFalse(isWakeLockHeld())
            assertFalse(isWifiLockHeld())

            context.stopService(Intent(context, PlaybackService::class.java))
            waitUntil(instrumentation, 5_000) { !hasServiceInstance() }
            instrumentation.runOnMainSync { notification.actions[1].actionIntent.send() }
            instrumentation.waitForIdleSync()
            waitForNoNotification(context)
            assertFalse(isWakeLockHeld())
            assertFalse(isWifiLockHeld())
        } finally {
            PlaybackService.forceStopSession(context)
            instrumentation.runOnMainSync {
                engine?.release()
                activity.finish()
            }
            PlayerGateways.source = previousSource
            PlayerGateways.progress = previousProgress
            media.delete()
        }
    }

    private fun waitForTracks(
        instrumentation: android.app.Instrumentation,
        selection: EngineTrackSelection,
    ): TrackInfo {
        val deadline = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < deadline) {
            var tracks: TrackInfo? = null
            instrumentation.runOnMainSync { tracks = selection.getTrackInfo() }
            val current = tracks
            if (current != null && current.getVideo().isNotEmpty() && current.getAudio().size >= 2) {
                return current
            }
            Thread.sleep(50)
        }
        error("等待真实媒体轨道超时")
    }

    private fun selectorParameters(
        instrumentation: android.app.Instrumentation,
        selector: DefaultTrackSelector,
    ): DefaultTrackSelector.Parameters {
        var parameters: DefaultTrackSelector.Parameters? = null
        instrumentation.runOnMainSync { parameters = selector.parameters }
        return checkNotNull(parameters)
    }

    private fun waitForPlaying(
        instrumentation: android.app.Instrumentation,
        engine: PlaybackEngine,
    ) {
        waitUntil(instrumentation, 15_000) { engine.player().isPlaying }
    }

    private fun waitForPaused(
        instrumentation: android.app.Instrumentation,
        engine: PlaybackEngine,
    ) {
        waitUntil(instrumentation, 10_000) { !engine.player().isPlaying }
    }

    private fun waitUntil(
        instrumentation: android.app.Instrumentation,
        timeoutMs: Long,
        condition: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            var ready = false
            instrumentation.runOnMainSync { ready = condition() }
            if (ready) return
            Thread.sleep(50)
        }
        error("等待播放器状态超时")
    }

    private fun waitForNotification(context: Context): Notification {
        val manager = checkNotNull(context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            val session =
                manager.activeNotifications.firstOrNull {
                    it.id == TEST_NOTIFICATION_ID && it.notification.extras.containsKey(EXTRA_MEDIA_SESSION)
                }
            if (session != null) return session.notification
            Thread.sleep(50)
        }
        error("播放服务没有发布通知")
    }

    private fun waitForNoNotification(context: Context) {
        val manager = checkNotNull(context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (manager.activeNotifications.none { it.id == TEST_NOTIFICATION_ID }) return
            Thread.sleep(50)
        }
        error("停止指令没有移除播放通知")
    }

    private fun grantNotificationPermission(instrumentation: android.app.Instrumentation) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                instrumentation.targetContext.packageName,
                "android.permission.POST_NOTIFICATIONS",
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun notificationToken(notification: Notification): MediaSession.Token =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkNotNull(notification.extras.getParcelable(EXTRA_MEDIA_SESSION, MediaSession.Token::class.java))
        } else {
            checkNotNull(notification.extras.getParcelable(EXTRA_MEDIA_SESSION))
        }

    private fun isWakeLockHeld(): Boolean = lockHeld("wakeLock")

    private fun isWifiLockHeld(): Boolean = lockHeld("wifiLock")

    private fun lockHeld(fieldName: String): Boolean {
        val instanceField = PlaybackService::class.java.getDeclaredField("instance").apply { isAccessible = true }
        val service = instanceField.get(null) as? PlaybackService ?: return false
        val lockField = service.javaClass.getDeclaredField(fieldName).apply { isAccessible = true }
        val lock = lockField.get(service) ?: return false
        return lock.javaClass.getMethod("isHeld").invoke(lock) as Boolean
    }

    private fun hasServiceInstance(): Boolean {
        val instanceField = PlaybackService::class.java.getDeclaredField("instance").apply { isAccessible = true }
        return instanceField.get(null) != null
    }

    private fun copyAsset(
        context: Context,
        instrumentation: android.app.Instrumentation,
        name: String,
    ): File {
        val output = File(context.cacheDir, name)
        instrumentation.context.assets.open(name).use { input ->
            output.outputStream().use { target -> input.copyTo(target) }
        }
        return output
    }

    private class RealTrackHost(
        private val context: Context,
        private val selector: DefaultTrackSelector,
        private val player: ExoPlayer,
    ) : EngineTrackSelection.Host {
        override fun trackSelector(): DefaultTrackSelector = selector

        override fun internalPlayer(): ExoPlayer = player

        override fun appContext(): Context = context
    }

    private class TestSourceGateway : SourceGateway {
        private val fetcher = TestPlayFetcher()

        override fun source(key: String): SourceInfo? = null

        override fun parseOptions(): List<ParseOption> = emptyList()

        override fun saveCurrentSourceKey(key: String) = Unit

        override fun clearCurrentSourceKey() = Unit

        override fun vipParseFlags(): List<String>? = emptyList()

        override fun noAdByFlag(flag: String?): Boolean = true

        override fun checkReplaceProxy(url: String): String = url

        override fun localProxyAddress(loopback: Boolean): String = "http://127.0.0.1:1/"

        override fun newPlayFetcher(): PlayFetcher = fetcher

        override suspend fun fetchText(
            url: String,
            headers: Map<String, String>,
        ): String = ""

        override fun putM3u8Content(content: String): String = content

        override fun hostScriptFor(url: String): String = ""

        override fun publishDashData(base64: String) = Unit

        override fun defaultParse(): ParseOption? = null

        override fun jsonExt(
            key: String,
            jxs: LinkedHashMap<String, String>,
            url: String,
        ): JSONObject? = null

        override fun jsonExtMix(
            flag: String,
            key: String,
            name: String,
            jxs: LinkedHashMap<String, HashMap<String, String>>,
            url: String,
        ): JSONObject? = null

        override fun superParseBuildTargets(
            jxs: LinkedHashMap<String, HashMap<String, String>>,
            flag: String,
        ): Any? = null

        override fun superParse(
            jxs: LinkedHashMap<String, HashMap<String, String>>,
            flag: String,
            webUrl: String,
            targets: Any?,
        ): JSONObject = JSONObject()

        override fun superParseJsonJx(
            targets: Any?,
            webUrl: String,
        ): JSONObject? = null

        override fun isVideoForParse(
            source: SourceInfo?,
            webUrl: String,
            url: String,
        ): Boolean = false

        override fun stopSuperParse() = Unit

        override fun isFilterForParse(
            webUrl: String,
            url: String,
        ): Boolean = false

        override fun isHeaderSendable(
            key: String,
            value: String,
        ): Boolean = true

        override fun adHostsRegex(): HashMap<String, ArrayList<String>> = HashMap()
    }

    private class TestPlayFetcher : PlayFetcher {
        override val playResults: Flow<JSONObject?> = MutableStateFlow(null)

        override val preloadResults: Flow<JSONObject?> = MutableStateFlow(null)

        override fun getPlay(
            sourceKey: String?,
            flag: String?,
            progressKey: String?,
            url: String?,
            subtitleCacheKey: String?,
        ) = Unit

        override fun getPlayForPreload(
            sourceKey: String?,
            playFlag: String?,
            progressKey: String?,
            url: String?,
            subtitleKey: String?,
        ) = Unit

        override fun cancelPlayRequest() = Unit
    }

    private class TestProgressGateway : ProgressGateway {
        override fun ownerOf(media: PlaybackMedia?): String? = null

        override fun canRecord(progressKey: String?): Boolean = false

        override fun save(
            owner: String?,
            progressKey: String?,
            positionMs: Long,
            durationMs: Long,
        ): Boolean = false

        override fun onPlayStart(progressKey: String?) = Unit

        override fun clear(
            owner: String?,
            progressKey: String?,
            discard: Boolean,
        ) = Unit

        override fun inherit(
            owner: String?,
            fromKey: String?,
            toKey: String?,
            positionMs: Long,
        ) = Unit

        override fun isIncognito(): Boolean = true

        override fun touchHistory(
            sourceKey: String?,
            media: PlaybackMedia?,
        ) = Unit

        override fun savePlayerConfig(
            media: PlaybackMedia,
            config: String,
        ) = Unit

        override fun lineFlagsInDisplayOrder(media: PlaybackMedia?): List<String> = emptyList()

        override fun lineFlagIndex(
            lineFlags: List<String>?,
            currentFlag: String?,
        ): Int = -1

        override fun sameEpisodeIndex(
            current: MediaEpisode?,
            target: List<MediaEpisode>?,
            fallbackIndex: Int,
        ): Int = EpisodeMatcher.sameEpisodeIndex(current, target, fallbackIndex)

        override suspend fun readCache(urlKey: String): Any? = null

        override suspend fun readCacheHistory(progressKey: String): Any? = null

        override suspend fun deleteCache(key: String) = Unit

        override fun onEpisodeStart(media: PlaybackMedia?) = Unit

        override fun onProgress(
            media: PlaybackMedia?,
            positionMs: Int,
            durationMs: Int,
        ) = Unit

        override fun flushHistory(
            media: PlaybackMedia?,
            positionMs: Int,
            durationMs: Int,
        ): Boolean = false

        override fun markFinished(media: PlaybackMedia?) = Unit
    }

    companion object {
        private const val EXTRA_COMPACT_ACTIONS = "android.compactActions"
        private const val TEST_NOTIFICATION_ID = 10_051
        private const val EXTRA_MEDIA_SESSION = "android.mediaSession"
        private const val WAKE_LOCK_RENEWAL_CHECK_MS = 21_000L
    }
}
