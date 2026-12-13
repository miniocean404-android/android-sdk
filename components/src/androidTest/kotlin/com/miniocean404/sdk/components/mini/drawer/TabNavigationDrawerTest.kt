package com.miniocean404.sdk.components.mini.drawer

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TabNavigationDrawerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun retainedDrawerBlocksEnterForAnAlreadyFocusedAction() {
        val actionFocus = FocusRequester()
        var clicks = 0
        lateinit var drawer: TabNavigationDrawerState
        compose.setContent {
            drawer = rememberTabNavigationDrawerState()
            val scope = rememberCoroutineScope()
            TabNavigationDrawer(
                state = drawer,
                gesturesEnabled = true,
                navigation = {},
                actions = {
                    Box(
                        Modifier
                            .size(48.dp)
                            .focusRequester(actionFocus)
                            .clickable { clicks++ }
                            .testTag("action"),
                    )
                },
            ) {
                Box(Modifier.size(48.dp).clickable { scope.launch { drawer.open() } }.testTag("open"))
            }
        }

        compose.onNodeWithTag("open").performClick()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val wasInTouchMode = compose.runOnIdle { compose.activity.window.decorView.isInTouchMode }
        instrumentation.setInTouchMode(false)
        try {
            compose.runOnIdle { check(actionFocus.requestFocus()) }
            compose.onNodeWithTag("action").assertIsFocused()
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
            assertEquals(1, compose.runOnIdle { clicks })

            compose.runOnIdle { drawer.retainOpenForExit() }
            compose.onNodeWithTag("action").assertDoesNotExist()
            compose.onNodeWithTag("action", useUnmergedTree = true).assertIsFocused()
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
            assertEquals(1, compose.runOnIdle { clicks })
        } finally {
            instrumentation.setInTouchMode(wasInTouchMode)
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun dragReversesAndActionsOnlyArriveAtTheOpenAnchor() {
        var actions = 0
        compose.setContent {
            val drawer = rememberTabNavigationDrawerState()
            val scope = rememberCoroutineScope()
            TabNavigationDrawer(
                state = drawer,
                gesturesEnabled = true,
                navigation = { Box(Modifier.size(64.dp).background(Color.White)) },
                actions = {
                    Box(
                        Modifier
                            .size(48.dp)
                            .background(Color.Red)
                            .clickable { actions++ }
                            .testTag("new"),
                    )
                },
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .clickable { scope.launch { drawer.open() } }
                        .testTag("home"),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxWidth(0.5f)
                            .fillMaxHeight()
                            .background(Color.White),
                    )
                }
            }
        }
        val surface = compose.onNodeWithTag("tab_drawer_surface")
        val action = compose.onNodeWithTag("new")
        val home = compose.onNodeWithTag("home")

        fun edgeContrast(distance: Int): Float {
            val pixels = surface.captureToImage().toPixelMap()
            val x = pixels.width / 2
            val y = pixels.height / 2
            return pixels[x + distance, y].red - pixels[x - distance, y].red
        }

        fun navigationContrast(): Float {
            val pixels = surface.captureToImage().toPixelMap()
            return pixels[24, 24].red - pixels[pixels.width / 3, 24].red
        }

        assertTrue(edgeContrast(2) > 0.9f)
        surface.performTouchInput {
            down(Offset(width * 0.15f, height * 0.5f))
            moveBy(Offset(width * 0.18f, 0f), 100)
            moveBy(Offset(width * 0.28f, 0f), 100)
        }
        home.assertDoesNotExist()
        action.assertDoesNotExist()
        assertTrue("页面边缘应在原位", edgeContrast(30) > 0.2f)
        assertTrue("页面边缘应变柔和", edgeContrast(2) in 0f..0.65f)
        val partialNavigationContrast = navigationContrast()
        surface.performTouchInput {
            moveBy(Offset(-width * 0.28f, 0f), 100)
            advanceEventTime(200)
            up()
        }
        home.assertExists()
        assertTrue(edgeContrast(2) > 0.9f)

        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            home.performClick()
            repeat(8) { clock.advanceTimeByFrame() }
            action.assertDoesNotExist()
            var frames = 0
            while (!action.isDisplayed()) {
                assertTrue("抽屉停稳后应出现操作", frames++ < 24)
                clock.advanceTimeByFrame()
            }
            clock.advanceTimeBy(64)
            val fadingIn = action.fetchSemanticsNode().boundsInRoot

            fun actionTint(): Float {
                val pixels = surface.captureToImage().toPixelMap()
                val color = pixels[fadingIn.center.x.toInt(), fadingIn.center.y.toInt()]
                return color.red - color.green
            }
            assertTrue("淡入中应可见但仍半透明", actionTint() in 0.05f..0.95f)

            clock.advanceTimeBy(150)
            val settled = action.fetchSemanticsNode().boundsInRoot
            assertEquals(settled, fadingIn)
            assertTrue("按钮结束淡入后应不透明", actionTint() > 0.98f)
            assertTrue("抽屉内容随开度渐清", navigationContrast() > partialNavigationContrast + 0.15f)
            action.performClick()
            assertEquals(1, compose.runOnIdle { actions })

            surface.performTouchInput {
                down(Offset(width * 0.85f, height * 0.5f))
                moveBy(Offset(-width * 0.25f, 0f))
            }
            clock.advanceTimeBy(64)
            val fadingOut = compose.onNodeWithTag("new", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(settled, fadingOut)
            assertTrue("关闭时按钮应原地淡出", actionTint() in 0.05f..0.95f)
            action.assertDoesNotExist()
            surface.performTouchInput {
                moveBy(Offset(-width * 0.55f, 0f))
                up()
            }
        } finally {
            clock.autoAdvance = true
        }
        action.assertDoesNotExist()
        home.assertExists()
    }
}
