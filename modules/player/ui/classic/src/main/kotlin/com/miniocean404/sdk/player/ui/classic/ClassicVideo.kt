package com.miniocean404.sdk.player.ui.classic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miniocean404.sdk.player.api.PlayerController
import com.miniocean404.sdk.player.ui.common.PlayerCanvas
import com.miniocean404.sdk.player.ui.common.PlayerEngineMenu
import kotlinx.coroutines.delay

internal val Accent = Color(0xFF00BEBE)

@Composable
internal fun ClassicVideo(
    controller: PlayerController,
    title: String,
    fullscreen: Boolean,
    onFullscreen: () -> Unit,
    onBack: (() -> Unit)?,
    onPortrait: (() -> Unit)?,
    modifier: Modifier,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    var visible by remember(controller, fullscreen) { mutableStateOf(true) }
    var menuOpen by remember(controller) { mutableStateOf(false) }
    var seeking by remember(controller, state.engine) { mutableStateOf(false) }
    LaunchedEffect(state.ended, state.error) {
        if (state.ended || state.error != null) visible = true
    }
    LaunchedEffect(visible, state.isPlaying, menuOpen, seeking, fullscreen) {
        if (visible && state.isPlaying && !menuOpen && !seeking) {
            delay(3500)
            visible = false
        }
    }
    Box(modifier.clipToBounds().background(Color.Black), contentAlignment = Alignment.Center) {
        PlayerCanvas(controller, Modifier.fillMaxSize())
        when {
            state.error != null -> Text(stringResource(R.string.sdk_player_classic_error), color = Color.White)
            state.isBuffering -> CircularProgressIndicator(color = Accent)
        }
        Box(
            Modifier
                .fillMaxSize()
                .testTag("classicVideo")
                .clickable(onClickLabel = stringResource(R.string.sdk_player_classic_controls)) { visible = !visible },
        )
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            ControlBar(visible, true, Modifier.align(Alignment.TopCenter)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("classicBack")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.sdk_player_classic_back), tint = Color.White)
                        }
                    }
                    Text(
                        title,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    PlayerEngineMenu(controller, state, onExpandedChange = { menuOpen = it })
                    if (onPortrait != null) {
                        IconButton(onClick = onPortrait, modifier = Modifier.testTag("classicPortrait")) {
                            Icon(
                                Icons.Rounded.StayCurrentPortrait,
                                stringResource(R.string.sdk_player_classic_portrait),
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
            ControlBar(visible, false, Modifier.align(Alignment.BottomCenter)) {
                Transport(controller, state, fullscreen, onFullscreen) { seeking = it }
            }
        }
    }
}

@Composable
private fun ControlBar(
    visible: Boolean,
    top: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val offset: (Int) -> Int = { if (top) -it else it }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(tween(120), offset) + fadeIn(tween(120)),
        exit = slideOutVertically(tween(120), offset) + fadeOut(tween(120)),
    ) {
        val shade = Color.Black.copy(alpha = 0.72f)
        val colors = if (top) listOf(shade, Color.Transparent) else listOf(Color.Transparent, shade)
        Box(Modifier.background(Brush.verticalGradient(colors))) { content() }
    }
}
