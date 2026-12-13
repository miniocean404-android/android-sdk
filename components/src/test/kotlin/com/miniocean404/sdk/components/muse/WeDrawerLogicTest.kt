package com.miniocean404.sdk.components.muse

import androidx.compose.foundation.gestures.snapTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** 推挤几何与松手吸附方向。 */
class WeDrawerLogicTest {
    @Test
    fun `右拖和收回经过同一半程位移与圆角`() {
        val state = WeDrawerState { 375f }
        state.updateAnchors(1_000 * WeDrawerMetrics.WIDTH_FRACTION)

        fun checkPosition(
            offsetPx: Int,
            progress: Float,
            radius: Dp,
        ) {
            assertEquals(offsetPx, state.contentOffsetPx)
            assertEquals(progress, state.offsetFraction, 0.001f)
            assertEquals(radius, WeDrawerMetrics.contentCornerRadius(state.offsetFraction))
        }

        checkPosition(0, 0f, 0.dp)
        state.anchoredState.dispatchRawDelta(400f)
        checkPosition(400, 0.5f, 24.dp)
        state.anchoredState.dispatchRawDelta(1_000f)
        checkPosition(800, 1f, 48.dp)
        state.anchoredState.dispatchRawDelta(-400f)
        checkPosition(400, 0.5f, 24.dp)
        state.anchoredState.dispatchRawDelta(-1_000f)
        checkPosition(0, 0f, 0.dp)
    }

    @Test
    fun `宿主宽度翻倍后展开和关闭仍停在对应端点`() =
        runTest {
            val state = WeDrawerState { 375f }
            state.updateAnchors(300f)
            state.anchoredState.snapTo(WeDrawerValue.Open)
            state.updateAnchors(800f)
            assertEquals(800, state.contentOffsetPx)
            assertEquals(1f, state.offsetFraction, 0f)
            state.anchoredState.snapTo(WeDrawerValue.Closed)
            state.updateAnchors(300f)
            assertEquals(0, state.contentOffsetPx)
        }

    @Test
    fun `settleTarget 位置不足阈值时回弹关闭`() {
        assertEquals(
            WeDrawerValue.Closed,
            settleTarget(offsetFraction = 0.49f, velocityFractionPerSecond = 0f, flingThresholdFraction = 1.5f),
        )
    }

    @Test
    fun `settleTarget 越过阈值时吸附打开`() {
        assertEquals(
            WeDrawerValue.Open,
            settleTarget(offsetFraction = 0.51f, velocityFractionPerSecond = 0f, flingThresholdFraction = 1.5f),
        )
    }

    @Test
    fun `settleTarget 快速轻扫无视位置直接吸附`() {
        assertEquals(
            WeDrawerValue.Open,
            settleTarget(offsetFraction = 0.1f, velocityFractionPerSecond = 2f, flingThresholdFraction = 1.5f),
        )
        assertEquals(
            WeDrawerValue.Closed,
            settleTarget(offsetFraction = 0.9f, velocityFractionPerSecond = -2f, flingThresholdFraction = 1.5f),
        )
    }
}
