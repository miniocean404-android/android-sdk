package com.miniocean404.sdk.player.ui.classic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.api.PlayerController
import com.miniocean404.sdk.player.api.PlayerState
import com.miniocean404.sdk.player.ui.common.playerTime
import com.miniocean404.sdk.player.ui.common.togglePlayback

@Composable
internal fun Transport(
    controller: PlayerController,
    state: PlayerState,
    fullscreen: Boolean,
    onFullscreen: () -> Unit,
    onSeeking: (Boolean) -> Unit,
) {
    val duration = state.durationMs
    var preview by remember(controller, state.engine) { mutableStateOf<Long?>(null) }
    val position = preview ?: state.positionMs
    val current = playerTime(position)
    val total = playerTime(duration)
    val playing = state.playWhenReady && !state.ended && state.error == null
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val timeWidth = with(LocalDensity.current) { (9 * (current.length + total.length)).sp.toDp() }
        val stacked = maxWidth < 180.dp + timeWidth
        Column {
            if (stacked) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Time(current)
                    Time(total)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = controller::togglePlayback, modifier = Modifier.testTag("classicPlayPause")) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        stringResource(if (playing) R.string.sdk_player_classic_pause else R.string.sdk_player_classic_play),
                        tint = Color.White,
                    )
                }
                if (!stacked) Time(current)
                Slider(
                    value = position.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()),
                    valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                    enabled = duration > 0,
                    onValueChange = {
                        preview = it.toLong()
                        onSeeking(true)
                    },
                    onValueChangeFinished = {
                        preview?.let(controller::seekTo)
                        preview = null
                        onSeeking(false)
                    },
                    colors =
                        SliderDefaults.colors(
                            thumbColor = Accent,
                            activeTrackColor = Accent,
                            inactiveTrackColor = Color.White.copy(0.4f),
                        ),
                    modifier = Modifier.weight(1f).testTag("classicSeek"),
                )
                if (!stacked) Time(total)
                IconButton(onClick = onFullscreen, modifier = Modifier.testTag("classicFullscreen")) {
                    Icon(
                        if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        stringResource(if (fullscreen) R.string.sdk_player_classic_collapse else R.string.sdk_player_classic_expand),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun Time(value: String) {
    Text(value, color = Color.White, fontSize = 13.sp, maxLines = 1)
}
