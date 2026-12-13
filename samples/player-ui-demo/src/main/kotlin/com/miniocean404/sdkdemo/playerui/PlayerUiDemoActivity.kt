package com.miniocean404.sdkdemo.playerui

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.miniocean404.sdk.player.PageHost
import com.miniocean404.sdk.player.state.PlayState
import com.miniocean404.sdk.player.ui.PlayContainer
import com.miniocean404.sdk.player.ui.music.LyricLine
import com.miniocean404.sdk.player.ui.music.MusicGlassConfig
import com.miniocean404.sdk.player.ui.music.MusicPlayerScreen
import com.miniocean404.sdk.player.ui.music.MusicPlayerState
import com.miniocean404.sdk.player.ui.panel.PlayerPanelHost
import com.miniocean404.sdk.player.ui.playerInSystemPictureInPicture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class PlayerUiDemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as PlayerUiDemoApplication).bindLocalLibrary()
        setContent {
            val colors =
                if (isSystemInDarkTheme()) {
                    darkColorScheme(primary = Color(0xFF76DBC8), surface = Color(0xFF142825))
                } else {
                    lightColorScheme(primary = Color(0xFF006959), surface = Color(0xFFF1F7F4))
                }
            MaterialTheme(colorScheme = colors) {
                val library by produceState<DemoLibrary?>(null) {
                    value = withContext(Dispatchers.IO) { demoLibrary(this@PlayerUiDemoActivity) }
                }
                Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                    val prepared = library
                    if (prepared == null) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.player_ui_demo_loading))
                        }
                    } else {
                        DemoPlayer(prepared)
                    }
                }
            }
        }
    }

    @Composable
    @OptIn(ExperimentalLayoutApi::class)
    private fun DemoPlayer(library: DemoLibrary) {
        var music by rememberSaveable { mutableStateOf(false) }
        var fullscreen by rememberSaveable { mutableStateOf(false) }
        var videoIndex by rememberSaveable { mutableStateOf(0) }
        var audioIndex by rememberSaveable { mutableStateOf(0) }
        val mode = if (music) PlayContainer.Mode.AUDIO else PlayContainer.Mode.VIDEO
        var container by remember { mutableStateOf<PlayContainer?>(null) }
        var videoPosition by remember(mode) { mutableLongStateOf(0L) }
        var videoDuration by remember(mode) { mutableLongStateOf(0L) }
        val pip = playerInSystemPictureInPicture()
        val musicState = remember { MusicPlayerState() }
        var collected by remember { mutableStateOf(false) }
        val host = this
        val subtitles =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) container?.onLocalSubtitlePicked(uri)
            }
        val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        val pageHost =
            remember {
                object : PageHost {
                    override fun context(): Context = host

                    override fun isPageAlive(): Boolean = !host.isFinishing && !host.isDestroyed

                    override fun runOnUi(action: Runnable) = host.runOnUiThread(action)

                    override fun toast(text: CharSequence) = Toast.makeText(host, text, Toast.LENGTH_SHORT).show()

                    override fun launchLocalSubtitlePicker() = subtitles.launch(arrayOf("*/*"))

                    override fun requestNotificationPermission() {
                        if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }

                    override fun showEpisodeSheet() {
                        if (music) musicState.showQueue()
                    }

                    override fun onPlaybackLinesExhausted(): Boolean = false
                }
            }

        fun leaveFullscreen() {
            fullscreen = false
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

        BackHandler(enabled = music || fullscreen) {
            if (container?.onBackPressed() == true) return@BackHandler
            if (music) music = false else leaveFullscreen()
        }
        LifecycleEventEffect(Lifecycle.Event.ON_START) { container?.hostResume() }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { container?.hostPause() }

        val modifier =
            if (fullscreen ||
                pip
            ) {
                Modifier.fillMaxSize()
            } else {
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            }
        PlayerPanelHost {
            if (music) {
                Box(modifier) {
                    key(mode) {
                        DemoPlaybackView(host, mode, pageHost, Modifier.size(1.dp), false, { container = it }) { released ->
                            if (container === released) container = null
                        }
                    }
                    MusicPlayerScreen(
                        state = musicState,
                        glassConfig = MusicGlassConfig(true, 20f, 12f, 0.65f, true),
                        artworkColorScheme = null,
                        onBack = { music = false },
                        onTogglePlay = {
                            container?.let { player ->
                                if (player.kernelView?.isPlaying == true) player.kernelView?.pause() else player.ensurePlaybackActive()
                                player.scheduler.updateMusicSession()
                            }
                        },
                        onPrevious = { if (audioIndex > 0) audioIndex-- },
                        onNext = { if (audioIndex < library.audio.lastIndex) audioIndex++ },
                        onSeek = { container?.kernelView?.seekTo(it) },
                        onSelectQueue = { audioIndex = it },
                        onCyclePlayMode = { musicState.updatePlayMode(musicState.playMode.toggled()) },
                        onToggleCollect = {
                            collected = !collected
                            musicState.updateCollected(collected)
                        },
                        onCast = { container?.showCastDialog() },
                    )
                }
            } else {
                Column(modifier) {
                    val progress =
                        Modifier.semantics {
                            progressBarRangeInfo =
                                ProgressBarRangeInfo(
                                    videoPosition.toFloat(),
                                    0f..videoDuration.coerceAtLeast(1L).toFloat(),
                                )
                        }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val videoModifier =
                            if (fullscreen || pip) {
                                Modifier.fillMaxSize().testTag("player_ui_demo_expanded_video").then(progress)
                            } else {
                                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                            }
                        key(mode) {
                            DemoPlaybackView(host, mode, pageHost, videoModifier, !fullscreen && !pip, { container = it }) { released ->
                                if (container === released) container = null
                            }
                        }
                    }
                    if (!fullscreen && !pip) {
                        FlowRow(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { music = true }, modifier = Modifier.testTag("player_ui_demo_music")) {
                                Text(stringResource(R.string.player_ui_demo_music))
                            }
                            TextButton(
                                modifier = Modifier.testTag("player_ui_demo_fullscreen"),
                                onClick = {
                                    fullscreen = true
                                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                },
                            ) {
                                Text(stringResource(R.string.player_ui_demo_fullscreen))
                            }
                            if (videoPosition > 0L && supportsPip()) {
                                TextButton(onClick = { enterDemoPip() }, modifier = Modifier.testTag("player_ui_demo_pip")) {
                                    Text(stringResource(R.string.player_ui_demo_pip))
                                }
                            }
                            TextButton(
                                modifier = Modifier.testTag("player_ui_demo_subtitle"),
                                onClick = { container?.onLocalSubtitlePicked(library.subtitle) },
                            ) {
                                Text(stringResource(R.string.player_ui_demo_subtitle))
                            }
                            TextButton(
                                modifier = Modifier.testTag("player_ui_demo_danmu"),
                                onClick = {
                                    container?.checkDanmu(library.danmaku) {
                                        pageHost.toast(getString(R.string.player_ui_demo_danmu_failed))
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.player_ui_demo_danmu))
                            }
                            library.video.forEachIndexed { index, episode ->
                                TextButton(
                                    modifier = Modifier.testTag("player_ui_demo_video_$index"),
                                    onClick = { videoIndex = index },
                                    enabled = index != videoIndex,
                                ) {
                                    Text(episode.name.orEmpty())
                                }
                            }
                        }
                        Text(
                            stringResource(R.string.player_ui_demo_playback_position, videoPosition / 1_000, videoDuration / 1_000),
                            Modifier
                                .padding(horizontal = 24.dp)
                                .testTag("player_ui_demo_video_progress")
                                .then(progress),
                        )
                    }
                }
            }
        }

        LaunchedEffect(container, mode, videoIndex, audioIndex) {
            val playback = container ?: return@LaunchedEffect
            if (playback.isAudioOnlyPage() != music) return@LaunchedEffect
            val episodes = if (music) library.audio else library.video
            val index = if (music) audioIndex else videoIndex
            val title = if (music) getString(R.string.player_ui_demo_music) else getString(R.string.player_ui_demo_name)
            playback.scheduler.beginSwitchPlayback()
            playback.setData(demoSession(episodes, index, title))
            if (music) {
                val track = requireNotNull(episodes[index].name)
                musicState.applyMeta(track, "", title, "", episodes.map { it.name.orEmpty() }, index, track)
                musicState.beginLyric(track)
                musicState.applyLyric(track, listOf(LyricLine(1_000, track), LyricLine(7_000, title)))
            }
        }
        LaunchedEffect(container, mode) {
            val view = container?.kernelView ?: return@LaunchedEffect
            while (true) {
                val position = view.currentPosition.coerceAtLeast(0L)
                val duration = view.duration.coerceAtLeast(0L)
                if (music) {
                    val state = view.playState
                    musicState.applyTick(
                        position,
                        duration,
                        state == PlayState.PREPARING || state == PlayState.BUFFERING,
                        view.isPlaying,
                    )
                } else {
                    videoPosition = if (view.hasVideoOutput) position else 0L
                    videoDuration = duration
                }
                delay(250)
            }
        }
    }

    private fun supportsPip(): Boolean =
        Build.VERSION.SDK_INT >= 26 && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun enterDemoPip() {
        if (Build.VERSION.SDK_INT >= 26 && supportsPip()) {
            val params = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
            check(enterPictureInPictureMode(params)) { "系统未能打开播放器小窗" }
        }
    }
}

@Composable
private fun DemoPlaybackView(
    activity: ComponentActivity,
    mode: PlayContainer.Mode,
    page: PageHost,
    modifier: Modifier,
    preview: Boolean,
    opened: (PlayContainer) -> Unit,
    closed: (PlayContainer) -> Unit,
) {
    AndroidView(
        factory = { context ->
            PlayContainer(activity, context, mode).apply {
                pageHostRef = page
                if (mode == PlayContainer.Mode.VIDEO) playerController.getSubtitleView().id = R.id.player_ui_demo_subtitle_layer
                opened(this)
            }
        },
        update = { if (mode == PlayContainer.Mode.VIDEO) it.setPreviewMode(preview) },
        onRelease = {
            it.hostDestroy()
            closed(it)
        },
        modifier = modifier,
    )
}
