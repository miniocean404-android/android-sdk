package com.miniocean404.sdk.player.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.miniocean404.sdk.player.ui.state.PlayerMediaActions

@Composable
internal fun FilmSharePanel(
    film: PlayerImageShare.Film,
    media: PlayerMediaActions,
    wide: Boolean,
    close: () -> Unit,
) {
    var selectedUrl by remember(film) { mutableStateOf<String?>(null) }
    val sources = remember(film) { listOf(null) + film.artwork }
    val context = LocalContext.current
    val url = selectedUrl
    // 换图时清空上一张原图，确保预览、保存和发送始终指向同一选项。
    val artwork by key(url) {
        produceState<Result<Bitmap>?>(null) {
            if (url != null) {
                val request =
                    ImageRequest
                        .Builder(context)
                        .data(url)
                        .allowHardware(false)
                        .size(Size.ORIGINAL)
                        .build()
                value =
                    when (val result = SingletonImageLoader.get(context).execute(request)) {
                        is SuccessResult -> Result.success(result.image.toBitmap())
                        is ErrorResult -> Result.failure(result.throwable)
                    }
            }
        }
    }
    val bitmap = if (url == null) film.currentFrame else artwork?.getOrNull()
    val thumbnail: @Composable (Int, Modifier) -> Unit = { index, modifier ->
        FilmThumbnail(film.currentFrame, sources[index], index, selectedUrl == sources[index], modifier) {
            selectedUrl = sources[index]
        }
    }
    val targets: @Composable () -> Unit = {
        artwork?.exceptionOrNull()?.let {
            Text(
                stringResource(R.string.sdk_player_ui_player_share_image_failed, it.localizedMessage ?: it.toString()),
                color = Color.White,
            )
        }
        PlayerImageTargets(bitmap, media, horizontal = true)
    }
    if (!wide) {
        PlayerSettingsDrawer(R.string.sdk_player_ui_player_film_share_title, "playerSharePanel", false, close, null, null, null) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sources.indices.chunked(2).forEach { pair ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        pair.forEach { thumbnail(it, Modifier.size(114.dp, 66.dp)) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            targets()
            ShareVideoRow(media)
        }
        return
    }

    val title = stringResource(R.string.sdk_player_ui_player_film_share_title)
    PlayerImageShareDialog(close) {
        Row(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("playerSharePanel")
                .semantics { paneTitle = title }
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            Box(Modifier.weight(.65f).fillMaxHeight().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                if (bitmap != null) {
                    Image(
                        bitmap.asImageBitmap(),
                        stringResource(
                            if (url ==
                                null
                            ) {
                                R.string.sdk_player_ui_player_share_current_frame
                            } else {
                                R.string.sdk_player_ui_player_share_artwork
                            },
                        ),
                        Modifier
                            .aspectRatio(bitmap.width.toFloat() / bitmap.height)
                            .clip(RoundedCornerShape(12.dp))
                            .testTag("playerFilmPreview"),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
            Column(Modifier.weight(.35f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), color = Color.White, fontSize = 15.sp)
                    PlayerHitTarget(
                        Modifier.size(48.dp),
                        "playerPanelClose",
                        stringResource(R.string.sdk_player_ui_player_panel_close),
                        close,
                        null,
                    ) {
                        Box(Modifier.fillMaxSize().padding(top = 6.dp), contentAlignment = Alignment.CenterEnd) {
                            Icon(
                                painterResource(R.drawable.sdk_player_ui_player_ic_close),
                                null,
                                Modifier
                                    .size(24.dp)
                                    .background(Color(0xFF151515), CircleShape)
                                    .padding(5.dp),
                                tint = Color.White,
                            )
                        }
                    }
                }
                val poster = sources.indexOfFirst { it != null && it == film.posterUrl }
                val stills = sources.indices.filter { it != poster }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    if (poster > 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                stills.forEach { thumbnail(it, Modifier.fillMaxWidth().aspectRatio(1.63f)) }
                            }
                            thumbnail(poster, Modifier.weight(1f).aspectRatio(2f / 3f))
                        }
                    } else {
                        stills.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { thumbnail(it, Modifier.weight(1f).aspectRatio(16f / 9f)) }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
                ShareVideoRow(media)
                Column(
                    Modifier.fillMaxWidth().background(Color(0xFF292929)).padding(start = 8.dp, top = 12.dp, bottom = 12.dp),
                ) { targets() }
            }
        }
    }
}

@Composable
private fun ShareVideoRow(media: PlayerMediaActions) {
    PlayerDrawerRow(
        stringResource(R.string.sdk_player_ui_player_share_video_source),
        null,
        R.drawable.sdk_player_ui_player_ref_share,
        null,
        "playerShareVideo",
        media::shareVideo,
    )
}

@Composable
private fun FilmThumbnail(
    frame: Bitmap?,
    url: String?,
    index: Int,
    active: Boolean,
    modifier: Modifier,
    select: () -> Unit,
) {
    val label =
        stringResource(
            if (url ==
                null
            ) {
                R.string.sdk_player_ui_player_share_current_frame
            } else {
                R.string.sdk_player_ui_player_share_artwork
            },
        )
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier
            .clip(shape)
            .background(Color.DarkGray)
            .then(if (active) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .testTag("playerShareSource$index")
            .selectable(active, role = Role.RadioButton, onClick = select),
    ) {
        if (url == null) {
            frame?.let { Image(it.asImageBitmap(), label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            Text(
                label,
                Modifier.background(Color.White, RoundedCornerShape(bottomEnd = 6.dp)).padding(horizontal = 4.dp, vertical = 2.dp),
                color = Color.Black,
                fontSize = 11.sp,
            )
        } else {
            AsyncImage(url, label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
