package com.miniocean404.sdk.player.ui.portrait

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.adaptive.WindowHeightClass
import com.miniocean404.sdk.adaptive.WindowWidthClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.player.api.PlayerController
import com.miniocean404.sdk.player.ui.common.PlayerCanvas

public data class PortraitSocial(
    val favorite: Boolean,
    val liked: Boolean,
    val onFavorite: (Boolean) -> Unit,
    val onLike: (Boolean) -> Unit,
    val onComments: (() -> Unit)? = null,
    val hotComment: String = "",
    val favorites: String = "收藏",
    val likes: String = "点赞",
    val comments: String = "评论",
    val onDanmaku: (() -> Unit)? = null,
)

internal enum class Sheet { Episodes, Details, Speed, More, Comments, Share }

/**
 * 宿主管理播放会话、剧集下标（从 0 开始）与社交操作。
 * [previewUri] 支持 content 和 file。若提供 [previewFrame]，优先在 IO 线程以毫秒位置请求宿主缩略图。
 */
@Composable
public fun PortraitPlayer(
    controller: PlayerController,
    title: String,
    episodes: List<String>,
    currentIndex: Int,
    onEpisode: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onClassic: (() -> Unit)? = null,
    description: String = "",
    coverUrl: String? = null,
    onShare: (() -> Unit)? = null,
    social: PortraitSocial? = null,
    previewUri: Uri? = null,
    previewFrame: (suspend (Long) -> Bitmap?)? = null,
    comments: PortraitComments? = null,
    shareActions: List<PortraitShareAction> = emptyList(),
) {
    var sheet by rememberSaveable(title) { mutableStateOf<Sheet?>(null) }
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    var clean by rememberSaveable { mutableStateOf(false) }
    val state by controller.state.collectAsStateWithLifecycle()
    val close: () -> Unit = {
        sheet = null
        expanded = false
    }
    val canShare = onShare != null || shareActions.isNotEmpty()
    LaunchedEffect(sheet, canShare, comments != null) {
        if ((sheet == Sheet.Share && !canShare) || (sheet == Sheet.Comments && comments == null)) close()
    }
    BackHandler(sheet != null || clean) {
        if (sheet != null) close() else clean = false
    }
    HingeSafePane(modifier.fillMaxSize().background(Color.Black).testTag("portrait.player")) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        ) {
            val window = classifyWindowSize(maxWidth, maxHeight)
            val short = window.heightClass == WindowHeightClass.Compact
            val level by animateFloatAsState(
                when {
                    sheet == null -> 0f
                    expanded || short -> 1f
                    sheet == Sheet.Share -> 0.32f
                    sheet == Sheet.Comments -> 0.60f
                    sheet == Sheet.Speed -> 0.35f
                    else -> 0.57f
                },
                label = "episodeSheet",
            )
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    PlayerCanvas(controller, Modifier.fillMaxSize())
                    if (sheet == null) {
                        PortraitOverlay(
                            controller,
                            state,
                            title,
                            episodes,
                            currentIndex,
                            onEpisode,
                            onBack,
                            if (canShare) ({ sheet = Sheet.Share }) else null,
                            comments,
                            social,
                            previewUri,
                            previewFrame,
                            short,
                            clean,
                            { sheet = it },
                        )
                    } else {
                        Box(Modifier.fillMaxSize().clickable(onClickLabel = "收起", onClick = close))
                    }
                }
                if (sheet == null) {
                    EpisodeBar(episodes.size, clean, onClean = { clean = !clean }, onOpen = { sheet = Sheet.Episodes })
                } else {
                    val width = if (window.widthClass == WindowWidthClass.Expanded) 720.dp else window.width
                    PortraitSheet(
                        sheet = checkNotNull(sheet),
                        modifier =
                            Modifier
                                .widthIn(max = width)
                                .fillMaxWidth()
                                .height(window.height * level)
                                .then(if (expanded || short) Modifier.statusBarsPadding() else Modifier),
                        title = title,
                        description = description,
                        coverUrl = coverUrl,
                        episodes = episodes,
                        currentIndex = currentIndex,
                        social = social,
                        comments = comments,
                        shareActions = shareActions,
                        controller = controller,
                        state = state,
                        onEpisode = {
                            close()
                            onEpisode(it)
                        },
                        onClassic =
                            onClassic?.let { switch ->
                                {
                                    close()
                                    switch()
                                }
                            },
                        onShare = onShare,
                        onSheet = { sheet = it },
                        onExpand = { expanded = true },
                        onClose = close,
                    )
                }
            }
        }
    }
}
