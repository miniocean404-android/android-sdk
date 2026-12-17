package com.miniocean404.sdk.player.ui.portrait

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.miniocean404.sdk.player.api.PlayerController
import com.miniocean404.sdk.player.api.PlayerState
import kotlinx.coroutines.launch

@Composable
internal fun PortraitSheet(
    sheet: Sheet,
    modifier: Modifier,
    title: String,
    description: String,
    coverUrl: String?,
    episodes: List<String>,
    currentIndex: Int,
    social: PortraitSocial?,
    comments: PortraitComments?,
    shareActions: List<PortraitShareAction>,
    controller: PlayerController,
    state: PlayerState,
    onEpisode: (Int) -> Unit,
    onClassic: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onSheet: (Sheet) -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
) {
    BoxWithConstraints(
        modifier
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(Color.White)
            .testTag("portrait.sheet"),
    ) {
        val compact = maxHeight < 320.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            Row(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    var dy = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dy = 0f },
                        onDragEnd = {
                            if (dy > 30.dp.toPx()) onClose()
                            if (dy < -30.dp.toPx()) onExpand()
                        },
                    ) { change, amount ->
                        change.consume()
                        dy += amount
                    }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClose, Modifier.testTag("portrait.sheet.close")) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "收起", tint = Color.Black)
                }
                if (!compact && !coverUrl.isNullOrBlank() && (sheet == Sheet.Episodes || sheet == Sheet.Details)) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .padding(
                                    end = 12.dp,
                                    top = 8.dp,
                                    bottom = 8.dp,
                                ).size(44.dp, 60.dp)
                                .clip(RoundedCornerShape(6.dp)),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        when (sheet) {
                            Sheet.Speed -> "播放倍速"
                            Sheet.More -> "更多"
                            Sheet.Share -> "分享至"
                            Sheet.Comments -> "${comments?.items?.size ?: 0} 条评论"
                            else -> title
                        },
                        color = Color.Black,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!compact && (sheet == Sheet.Episodes || sheet == Sheet.Details)) {
                        Text("全${episodes.size}集", color = Color.Gray, fontSize = 13.sp)
                    }
                }
            }
            when (sheet) {
                Sheet.Comments -> {
                    if (comments != null) CommentList(comments, currentIndex)
                }

                Sheet.Share -> {
                    ShareOptions(shareActions, onShare, onClose)
                }

                Sheet.Speed, Sheet.More -> {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (sheet == Sheet.More) {
                            if (onClassic != null) Option("经典播放器", "classic", onClick = onClassic)
                            Option("播放倍速 · ${state.speed}x", "more.speed") { onSheet(Sheet.Speed) }
                            if (controller.engines.size > 1) {
                                controller.engines.forEach { engine ->
                                    Option("播放内核 · ${engine.id}", "engine.${engine.id}", state.engine == engine) {
                                        if (engine != state.engine) controller.switchEngine(engine)
                                        onClose()
                                    }
                                }
                            }
                            if (onShare != null || shareActions.isNotEmpty()) {
                                Option("分享", "more.share") { onSheet(Sheet.Share) }
                            }
                            if (comments != null) {
                                Option("评论", "more.comments") { onSheet(Sheet.Comments) }
                            } else {
                                social?.onComments?.let { Option("评论", "more.comments", onClick = it) }
                            }
                        } else {
                            for (speed in listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f)) {
                                Option("${speed}x", "speed.$speed", state.speed == speed) {
                                    controller.setSpeed(speed)
                                    onClose()
                                }
                            }
                        }
                    }
                }

                Sheet.Details, Sheet.Episodes -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        for (page in listOf(Sheet.Details, Sheet.Episodes)) {
                            Text(
                                if (page == Sheet.Details) "简介" else "选集",
                                Modifier.testTag("portrait.tab.$page").clickable { onSheet(page) }.padding(10.dp),
                                color = if (sheet == page) Color.Black else Color.Gray,
                                fontWeight = if (sheet == page) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        if (sheet == Sheet.Details) {
                            Text(
                                description.ifBlank { title },
                                Modifier.verticalScroll(rememberScrollState()).padding(8.dp),
                                color = Color(0xFF333333),
                            )
                        } else {
                            EpisodeGrid(episodes, currentIndex, onEpisode, onExpand)
                        }
                    }
                    if (social != null && !compact) {
                        Box(
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(vertical = 6.dp)
                                .widthIn(min = 168.dp)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Tangerine)
                                .testTag("portrait.sheet.favorite")
                                .clickable { social.onFavorite(!social.favorite) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (social.favorite) "★ 已收藏" else "☆ 收藏", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Option(
    label: String,
    tag: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        label,
        Modifier
            .fillMaxWidth()
            .testTag("portrait.$tag")
            .clickable(onClick = onClick)
            .padding(14.dp),
        color = if (active) Tangerine else Color.Black,
    )
}

private const val GROUP_SIZE = 30

internal fun episodeGroupLabel(
    group: Int,
    count: Int,
): String {
    val start = group * GROUP_SIZE
    return "${start + 1}-${minOf(start + GROUP_SIZE, count)}"
}

@Composable
private fun EpisodeGrid(
    episodes: List<String>,
    currentIndex: Int,
    onEpisode: (Int) -> Unit,
    onExpand: () -> Unit,
) {
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = currentIndex.coerceAtLeast(0))
    val groups = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val active by remember(grid) {
        derivedStateOf {
            if (grid.canScrollBackward && !grid.canScrollForward) {
                (grid.layoutInfo.totalItemsCount - 1) / GROUP_SIZE
            } else {
                grid.firstVisibleItemIndex / GROUP_SIZE
            }
        }
    }
    LaunchedEffect(active, episodes.size) { if (episodes.size > GROUP_SIZE) groups.scrollToItem(active) }
    Column {
        if (episodes.size > GROUP_SIZE) {
            LazyRow(state = groups, modifier = Modifier.fillMaxWidth()) {
                items((episodes.size + GROUP_SIZE - 1) / GROUP_SIZE) { group ->
                    Text(
                        episodeGroupLabel(group, episodes.size),
                        Modifier
                            .testTag("portrait.group.$group")
                            .clickable {
                                onExpand()
                                scope.launch { grid.scrollToItem(group * GROUP_SIZE) }
                            }.padding(14.dp, 10.dp),
                        color = if (group == active) Color.Black else Color.Gray,
                        fontSize = 14.sp,
                    )
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(48.dp),
            state = grid,
            modifier = Modifier.fillMaxSize().testTag("portrait.grid"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(episodes.size) { index ->
                val current = index == currentIndex
                Box(
                    Modifier
                        .height(50.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (current) Color(0xFFFFF1E5) else Color(0xFFF7F7F7))
                        .testTag("portrait.episode.$index")
                        .semantics {
                            contentDescription = episodes[index].ifBlank { "第${index + 1}集" }
                            selected = current
                        }.clickable { onEpisode(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text((index + 1).toString(), color = if (current) Tangerine else Color.Black, fontSize = 14.sp)
                    if (current) {
                        Icon(Icons.Rounded.Equalizer, null, Modifier.align(Alignment.TopEnd).size(16.dp), Tangerine)
                    }
                }
            }
        }
    }
}
