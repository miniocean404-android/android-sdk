package com.miniocean404.sdk.player.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.ui.panel.LocalPlayerPanelDismiss
import com.miniocean404.sdk.player.ui.panel.PlayerPanel
import com.miniocean404.sdk.player.ui.state.PlayerMediaActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun ScreenshotSharePanel(
    capture: PlayerCapturedFrame,
    media: PlayerMediaActions,
    bottomSheet: Boolean,
    close: () -> Unit,
) {
    var comments by remember(capture) { mutableStateOf(true) }
    var info by remember(capture) { mutableStateOf(true) }
    val bitmap by key(capture, comments, info) {
        produceState<Bitmap?>(null) {
            value = withContext(Dispatchers.Default) { capture.render(comments, info) }
        }
    }
    val options: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ImageOption(R.string.sdk_player_ui_player_share_danmu, "playerShareDanmu", comments) { comments = it }
            ImageOption(R.string.sdk_player_ui_player_share_info, "playerShareFilmInfo", info) { info = it }
        }
    }
    if (bottomSheet) {
        PlayerPanel(
            onDismissRequest = close,
            modifier = Modifier.testTag("playerScreenshotShare"),
            containerColor = Color(0xFF171717),
            slideFromEnd = false,
            title = null,
            isScrollable = true,
            headerContent = {
                val dismiss = LocalPlayerPanelDismiss.current
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ScreenshotModes(dismiss, Modifier.weight(1f), 16.dp)
                    ScreenshotClose(dismiss)
                }
            },
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                bitmap?.let { ScreenshotPreview(it, capture.pixels.width, Modifier.fillMaxWidth()) }
                PlayerImageTargets(bitmap, media, horizontal = true)
                options()
            }
        }
        return
    }

    PlayerImageShareDialog(close) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).testTag("playerScreenshotShare")) {
            if (maxWidth > maxHeight && maxWidth >= 480.dp) {
                Row(Modifier.fillMaxSize().padding(horizontal = 36.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(.735f).fillMaxHeight()) {
                        ScreenshotModes(close, Modifier.fillMaxWidth(), 52.dp)
                        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            bitmap?.let { image ->
                                val ratio = image.width.toFloat() / image.height
                                val width = minOf(maxWidth, (maxHeight - 48.dp - 16.dp).coerceAtLeast(1.dp) * ratio + 16.dp)
                                Column(Modifier.width(width), horizontalAlignment = Alignment.End) {
                                    ScreenshotPreview(image, capture.pixels.width, Modifier.fillMaxWidth())
                                    options()
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(.265f).fillMaxHeight()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.sdk_player_ui_player_share_screenshot_to),
                                Modifier.weight(1f),
                                color = Color.Gray,
                                fontSize = 12.sp,
                            )
                            ScreenshotClose(close)
                        }
                        Spacer(Modifier.height(12.dp))
                        PlayerImageTargets(bitmap, media, horizontal = false)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScreenshotModes(close, Modifier.weight(1f), 16.dp)
                        ScreenshotClose(close)
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        bitmap?.let { image ->
                            val width =
                                minOf(maxWidth, (maxHeight - 16.dp).coerceAtLeast(1.dp) * (image.width.toFloat() / image.height) + 16.dp)
                            ScreenshotPreview(image, capture.pixels.width, Modifier.width(width))
                        }
                    }
                    PlayerImageTargets(bitmap, media, horizontal = true)
                    Box(Modifier.align(Alignment.CenterHorizontally)) { options() }
                }
            }
        }
    }
}

@Composable
private fun ScreenshotModes(
    close: () -> Unit,
    modifier: Modifier,
    spacing: Dp,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).testTag("playerScreenshotClose").clickable(onClick = close), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.sdk_player_ui_player_ref_back),
                stringResource(R.string.sdk_player_ui_common_back),
                Modifier.size(19.dp),
                tint = Color.White,
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(spacing)) {
            listOf(
                R.string.sdk_player_ui_player_capture_video,
                R.string.sdk_player_ui_player_capture_frame,
                R.string.sdk_player_ui_player_capture_gif,
                R.string.sdk_player_ui_player_capture_stitch,
            ).forEach { label ->
                val current = label == R.string.sdk_player_ui_player_capture_frame
                Text(
                    stringResource(label),
                    Modifier.semantics { selected = current },
                    color = if (current) Color.White else Color.Gray,
                    fontSize = 15.sp,
                )
            }
        }
    }
}

@Composable
private fun ScreenshotClose(close: () -> Unit) {
    Box(Modifier.size(48.dp).clickable(onClick = close), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(R.drawable.sdk_player_ui_player_ic_close),
            stringResource(R.string.sdk_player_ui_player_panel_close),
            Modifier.size(16.dp),
            tint = Color.White,
        )
    }
}

/** 白边与圆角仅装饰预览，两段像素均取自当前开关实际导出的同一张图。 */
@Composable
private fun ScreenshotPreview(
    bitmap: Bitmap,
    frameWidth: Int,
    modifier: Modifier,
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    BoxWithConstraints(modifier.testTag("playerSharePreview")) {
        val imageWidth = (maxWidth - 16.dp).coerceAtLeast(1.dp)
        val height = imageWidth * (bitmap.height.toFloat() / bitmap.width)
        val videoWidth = imageWidth * (frameWidth.toFloat() / bitmap.width)
        Row(Modifier.fillMaxWidth().height(height + 16.dp)) {
            val paper = RoundedCornerShape(12.dp)
            Canvas(
                Modifier
                    .width(videoWidth + 16.dp)
                    .fillMaxHeight()
                    .background(Color.White, paper)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp)),
            ) {
                drawImage(
                    image,
                    srcSize = IntSize(frameWidth, bitmap.height),
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                )
            }
            if (bitmap.width > frameWidth) {
                Canvas(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(paper)
                        .background(Color.White)
                        .padding(vertical = 8.dp),
                ) {
                    drawImage(
                        image,
                        srcOffset = IntOffset(frameWidth, 0),
                        srcSize = IntSize(bitmap.width - frameWidth, bitmap.height),
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageOption(
    label: Int,
    tag: String,
    checked: Boolean,
    change: (Boolean) -> Unit,
) {
    Row(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag(tag).toggleable(checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(label), color = Color.White, fontSize = 13.sp)
        Box(
            Modifier
                .size(27.dp, 16.dp)
                .testTag("${tag}Track")
                .background(if (checked) Color(0xFF00BEBE) else Color.DarkGray, CircleShape)
                .padding(2.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Spacer(Modifier.size(12.dp).background(Color.White, CircleShape))
        }
    }
}
