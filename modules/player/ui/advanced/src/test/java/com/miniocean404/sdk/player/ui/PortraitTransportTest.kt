package com.miniocean404.sdk.player.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.player.ui.state.PlayerActions
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PortraitTransportTest {
    @get:Rule val compose = createComposeRule()
    private val ui =
        PlayerUiState().apply {
            updatePreviewMode(true)
            updateControlsVisible(true)
            updateDanmuOpen(true)
        }
    private var seekProgress = -1

    private fun render(
        width: Int,
        fontScale: Float,
    ) {
        // 只记录控件送往播放内核的事件，布局和触摸分发走实际 Compose 组件。
        val actions =
            Proxy.newProxyInstance(PlayerActions::class.java.classLoader, arrayOf(PlayerActions::class.java)) { self, method, args ->
                when (method.name) {
                    "equals" -> {
                        self === args[0]
                    }

                    "hashCode" -> {
                        System.identityHashCode(self)
                    }

                    "toString" -> {
                        "PortraitTransportTest"
                    }

                    "onSeekStarted" -> {
                        ui.updateDragging(true)
                        1L
                    }

                    "onSeekPreview" -> {
                        seekProgress = args[1] as Int
                        Unit
                    }

                    "onSeekFinished" -> {
                        ui.updateDragging(false)
                    }

                    "cycleDanmuMode" -> {
                        ui.updateDanmuOpen(false)
                    }

                    else -> {
                        error("未预期的播放器调用 ${method.name}")
                    }
                }
            } as PlayerActions
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                Box(Modifier.width(width.dp)) { PlayerBottomBar(ui, actions, false) }
            }
        }
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Test fun portraitKeepsTransportAndDanmuOnOneLineWithRoomForRotation() {
        ui.updatePosition(5_000)
        ui.updateDuration(30_000)
        render(412, 1f)
        val tags = listOf("playerTransportPlayPause", "playerCurrentTime", "playerSeekBar", "playerDuration", "playerToggleDanmu")
        val controls = tags.map(::bounds)
        controls.zipWithNext().forEach { (left, right) ->
            assertTrue("相邻控件不应重叠", left.right <= right.left)
            assertEquals(left.center.y, right.center.y, 1f)
        }
        val track = bounds("playerSeekBar")
        assertTrue("R38 进度槽约占整行 46%，实际各项边界 $controls", track.width / 412f in 0.43f..0.49f)
        assertEquals(48f, 412f - controls.last().right, 1f)
        compose.onNodeWithTag("playerDanmuCompose").assertDoesNotExist()
        compose.onNodeWithTag("playerAction_player_ic_menu_danmu").assertDoesNotExist()
        compose.onNodeWithTag("playerAction_player_ic_menu_subtitle").assertDoesNotExist()
    }

    @Test fun largeHourlyTimesLeaveSeekAndDanmuTouchableAt240dp() {
        ui.updatePosition(3_610_000)
        ui.updateDuration(7_220_000)
        render(240, 2f)
        compose.onNodeWithTag("playerCurrentTime").assertTextEquals("1:00:10")
        compose.onNodeWithTag("playerDuration").assertTextEquals("2:00:20")
        val seek = bounds("playerSeekBar")
        val toggle = bounds("playerToggleDanmu")
        assertTrue(seek.width >= 48 && seek.height >= 48 && seek.right <= toggle.left)
        assertTrue(toggle.width >= 48 && toggle.height >= 48 && toggle.right <= 240 - 48)
        compose.onNodeWithTag("playerSeekBar").performTouchInput { click(center) }
        assertTrue(!ui.dragging)
        assertTrue(seekProgress in 490..510)
        compose.onNodeWithTag("playerToggleDanmu").performTouchInput { click(center) }
        assertTrue(!ui.danmuOpen)
    }
}
