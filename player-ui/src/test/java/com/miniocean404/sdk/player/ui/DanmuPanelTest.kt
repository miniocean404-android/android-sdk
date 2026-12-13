package com.miniocean404.sdk.player.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.miniocean404.sdk.player.ui.panel.PlayerPanelHost
import com.miniocean404.sdk.player.ui.state.DanmuSettingSheetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w915dp-h412dp-land-mdpi")
class DanmuPanelTest {
    @get:Rule val compose = createComposeRule()

    @Test fun portraitToolboxDrawsOverThePageAndReturnsToMore() {
        val settings = DanmuSettingSheetState({}, {}, {})
        compose.setContent {
            PlayerPanelHost {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(200.dp).testTag("embeddedPlayer"),
                    factory = { context ->
                        ComposeView(context).apply {
                            setContent {
                                var toolbox by remember { mutableStateOf(false) }
                                if (toolbox) {
                                    PlayerDanmuToolbox(settings, DanmuMode.FULL, false, 200.dp) { toolbox = false }
                                } else {
                                    PlayerSettingsDrawer(
                                        R.string.sdk_player_ui_player_more_title,
                                        "playerMorePanel",
                                        false,
                                        {},
                                        null,
                                        null,
                                        null,
                                    ) {
                                        PlayerDrawerRow("弹幕设置", null, null, null, "playerMore_danmu") { toolbox = true }
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }
        val embeddedBottom =
            compose
                .onNodeWithTag("embeddedPlayer")
                .fetchSemanticsNode()
                .boundsInRoot.bottom
        val panelBottom =
            compose
                .onNodeWithTag("playerMorePanel")
                .fetchSemanticsNode()
                .boundsInRoot.bottom
        assertTrue(panelBottom > embeddedBottom)
        compose.onNodeWithTag("playerMore_danmu").performClick()
        compose.onNodeWithTag("playerDanmuToolboxClose").assertIsDisplayed()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        compose.onNodeWithTag("playerDanmuToolboxClose").performTouchInput { click() }
        compose.onNodeWithTag("playerMorePanel").assertIsDisplayed()
    }

    @Test fun eightEmojiFitAcrossTheRecordedLandscapeContentWidth() {
        val composer = DanmuComposer()
        compose.setContent { Box(Modifier.width(636.dp)) { DanmuComposerEmoji(composer, 210.dp) } }

        fun emoji(index: Int) = compose.onNodeWithTag("playerDanmuComposerEmoji_$index")
        val first = emoji(0).fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, emoji(7).fetchSemanticsNode().boundsInRoot.top, 1f)
        assertTrue(emoji(8).fetchSemanticsNode().boundsInRoot.top >= first.bottom)
        emoji(7).performClick()
        assertEquals("🥤", composer.draft.text)
    }

    @Test fun skinPreviewsUseTwoRowsAndSendTheSelectedBorderWithoutChangingTheDraft() {
        val composer =
            DanmuComposer().apply {
                open()
                insert("第一集")
            }
        val draft = composer.draft
        compose.setContent { DanmuComposerStyle(composer, 216.dp) }

        fun skin(index: Int) = compose.onNodeWithTag("playerDanmuComposerSkin_$index")
        assertTrue(skin(3).fetchSemanticsNode().boundsInRoot.top >= skin(0).fetchSemanticsNode().boundsInRoot.bottom)
        skin(4).assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithTag("playerDanmuComposerStyleAppearance").performClick()
        compose.onNodeWithTag("playerDanmuComposerTextColor_2").performClick()
        compose.onNodeWithTag("playerDanmuComposerStylePosition").performClick()
        skin(4).assertIsSelected()
        assertEquals(draft, composer.draft)
        assertTrue(
            composer.send { text, _, ink, border ->
                assertEquals("第一集", text)
                assertEquals(0xFF82E49D.toInt(), ink)
                assertEquals(0xFFBCACFF.toInt(), border)
                true
            },
        )
    }
}
