package com.miniocean404.sdk.player.ui

import android.app.Activity
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal fun Activity.playerWindowBrightness(): Float {
    val override = window.attributes.screenBrightness
    if (override >= 0f) return override
    return Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
}

internal fun Activity.setPlayerWindowBrightness(value: Float) {
    window.attributes = window.attributes.apply { screenBrightness = value.coerceIn(0f, 1f) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerWindowBrightnessRow() {
    val activity = LocalContext.current.findActivityOrNull() ?: return
    var brightness by remember(activity) { mutableFloatStateOf(activity.playerWindowBrightness()) }
    val slider = remember(activity) { SliderState(value = brightness, steps = 0, trackRange = 0f..1f) }
    slider.value = brightness
    val label = stringResource(R.string.sdk_player_ui_player_more_brightness)
    val colors = SliderDefaults.colors(activeTrackColor = Color.White, inactiveTrackColor = PlayerPanelTileColor)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 23.dp)
            .padding(bottom = 24.dp)
            .height(52.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.sdk_player_ui_player_ic_brightness_dim), null, Modifier.size(26.dp), tint = Color.White)
        Slider(
            state = slider,
            onValueChange = {
                activity.setPlayerWindowBrightness(it)
                brightness = activity.playerWindowBrightness()
            },
            onValueChangeFinished = null,
            modifier = Modifier.weight(1f).testTag("playerMore_brightness").semantics { contentDescription = label },
            colors = colors,
            thumb = {
                Canvas(Modifier.size(width = 8.dp, height = 48.dp)) {
                    drawCircle(Color.White, radius = size.width / 2)
                }
            },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    modifier = Modifier.height(3.dp),
                    colors = colors,
                    drawStopIndicator = null,
                    drawTick = { _, _ -> },
                    thumbTrackGapSize = 0.dp,
                    trackInsideCornerSize = 0.dp,
                )
            },
        )
        Icon(painterResource(R.drawable.sdk_player_ui_player_ic_brightness), null, Modifier.size(26.dp), tint = Color.White)
    }
}
