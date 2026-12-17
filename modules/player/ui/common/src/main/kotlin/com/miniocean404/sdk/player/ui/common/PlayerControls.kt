package com.miniocean404.sdk.player.ui.common

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import com.miniocean404.sdk.player.api.PlayerController
import com.miniocean404.sdk.player.api.PlayerState

@Composable
public fun PlayerCanvas(
    controller: PlayerController,
    modifier: Modifier = Modifier,
) {
    key(controller) {
        AndroidView(factory = controller::createVideoView, modifier = modifier)
    }
}

public fun playerTime(positionMs: Long): String = DateUtils.formatElapsedTime(positionMs.coerceAtLeast(0) / 1000)

public fun PlayerController.togglePlayback() {
    val current = state.value
    if (current.playWhenReady && !current.ended && current.error == null) {
        pause()
    } else {
        play()
    }
}

@Composable
public fun PlayerEngineMenu(
    controller: PlayerController,
    state: PlayerState,
    modifier: Modifier = Modifier,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    if (controller.engines.size < 2) return
    var expanded by remember(controller) { mutableStateOf(false) }
    fun setOpen(open: Boolean) {
        expanded = open
        onExpandedChange(open)
    }
    Box(modifier) {
        TextButton(onClick = { setOpen(true) }, modifier = Modifier.testTag("playerEngineMenu")) {
            Text(state.engine.id, color = Color.White, maxLines = 1)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { setOpen(false) }) {
            controller.engines.forEach { engine ->
                DropdownMenuItem(
                    text = { Text(engine.id) },
                    onClick = {
                        setOpen(false)
                        if (engine != state.engine) controller.switchEngine(engine)
                    },
                    modifier = Modifier.testTag("playerEngine_${engine.id}"),
                )
            }
        }
    }
}
