package com.miniocean404.sdk.components.muse

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.miniocean404.sdk.components.mini.DarkColors
import com.miniocean404.sdk.components.mini.LightColors
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.mini.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

/** 在独立宿主中验证绘制、手势和关闭后的首次输入。 */
@RunWith(AndroidJUnit4::class)
class WeDrawerInteractionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var state: WeDrawerState
    private lateinit var scope: CoroutineScope
    private lateinit var scroll: ScrollState
    private var clicks = 0
    private var panelClicks = 0
    private var themeMode by mutableStateOf(ThemeMode.Light)
    private var hostWidthFraction by mutableFloatStateOf(1f)
    private val haptics = mutableListOf<HapticFeedbackType>()

    @Before
    fun setUp() {
        compose.setContent {
            state = rememberWeDrawerState()
            scope = rememberCoroutineScope()
            scroll = rememberScrollState()
            val platformHaptics = LocalHapticFeedback.current
            val recordingHaptics =
                remember(platformHaptics) {
                    object : HapticFeedback {
                        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                            haptics += hapticFeedbackType
                            platformHaptics.performHapticFeedback(hapticFeedbackType)
                        }
                    }
                }
            BackHandler(enabled = state.isOpen) { scope.launch { state.close() } }
            CompositionLocalProvider(LocalHapticFeedback provides recordingHaptics) {
                MiniTheme(themeMode = themeMode) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                        WeDrawer(
                            state = state,
                            gestureEnabled = true,
                            modifier = Modifier.fillMaxWidth(hostWidthFraction).testTag("root"),
                            drawerContent = {
                                Box(Modifier.fillMaxSize().clickable { panelClicks++ }.testTag("panel"))
                            },
                        ) {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .background(Color.Magenta)
                                    .verticalScroll(scroll)
                                    .testTag("content"),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(160.dp)
                                        .clickable { clicks++ }
                                        .testTag("action"),
                                )
                                Box(Modifier.fillMaxWidth().height(3_000.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun dragRendersHalfwayAndEndpointsInBothDirections() {
        compose.runOnIdle { hostWidthFraction = 0.8f }
        assertFrame(0f, LightColors.background)
        val root = compose.onNodeWithTag("root")
        root.performTouchInput {
            down(Offset((width / 10).toFloat(), height * 0.5f))
            moveBy(Offset((width * 0.8f).roundToInt() / 2f, 0f))
        }
        assertFrame(0.5f, LightColors.background)
        compose.runOnIdle { assertEquals(listOf(HapticFeedbackType.GestureThresholdActivate), haptics) }
        root.performTouchInput {
            moveBy(Offset((width * 0.8f).roundToInt() / 2f, 0f))
            up()
        }
        assertFrame(1f, LightColors.background)
        compose.runOnIdle { themeMode = ThemeMode.Dark }
        assertFrame(1f, DarkColors.background)
        root.performTouchInput {
            down(Offset(width * 0.95f, height * 0.5f))
            moveBy(Offset(-(width * 0.8f).roundToInt() / 2f, 0f))
        }
        assertFrame(0.5f, DarkColors.background)
        root.performTouchInput {
            moveBy(Offset(-(width * 0.8f).roundToInt() / 2f, 0f))
            up()
        }
        assertFrame(0f, DarkColors.background)
        compose.runOnIdle { assertEquals(1, haptics.size) }
    }

    private fun assertFrame(
        progress: Float,
        panelColor: Color,
    ) {
        compose.runOnIdle { assertEquals(progress, state.offsetFraction, 0.002f) }
        val pixels = compose.onNodeWithTag("root").captureToImage().toPixelMap()
        val edge = ((pixels.width * 0.8f).roundToInt() * progress).roundToInt()
        val middle = pixels.height / 2
        val page = pixels[pixels.width - 2, middle]
        assertEquals(1f - 0.4f * progress, page.red, 0.015f)
        assertEquals(page.toArgb(), pixels[edge + 2, middle].toArgb())
        if (progress == 0f) {
            assertEquals(Color.Magenta.toArgb(), pixels[1, 1].toArgb())
            assertEquals(Color.Magenta.toArgb(), pixels[1, pixels.height - 2].toArgb())
            return
        }
        assertEquals(panelColor.toArgb(), pixels[edge - 2, middle].toArgb())
        val radius = with(compose.density) { 48.dp.toPx() } * progress
        // 圆的对角线约在 0.293 倍半径处穿过轮廓，在两侧取样以避开抗锯齿像素。
        val outside = (radius * 0.18f).roundToInt()
        val inside = (radius * 0.42f).roundToInt()
        for (y in listOf(outside, pixels.height - 1 - outside)) {
            assertEquals(panelColor.toArgb(), pixels[edge + outside, y].toArgb())
        }
        assertEquals(page.toArgb(), pixels[edge + inside, inside].toArgb())
        assertEquals(page.toArgb(), pixels[edge + inside, pixels.height - 1 - inside].toArgb())
    }

    @Test
    fun programmaticOpenTracksHostWidthAndBackClosesWithoutHaptics() {
        compose.runOnIdle { hostWidthFraction = 0.4f }
        compose.runOnIdle { scope.launch { state.open() } }
        compose.runOnIdle { assertTrue(state.isOpen) }
        val narrowWidth = compose.runOnIdle { state.widthPx }
        compose.runOnIdle { hostWidthFraction = 1f }
        compose.runOnIdle {
            assertTrue(state.widthPx > narrowWidth * 2)
            assertEquals(1f, state.offsetFraction, 0f)
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.runOnIdle {
            assertEquals(0f, state.offsetFraction, 0f)
            assertTrue(haptics.isEmpty())
        }
    }

    @Test
    fun firstPanelTapDuringOpeningReachesItem() {
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { scope.launch { state.open() } }
        compose.mainClock.advanceTimeBy(120)
        compose.runOnIdle { assertTrue(state.isAnimating) }
        compose.onNodeWithTag("root").performTouchInput {
            click(Offset(width * 0.1f, height * 0.5f))
        }
        compose.runOnIdle { assertEquals(1, panelClicks) }
    }

    @Test
    fun firstClickAfterProgrammaticCloseReachesContent() {
        openDrawer()
        compose.runOnIdle { scope.launch { state.close() } }
        compose.waitForIdle()

        compose.onNodeWithTag("action").performTouchInput { click() }

        compose.runOnIdle { assertEquals("抽屉收起后第一次点击被拦截", 1, clicks) }
    }

    @Test
    fun firstScrollAfterScrimCloseReachesContent() {
        openDrawer()
        compose.onNodeWithTag("root").performTouchInput {
            click(Offset(width * 0.95f, height * 0.5f))
        }
        compose.waitForIdle()

        scrollContentOnce()
    }

    @Test
    fun firstScrollAfterPanelSwipeCloseReachesContent() {
        openDrawer()
        compose.onNodeWithTag("panel").performTouchInput {
            swipe(Offset(width * 0.9f, height * 0.5f), Offset(width * 0.1f, height * 0.5f), 400)
        }
        compose.waitForIdle()

        scrollContentOnce()
    }

    @Test
    fun firstClickWhenPanelHasVisuallyClosedReachesContent() {
        closeDrawerToLastVisibleFrame()

        compose.onNodeWithTag("action").performTouchInput { click() }

        compose.runOnIdle { assertEquals("面板已收起，透明遮罩仍拦截第一次点击", 1, clicks) }
    }

    @Test
    fun firstScrollWhenPanelHasVisuallyClosedReachesContent() {
        closeDrawerToLastVisibleFrame()

        scrollContentOnce()
    }

    @Test
    fun firstScrollWhileDrawerIsClosingReachesContentBeforeFingerLifts() {
        openDrawer()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { scope.launch { state.close() } }
        compose.mainClock.advanceTimeBy(160)
        compose.waitForIdle()

        assertContentScrollsDuringFirstMove(0.95f)
    }

    @Test
    fun firstScrollImmediatelyAfterScrimTapReachesContentBeforeFingerLifts() {
        openDrawer()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("root").performTouchInput {
            click(Offset(width * 0.95f, height * 0.1f))
        }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals("点击遮罩不应误触页面按钮", 0, clicks) }

        assertContentScrollsDuringFirstMove(0.95f)
    }

    @Test
    fun firstScrollImmediatelyAfterPanelSwipeReachesContentBeforeFingerLifts() {
        openDrawer()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("panel").performTouchInput {
            swipe(Offset(width * 0.9f, height * 0.5f), Offset(width * 0.02f, height * 0.5f), 200)
        }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()

        assertContentScrollsDuringFirstMove(0.5f)
    }

    /** 在第一个移动事件后就检查滚动，避免等待手势或关闭动画结束而掩盖输入延迟。 */
    private fun assertContentScrollsDuringFirstMove(horizontalFraction: Float) {
        compose.onNodeWithTag("root").performTouchInput {
            down(Offset(width * horizontalFraction, height * 0.8f))
            moveBy(Offset(0f, -100f))
        }
        compose.mainClock.advanceTimeByFrame()

        compose.runOnIdle {
            assertTrue("关闭动画期间开始的上下滑动没有立即交给页面", scroll.value > 0)
        }
        compose.onNodeWithTag("root").performTouchInput { up() }
    }

    private fun openDrawer() {
        compose.onNodeWithTag("root").performTouchInput {
            swipe(Offset(width * 0.1f, height * 0.5f), Offset(width * 0.85f, height * 0.5f), 400)
        }
        compose.waitForIdle()
        compose.runOnIdle { assertTrue("抽屉未展开", state.isOpen) }
    }

    /** 通过真实关闭动画停在画面已归零、弹簧仍在收尾的一帧。 */
    private fun closeDrawerToLastVisibleFrame() {
        openDrawer()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { scope.launch { state.close() } }
        compose.mainClock.advanceTimeUntil(2_000) {
            (state.offsetFraction * state.widthPx).roundToInt() == 0
        }
        compose.waitForIdle()
    }

    private fun scrollContentOnce() {
        compose.onNodeWithTag("content").performTouchInput {
            swipe(Offset(width * 0.5f, height * 0.8f), Offset(width * 0.5f, height * 0.3f), 400)
        }
        compose.runOnIdle { assertTrue("抽屉收起后第一次纵向滚动被拦截", scroll.value > 0) }
    }
}
