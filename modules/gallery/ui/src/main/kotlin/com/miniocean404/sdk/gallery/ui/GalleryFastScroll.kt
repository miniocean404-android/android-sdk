package com.miniocean404.sdk.gallery.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollIndicatorState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.adaptive.WindowHeightClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.gallery.GalleryMedia
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal fun Modifier.collapseGalleryBar(
    collapse: State<Float>,
    bottom: Boolean = false,
): Modifier =
    clipToBounds().layout { measurable, constraints ->
        val bar = measurable.measure(constraints)
        val hidden = (bar.height * collapse.value).roundToInt()
        layout(bar.width, bar.height - hidden) {
            if (hidden < bar.height) bar.place(0, if (bottom) 0 else -hidden)
        }
    }

private fun ScrollIndicatorState.progress(): Float =
    (scrollOffset.toFloat() / (contentSize - viewportSize).coerceAtLeast(1)).coerceIn(0f, 1f)

private fun LazyGridState.seek(
    progress: Float,
    viewportHeight: Int = layoutInfo.viewportSize.height,
) {
    val indicator = scrollIndicatorState ?: return
    val info = layoutInfo
    val first = info.visibleItemsInfo.firstOrNull() ?: return
    val stride = first.size.height + info.mainAxisItemSpacing
    val distance = (indicator.contentSize - viewportHeight).coerceAtLeast(0)
    val offset = (distance * progress).roundToInt()
    requestScrollToItem(offset / stride * info.maxSpan, offset % stride)
}

@Composable
internal fun GalleryFastScroll(
    state: GalleryPickerState,
    grid: LazyGridState,
    items: List<GalleryMedia>,
    collapse: State<Float>,
    topInset: WindowInsets,
) {
    val indicator = grid.scrollIndicatorState ?: return
    val animating by remember { derivedStateOf { collapse.value > 0f } }
    val active = state.fastScrolling || animating
    val scrolling = grid.isScrollInProgress || active
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(scrolling) {
        if (!scrolling) delay(1200)
        visible = scrolling
    }
    val opacity by animateFloatAsState(if (visible) 1f else 0f, tween(150), label = "Gallery scroll thumb")
    val scrollable = grid.canScrollForward || grid.canScrollBackward
    if (!active && (!scrollable || opacity == 0f)) return

    var progress by remember { mutableStateOf<Float?>(null) }
    var trackTop by remember { mutableFloatStateOf(0f) }
    var track by remember { mutableStateOf(IntSize.Zero) }
    val compact =
        with(LocalDensity.current) {
            classifyWindowSize(track.width.toDp(), track.height.toDp()).heightClass == WindowHeightClass.Compact
        }
    val thumbHeight = if (compact) 48.dp else 56.dp
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                // 还原的最后一帧动画值已归零，仍须按恢复后的网格高度定位，避免底栏挡住末行。
                progress?.let { grid.seek(it, size.height) }
                if (!active) {
                    track = size
                    progress = null
                }
            },
    ) {
        if (animating) {
            val date by remember(grid, items) {
                derivedStateOf { galleryScrollDate(items.getOrNull(grid.firstVisibleItemIndex)?.dateAddedSeconds ?: 0L) }
            }
            Text(
                date,
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = collapse.value }
                    .background(Brush.verticalGradient(listOf(Color(0xBB000000), Color(0x87000000), Color.Transparent)))
                    .windowInsetsPadding(topInset)
                    .padding(top = 6.dp, bottom = if (compact) 32.dp else 68.dp)
                    .testTag("gallery_scroll_date"),
                color = Color.White,
                fontSize = 22.sp,
                lineHeight = 30.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .layout { measurable, constraints ->
                    val thumb = measurable.measure(constraints)
                    layout(thumb.width, thumb.height) {
                        // 放置时读取本帧位置，避免工具栏移动时胶囊落后一帧。
                        val fraction = progress
                        val y =
                            if (fraction != null) {
                                val top = coordinates?.positionInRoot()?.y ?: trackTop
                                trackTop - top + fraction * (track.height - thumb.height)
                            } else {
                                indicator.progress() * (indicator.viewportSize - thumb.height)
                            }
                        thumb.place(0, y.roundToInt())
                    }
                }.size(48.dp, thumbHeight)
                .graphicsLayer { alpha = opacity }
                .testTag("gallery_fast_scroll")
                .semantics {
                    contentDescription = "快速滚动相册"
                    progressBarRangeInfo = ProgressBarRangeInfo(indicator.progress(), 0f..1f)
                    setProgress {
                        grid.seek(it.coerceIn(0f, 1f))
                        true
                    }
                }.systemGestureExclusion()
                .pointerInput(state, grid) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val range = (track.height - size.height).coerceAtLeast(1)
                        if (progress == null) trackTop = state.gridOrigin.y
                        var position = progress ?: indicator.progress()
                        progress = position
                        grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
                        state.fastScrolling = true
                        try {
                            drag(down.id) { change ->
                                position += change.positionChange().y / range
                                val fraction = position.coerceIn(0f, 1f)
                                progress = fraction
                                grid.seek(fraction)
                                change.consume()
                            }
                        } finally {
                            state.fastScrolling = false
                        }
                    }
                }.padding(end = 4.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            GalleryScrollThumb(collapse)
        }
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)

internal fun galleryScrollDate(seconds: Long): String =
    if (seconds > 0) dateFormat.format(Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault())) else "日期未知"

@Composable
private fun GalleryScrollThumb(collapse: State<Float>) {
    val expansion = collapse.value
    Box(
        Modifier
            .size((16 + 16 * expansion).dp, (32 + 24 * expansion).dp)
            .shadow(5.dp, CircleShape)
            .background(Color(0xFFF7F7F7), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.UnfoldMore, null, Modifier.size(8.dp), tint = Color(0xFF999999).copy(alpha = 1f - expansion))
    }
}
