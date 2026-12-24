package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlin.math.roundToInt

@Composable
internal fun PanelSettings() {
    val value = PanelWindowState.preference ?: return
    var percent by remember(value.defaultFraction) { mutableFloatStateOf(value.defaultFraction * 100f) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("默认半屏打开")
            Switch(value.half, { PanelWindowState.save(value.copy(half = it)) }, Modifier.testTag("debugkit.panel.defaultHalf"))
        }
        Text("默认半屏高度 ${percent.roundToInt()}%")
        Slider(
            value = percent,
            onValueChange = { percent = it },
            onValueChangeFinished = {
                PanelWindowState.clearDrag()
                PanelWindowState.save(value.changeDefault(percent.roundToInt() / 100f))
            },
            valueRange = 10f..100f,
            modifier = Modifier.testTag("debugkit.panel.defaultHeight"),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("按方向记忆高度")
            Switch(
                value.rememberHeight,
                {
                    PanelWindowState.clearDrag()
                    PanelWindowState.save(value.copy(rememberHeight = it))
                },
                Modifier.testTag("debugkit.panel.rememberHeight"),
            )
        }
    }
}
