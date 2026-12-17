package com.miniocean404.sdk.editor.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.miniocean404.sdk.editor.CropRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [onDone] receives the original URI for unchanged media, or a temporary content URI for exports.
 * Keep [companionVideo] readable until this composable leaves composition. */
@Composable
public fun MediaEditor(
    source: Uri,
    video: Boolean,
    onCancel: () -> Unit,
    onDone: (Uri) -> Unit,
    modifier: Modifier = Modifier,
    isHdr: Boolean = false,
    isLive: Boolean = false,
    companionVideo: Uri? = null,
    onAi: ((Uri) -> Unit)? = null,
): Unit =
    key(source, video, companionVideo) {
        val context = LocalContext.current
        val session = remember { EditorSession() }
        val changes = session.visible
        val tool = session.tool
        val covering = tool == Tool.COVER
        val trimming = tool == Tool.TRIM
        val crop = tool == Tool.CROP
        val movieUri = if (video) source else companionVideo?.takeIf { covering || changes.coverMs != null }
        var bitmap by remember { mutableStateOf<Bitmap?>(null) }
        var output by remember { mutableStateOf<Output?>(null) }
        val play = video && session.playing && !trimming && !crop && tool != Tool.TEXT && output == null
        val playback = rememberPlayback(movieUri, play, changes.videoCut, changes.mix.original)
        val music = rememberPlayback(changes.mix.track?.uri, play, changes.mix.cut, changes.mix.volume)
        LaunchedEffect(movieUri, changes.coverMs, covering) {
            if (!covering && changes.coverMs != null) playback?.player?.seekTo(changes.coverMs)
        }
        LaunchedEffect(source) {
            if (!video) {
                val request =
                    ImageRequest
                        .Builder(context)
                        .data(source)
                        .allowHardware(false)
                        .size(2560, 2560)
                        .build()
                when (val result = SingletonImageLoader.get(context).execute(request)) {
                    is SuccessResult -> bitmap = withContext(Dispatchers.Default) { result.image.toBitmap() }
                    is ErrorResult -> session.error = "无法读取照片（${result.throwable.javaClass.simpleName}），请检查权限和格式"
                }
            }
        }
        val image = bitmap
        val size = playback?.size ?: image?.let { IntSize(it.width, it.height) } ?: IntSize.Zero
        val mosaic =
            remember(image) {
                image?.let {
                    val scale = 48f / minOf(it.width, it.height)
                    Bitmap.createScaledBitmap(it, (it.width * scale).toInt(), (it.height * scale).toInt(), false)
                }
            }

        fun cancel() {
            if (tool != null) session.choose(null) else onCancel()
        }
        BackHandler(onBack = ::cancel)
        Box(
            modifier
                .fillMaxSize()
                .testTag("media_editor")
                .background(Color.Black)
                .imePadding(),
        ) {
            val stage =
                when {
                    crop -> {
                        Modifier.statusBarsPadding().navigationBarsPadding().padding(bottom = 128.dp)
                    }

                    trimming || covering -> {
                        Modifier
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 30.dp, vertical = 24.dp)
                            .padding(bottom = 108.dp)
                    }

                    else -> {
                        Modifier
                    }
                }
            val failure = session.error ?: playback?.error
            if (failure != null) {
                Text(failure, Modifier.align(Alignment.Center).padding(16.dp), color = Color.White)
            } else if (playback != null && size == IntSize.Zero) {
                // ExoPlayer needs an attached texture before it can report the size of a paused video.
                VideoPreview(playback, stage.fillMaxSize())
            } else if (size.width > 0 && size.height > 0) {
                EditorStage(session, playback, image, mosaic, size, stage.fillMaxSize())
            } else {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = editorGreen)
            }
            val bottom = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            when (tool) {
                Tool.CROP -> {
                    CropActions(session, bottom)
                }

                Tool.TRIM, Tool.COVER -> {
                    if (playback != null && movieUri != null) EditorTimeline(session, movieUri, playback, bottom)
                }

                Tool.MUSIC -> {
                    MusicPanel(session, music, bottom)
                }

                Tool.STICKER -> {
                    StickerPanel(session, bottom)
                }

                Tool.TEXT -> {
                    TextPanel(session)
                }

                else -> {
                    EditorHeader(
                        session,
                        video,
                        isLive,
                        Modifier
                            .align(Alignment.TopCenter)
                            .background(Brush.verticalGradient(listOf(Color.Black.copy(.32f), Color.Transparent)))
                            .statusBarsPadding(),
                        onCancel,
                    )
                    EditorToolbar(session, video, source, onAi, bottom) {
                        if (session.current == Changes()) {
                            onDone(source)
                        } else {
                            output =
                                when {
                                    video -> Output.Video
                                    isLive && companionVideo != null -> Output.Motion
                                    else -> Output.Photo
                                }
                        }
                    }
                }
            }
            if (session.showLiveOptions) {
                LiveOptions(session, companionVideo != null) { output = it }
            }
            output?.let {
                ExportDialog(source, video, isHdr, isLive, companionVideo, it, session.current, size, mosaic, { output = null }, onDone)
            }
        }
    }

@Composable
private fun EditorStage(
    session: EditorSession,
    playback: EditorPlayback?,
    image: Bitmap?,
    mosaic: Bitmap?,
    size: IntSize,
    modifier: Modifier,
) {
    val layers = session.visible.layers
    val crop = if (session.tool == Tool.CROP) CropRect() else layers.crop
    val sideways = layers.rotation % 180 != 0
    val width = size.width * (crop.right - crop.left)
    val height = size.height * (crop.bottom - crop.top)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val scale =
            if (sideways) {
                minOf(maxWidth.value / height, maxHeight.value / width)
            } else {
                minOf(maxWidth.value / width, maxHeight.value / height)
            }
        // Keep the video texture and eraser layer screen-sized even for a very narrow crop.
        val uncutScale =
            if (sideways) {
                minOf(maxWidth.value / size.height, maxHeight.value / size.width)
            } else {
                minOf(maxWidth.value / size.width, maxHeight.value / size.height)
            }
        if (uncutScale <= 0f) return@BoxWithConstraints
        Box(
            Modifier
                .requiredSize((width * scale).dp, (height * scale).dp)
                .graphicsLayer { rotationZ = layers.rotation.toFloat() }
                .clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .requiredSize((size.width * uncutScale).dp, (size.height * uncutScale).dp)
                    .graphicsLayer {
                        scaleX = scale / uncutScale
                        scaleY = scaleX
                        translationX = this.size.width * scaleX * (1 - crop.right - crop.left) / 2
                        translationY = this.size.height * scaleY * (1 - crop.bottom - crop.top) / 2
                    },
            ) {
                if (playback != null) {
                    VideoPreview(playback, Modifier.fillMaxSize())
                } else if (image != null) {
                    Image(image.asImageBitmap(), "照片", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                }
                LayerCanvas(
                    layers,
                    if (session.eraser) Tool.ERASE else session.tool,
                    session.color,
                    mosaic,
                    if (playback != null && session.tool == null) {
                        Modifier.fillMaxSize().clickable { session.playing = !session.playing }
                    } else {
                        Modifier.fillMaxSize()
                    },
                    session::updateLayers,
                )
            }
        }
    }
}
