package com.miniocean404.sdk.debugkit.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlin.math.roundToInt

@Composable
internal fun PanelSettings() {
    val value = PanelWindowState.preference ?: return
    var percent by remember(value.defaultFraction) { mutableFloatStateOf(value.defaultFraction * 100f) }
    DebugSection("面板高度") {
        DebugSwitchRow(
            label = "默认半屏打开",
            checked = value.half,
            onCheckedChange = { PanelWindowState.save(value.copy(half = it)) },
            tag = "debugkit.panel.defaultHalf",
        )
        DebugHint("默认半屏高度 ${percent.roundToInt()}%")
        DebugSlider(
            value = percent,
            onValueChange = { percent = it },
            onValueChangeFinished = {
                PanelWindowState.clearDrag()
                PanelWindowState.save(value.changeDefault(percent.roundToInt() / 100f))
            },
            valueRange = 10f..100f,
            modifier = Modifier.testTag("debugkit.panel.defaultHeight"),
        )
        DebugSwitchRow(
            label = "按方向记忆高度",
            checked = value.rememberHeight,
            onCheckedChange = {
                PanelWindowState.clearDrag()
                PanelWindowState.save(value.copy(rememberHeight = it))
            },
            tag = "debugkit.panel.rememberHeight",
        )
    }
}
