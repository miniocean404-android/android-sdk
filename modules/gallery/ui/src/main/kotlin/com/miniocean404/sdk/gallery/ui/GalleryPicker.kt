package com.miniocean404.sdk.gallery.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.gallery.GalleryAccess
import com.miniocean404.sdk.gallery.GalleryFilter
import com.miniocean404.sdk.gallery.GalleryMedia
import com.miniocean404.sdk.gallery.GalleryOptions
import com.miniocean404.sdk.gallery.GalleryResult
import com.miniocean404.sdk.gallery.galleryPermissions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 宿主在取消或确认后移除选择器。编辑插槽接收当前媒体、取消回调和导出结果回调。 */
@Composable
public fun GalleryPicker(
    onDismiss: () -> Unit,
    onConfirm: (GalleryResult) -> Unit,
    options: GalleryOptions = GalleryOptions(),
    startFullscreen: Boolean = false,
    onRecognize: ((Uri) -> Unit)? = null,
    editor: (@Composable (GalleryMedia, () -> Unit, (Uri) -> Unit) -> Unit)? = null,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val enabled = options.allowEditing && editor != null
    val state =
        retain(options, enabled) {
            GalleryPickerState(context, options.copy(allowEditing = enabled))
        }
    var refresh by remember { mutableIntStateOf(0) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    val request = { permissions.launch(galleryPermissions(options.allowVideos)) }
    LifecycleResumeEffect(state) {
        refresh++
        onPauseOrDispose { }
    }
    LaunchedEffect(refresh, state) { if (refresh > 0) state.refresh() }

    var fullscreen by rememberSaveable { mutableStateOf(startFullscreen) }
    val fastScrolling = state.fastScrolling
    val collapse = animateFloatAsState(if (fastScrolling) 1f else 0f, tween(200), label = "Gallery chrome")
    LocalActivity.current?.window?.let { window ->
        val previewing = state.preview != null
        DisposableEffect(window, fullscreen, previewing, fastScrolling) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            val status = controller.isAppearanceLightStatusBars
            val navigation = controller.isAppearanceLightNavigationBars
            if (fullscreen || previewing) controller.isAppearanceLightStatusBars = !previewing && !fastScrolling
            controller.isAppearanceLightNavigationBars = !previewing
            onDispose {
                controller.isAppearanceLightStatusBars = status
                controller.isAppearanceLightNavigationBars = navigation
            }
        }
    }
    var albumsOpen by remember { mutableStateOf(false) }
    val height = remember { Animatable(if (fullscreen) 1f else 0f) }
    LaunchedEffect(fullscreen) { height.animateTo(if (fullscreen) 1f else 0.75f, tween(265)) }
    val grid = rememberLazyGridState()
    val album = state.albums[state.bucket] ?: state.all
    val filter = state.filter
    val live = remember(album, filter) { mutableStateListOf<GalleryMedia>() }
    var scanning by remember(album, filter) { mutableStateOf(filter == GalleryFilter.Live) }
    val items =
        remember(album, filter) {
            when (filter) {
                GalleryFilter.All -> album
                GalleryFilter.Live -> live
                else -> album.filter(filter::matches)
            }
        }
    LaunchedEffect(album, filter) {
        if (filter == GalleryFilter.Live) {
            for (media in album) {
                if (!media.isVideo && state.inspect(media)?.isLive == true) live.add(media)
            }
            scanning = false
        }
    }

    fun open(item: GalleryMedia) {
        scope.launch {
            state.preview = state.inspect(item)
        }
    }

    fun close() {
        if (albumsOpen) albumsOpen = false else onDismiss()
    }
    BackHandler(enabled = state.preview == null, onBack = ::close)
    HingeSafePane(Modifier.fillMaxSize().testTag("gallery_picker")) {
        if (height.value < 1f) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(1f - height.value)
                    .background(Color.Black.copy(alpha = (height.value * 0.69f).coerceAtMost(0.52f)))
                    .clickable(interactionSource = null, indication = null, onClick = ::close),
            )
        }
        val radius = if (height.value < 1f) 12.dp else 0.dp
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(height.value)
                .then(if (state.preview != null) Modifier.clearAndSetSemantics { } else Modifier)
                .clip(RoundedCornerShape(topStart = radius, topEnd = radius))
                .background(Color.White)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            val topInset = if (fullscreen) WindowInsets.safeDrawing.only(WindowInsetsSides.Top) else WindowInsets(0, 0, 0, 0)
            Box(Modifier.collapseGalleryBar(collapse).windowInsetsPadding(topInset)) {
                GalleryHeader(
                    state.albums[state.bucket]?.firstOrNull()?.bucketName ?: "最近项目",
                    albumsOpen,
                    fullscreen,
                    onClose = ::close,
                    onAlbums = { if (state.all.isNotEmpty()) albumsOpen = !albumsOpen },
                    onExpand = { fullscreen = true },
                )
            }
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.collapseGalleryBar(collapse)) {
                        GalleryFilters(options.allowVideos, filter) {
                            state.filter = it
                            grid.requestScrollToItem(0)
                        }
                        if (state.access == GalleryAccess.Partial) {
                            Text(
                                "仅显示已授权项目 · 选择更多",
                                Modifier.testTag("gallery_permission").clickable(onClick = request).padding(12.dp),
                                color = Color(0xFF087D42),
                            )
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        when {
                            state.access == GalleryAccess.Denied -> {
                                GalleryPermission(request)
                            }

                            state.error != null -> {
                                Text(
                                    "${state.error} · 重试",
                                    Modifier.testTag("gallery_retry").clickable { refresh++ }.padding(16.dp),
                                    color = Color.DarkGray,
                                )
                            }

                            items.isNotEmpty() -> {
                                GalleryGrid(state, items, grid, ::open)
                                if (!albumsOpen && state.preview == null) {
                                    GalleryFastScroll(state, grid, items, collapse, topInset)
                                }
                            }

                            state.loading || scanning -> {
                                CircularProgressIndicator(color = GalleryGreen)
                            }

                            else -> {
                                Text("暂无媒体", color = Color.Gray)
                            }
                        }
                    }
                    Box(Modifier.collapseGalleryBar(collapse, bottom = true)) {
                        GalleryActions(
                            state.actions,
                            state.selected.size,
                            state.original,
                            onOriginal = { state.original = it },
                            onConfirm = { scope.launch { state.confirm(null, onConfirm) } },
                            onAction = { state.selectedMedia.firstOrNull()?.let(::open) },
                        )
                    }
                }
                if (albumsOpen && state.all.isNotEmpty()) {
                    GalleryAlbums(
                        state.all,
                        state.albums,
                        state.bucket,
                        onSelect = {
                            state.bucket = it
                            grid.requestScrollToItem(0)
                            albumsOpen = false
                        },
                        onDismiss = { albumsOpen = false },
                    )
                }
            }
        }
        state.preview?.let { initial ->
            GalleryDetail(state, initial, items, grid, onConfirm, onRecognize)
        }
        state.editing?.let { media ->
            if (editor != null) GalleryEdit(state, media, editor)
        }
        if (state.busy) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable { }, Alignment.Center) {
                CircularProgressIndicator(color = GalleryGreen)
            }
            BackHandler { }
        }
        state.message?.let { message ->
            LaunchedEffect(message) {
                delay(2600)
                state.message = null
            }
            Text(
                message,
                Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
                    .background(Color(0xDE202020), RoundedCornerShape(8.dp))
                    .padding(14.dp),
                color = Color.White,
            )
        }
    }
}

@Composable
private fun GalleryPermission(request: () -> Unit) {
    val context = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("允许访问照片后可浏览相册", color = Color.DarkGray, fontSize = 16.sp)
        Text(
            "允许访问",
            Modifier
                .testTag("gallery_permission")
                .background(GalleryGreen, RoundedCornerShape(6.dp))
                .clickable(onClick = request)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            color = Color.White,
        )
        Text(
            "前往设置",
            Modifier
                .testTag("gallery_settings")
                .clickable {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }.padding(12.dp),
            color = Color.DarkGray,
        )
    }
}
