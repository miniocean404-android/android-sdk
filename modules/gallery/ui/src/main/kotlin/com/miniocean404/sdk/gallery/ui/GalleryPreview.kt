package com.miniocean404.sdk.gallery.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import com.miniocean404.sdk.gallery.GalleryCrop
import com.miniocean404.sdk.gallery.GalleryMedia
import com.miniocean404.sdk.gallery.GalleryOptions
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max

@Composable
internal fun GalleryPreview(
    initial: GalleryMedia,
    items: List<GalleryMedia>,
    selected: List<GalleryMedia>,
    options: GalleryOptions,
    cover: Boolean,
    original: Boolean,
    onOriginal: (Boolean) -> Unit,
    onToggle: (GalleryMedia) -> Unit,
    onMove: (Int, Int) -> Unit,
    onConfirm: (GalleryMedia) -> Unit,
    onEdit: (GalleryMedia) -> Unit,
    onRecognize: ((GalleryMedia) -> Unit)?,
    onCrop: (GalleryMedia, GalleryCrop) -> Unit,
    thumbnailBounds: (GalleryMedia) -> Rect?,
    onCurrent: (GalleryMedia) -> Unit,
    onDismiss: () -> Unit,
    positions: MutableMap<Uri, Long>,
    edited: Map<Uri, GalleryMedia>,
    inspected: Map<Uri, GalleryMedia>,
    crops: Map<Uri, GalleryCrop>,
    editing: Boolean,
) {
    var uri by rememberSaveable { mutableStateOf(initial.uri) }
    var bars by rememberSaveable { mutableStateOf(true) }
    var closing by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val latestItems by rememberUpdatedState(items)
    val index by remember { derivedStateOf { latestItems.indexOfFirst { it.uri == uri } } }
    val current = inspected[uri] ?: items.getOrNull(index) ?: selected.firstOrNull { it.uri == uri } ?: initial
    val media = edited[current.uri] ?: current
    val isCover = cover && current.isFullscreen && !media.isVideo
    val picked = selected.indexOfFirst { it.uri == current.uri } + 1

    fun adjacent(step: Int) = if (index >= 0) latestItems.getOrNull(index + step) else null
    LaunchedEffect(current.uri) { onCurrent(current) }
    LaunchedEffect(closing) {
        progress.animateTo(if (closing) 0f else 1f, tween(235))
        if (closing) onDismiss()
    }
    BackHandler(enabled = !editing) { closing = true }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .then(if (editing) Modifier.clearAndSetSemantics { } else Modifier.testTag("gallery_preview"))
            .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        val viewport = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        if (viewport.width <= 0f || viewport.height <= 0f) return@BoxWithConstraints
        key(media.uri) {
            var source by remember {
                mutableStateOf(
                    if (media.width > 0 && media.height > 0) Size(media.width.toFloat(), media.height.toFloat()) else viewport,
                )
            }
            var error by remember { mutableStateOf<String?>(null) }
            var holding by remember { mutableStateOf(false) }
            var frame by remember { mutableStateOf(false) }
            var liveSize by remember { mutableStateOf<Size?>(null) }
            val videoUri =
                when {
                    media.isVideo -> media.uri
                    media.isLive && holding -> livePreviewUri(media) { error = it }
                    else -> null
                }
            val player =
                videoUri?.let { video ->
                    rememberPreviewPlayer(
                        video,
                        live = !media.isVideo,
                        positions = positions,
                        onFrame = { frame = true },
                        onSize = { if (media.isVideo) source = it else liveSize = it },
                        onError = { error = it },
                    )
                }
            LaunchedEffect(editing, player) { if (editing) player?.pause() }
            val transform = remember(viewport, source, isCover) { PreviewTransform(viewport, source, isCover, crops[current.uri]) }

            fun saveCrop() {
                if (isCover && transform.scale >= transform.minimum) {
                    val rect = transform.crop()
                    onCrop(current, GalleryCrop(rect.left, rect.top, rect.right, rect.bottom))
                }
            }
            LaunchedEffect(transform) { saveCrop() }
            val scope = rememberCoroutineScope()
            var motion by remember { mutableStateOf<Job?>(null) }
            val gestures =
                Modifier
                    .pointerInput(transform, media.isLive) {
                        detectTapGestures(
                            onTap = { bars = !bars },
                            onDoubleTap = {
                                motion?.cancel()
                                motion =
                                    scope.launch {
                                        val min = transform.minimum
                                        transform.zoomTo(if (transform.scale > min) min else min * 2.5f, it)
                                        saveCrop()
                                    }
                            },
                            onLongPress =
                                if (media.isLive) {
                                    {
                                        error = null
                                        frame = false
                                        holding = true
                                    }
                                } else {
                                    null
                                },
                            onPress = {
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    holding = false
                                }
                            },
                        )
                    }.pointerInput(transform) {
                        previewGestures(transform, onStart = {
                            motion?.cancel()
                            transform.pull = 0f
                            transform.slide = 0f
                        }) { page, dismiss ->
                            if (dismiss) {
                                closing = true
                            } else {
                                motion =
                                    scope.launch {
                                        val target = if (page == 0) null else adjacent(page)
                                        if (transform.slide != 0f || transform.pull != 0f) {
                                            val pull = transform.pull
                                            val slide = transform.slide
                                            val end = if (target == null) 0f else -page * viewport.width
                                            animate(0f, 1f, animationSpec = tween(180)) { t, _ ->
                                                transform.pull = pull * (1f - t)
                                                transform.slide = lerp(slide, end, t)
                                            }
                                        }
                                        if (transform.scale < transform.minimum) transform.zoomTo(transform.minimum)
                                        saveCrop()
                                        if (target != null) uri = target.uri
                                    }
                            }
                        }
                    }
            val thumb = thumbnailBounds(current)?.translate(-origin)?.takeUnless { it.isEmpty }
            val reveal = { progress.value * (1f - transform.pull / viewport.height).coerceIn(0f, 1f) }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = reveal() }.background(Color.Black))
            if (transform.slide != 0f) {
                val side = if (transform.slide < 0f) 1 else -1
                adjacent(side)?.let { other ->
                    val neighbor = edited[other.uri] ?: other
                    Box(
                        Modifier.fillMaxSize().graphicsLayer { translationX = side * viewport.width + transform.slide },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (neighbor.isVideo) {
                            val ratio = neighbor.width.coerceAtLeast(1).toFloat() / neighbor.height.coerceAtLeast(1)
                            GalleryThumbnail(neighbor, Modifier.aspectRatio(ratio))
                        } else {
                            AsyncImage(
                                neighbor.uri,
                                null,
                                Modifier.fillMaxSize(),
                                contentScale = if (cover && other.isFullscreen) ContentScale.Crop else ContentScale.Fit,
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .then(gestures)
                    .sharedPreview(transform, thumb) { progress.value },
                contentAlignment = Alignment.Center,
            ) {
                val image =
                    Modifier.graphicsLayer {
                        val start =
                            if (thumb == null) {
                                transform.minimum
                            } else {
                                max(
                                    thumb.width / transform.fitted.width,
                                    thumb.height / transform.fitted.height,
                                )
                            }
                        scaleX = lerp(start, transform.scale, progress.value)
                        scaleY = scaleX
                        translationX = transform.offset.x * progress.value
                        translationY = transform.offset.y * progress.value
                    }
                val fitted = image.aspectRatio(source.width / source.height)
                if (media.isVideo) {
                    if (!frame) GalleryThumbnail(media, fitted)
                } else {
                    AsyncImage(
                        media.uri,
                        contentDescription = media.displayName,
                        modifier = image.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        onSuccess = {
                            val loaded = it.painter.intrinsicSize
                            if (media.width <= 0 || media.height <= 0) {
                                if (loaded != Size.Unspecified && loaded.width > 0f && loaded.height > 0f) source = loaded
                            }
                        },
                        onError = { error = "无法加载图片，请检查文件或权限" },
                    )
                }
                if (player != null) {
                    val video = liveSize?.let { image.aspectRatio(it.width / it.height) } ?: fitted
                    PreviewVideo(player, video.graphicsLayer { alpha = if (frame) 1f else 0f })
                }
            }
            if (bars && !holding && transform.pull == 0f && !closing) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = progress.value }
                        .background(Color(0xCC111111))
                        .statusBarsPadding()
                        .padding(start = 4.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton({ closing = true }, Modifier.testTag("gallery_preview_back")) {
                        Icon(painterResource(R.drawable.sdk_gallery_back), "返回相册", tint = Color.White.copy(alpha = 0.8f))
                    }
                    if (media.isLive) Text("LIVE", color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    if (!media.isVideo && onRecognize != null) {
                        IconButton({ onRecognize(current) }, Modifier.testTag("gallery_recognize")) {
                            Icon(Icons.Outlined.QrCodeScanner, "识别图片", tint = Color.White)
                        }
                    }
                    if (options.maxSelection > 1) {
                        GalleryCheck(picked, { onToggle(current) }, Modifier.testTag("gallery_preview_check"))
                    }
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .graphicsLayer { alpha = progress.value }
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)))),
                ) {
                    if (player != null && media.isVideo) PreviewVideoControls(player)
                    if (options.maxSelection > 1 && selected.isNotEmpty()) {
                        PreviewSelection(selected, current.uri, edited, { uri = it.uri }, onMove)
                    }
                    val currentOnly = options.maxSelection == 1 || selected.isEmpty()
                    val modified = current.uri in edited || crops[current.uri]?.isChanged == true
                    GalleryActions(
                        if (currentOnly && modified) options.copy(confirmText = options.editedConfirmText) else options,
                        selected.size,
                        original,
                        onOriginal,
                        onConfirm = { onConfirm(current) },
                        onAction = if (options.allowEditing) ({ onEdit(current) }) else null,
                        preview = true,
                    )
                }
            }
            error?.let {
                Text(it, Modifier.align(Alignment.Center).background(Color.Black).padding(12.dp), color = Color.White)
            }
        }
    }
}

private fun Modifier.sharedPreview(
    transform: PreviewTransform,
    thumb: Rect?,
    progress: () -> Float,
): Modifier =
    graphicsLayer {
        val t = progress()
        val delta = (thumb?.center ?: size.center) - size.center
        translationX = delta.x * (1f - t) + transform.slide
        translationY = delta.y * (1f - t) + transform.pull * t
        scaleX = 1f - (transform.pull / size.height).coerceIn(0f, 0.5f) * t
        scaleY = scaleX
        if (thumb == null) alpha = t
    }.drawWithContent {
        val x = (size.width - (thumb?.width ?: size.width)) * (1f - progress()) / 2
        val y = (size.height - (thumb?.height ?: size.height)) * (1f - progress()) / 2
        clipRect(x, y, size.width - x, size.height - y) { this@drawWithContent.drawContent() }
    }
