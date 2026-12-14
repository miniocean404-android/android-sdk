package com.miniocean404.sdk.components.avbox

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class SettingsSliderRowInteractionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var value by mutableFloatStateOf(0f)
    private var finishedCount by mutableIntStateOf(0)

    @Test
    fun dragChangesValueBeforeReleaseAndFinishesOnce() {
        setSliderContent(steps = 0, initial = 0f, valueRange = 0f..1f)

        drag(0.2f, 0.8f)
        compose.waitForIdle()
        compose.runOnIdle {
            assertTrue("拖动过程中滑块值未变化", value > 0.5f)
            assertEquals("抬手前不应触发完成回调", 0, finishedCount)
        }

        compose.onNodeWithTag(ROW_TAG).performTouchInput { up() }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals("抬手后应只触发一次完成回调", 1, finishedCount) }
    }

    @Test
    fun externalValueResetsSlider() {
        setSliderContent(steps = 0, initial = 0f, valueRange = 0f..1f)

        compose.runOnIdle { value = 0.65f }
        compose.waitForIdle()

        assertEquals(0.65f, sliderProgressInfo().current, 0.001f)
    }

    @Test
    fun dragSnapsToDiscreteStep() {
        setSliderContent(steps = 3, initial = 0f, valueRange = 0f..3f)

        drag(0.1f, 0.9f)
        compose.onNodeWithTag(ROW_TAG).performTouchInput { up() }
        compose.waitForIdle()

        val current = sliderProgressInfo().current
        assertEquals("离散步进应落在整数刻度", current.roundToInt().toFloat(), current, 0.001f)
    }

    private fun setSliderContent(
        steps: Int,
        initial: Float,
        valueRange: ClosedFloatingPointRange<Float>,
    ) {
        value = initial
        finishedCount = 0
        compose.setContent {
            MaterialTheme {
                SettingsSliderRow(
                    title = "测试滑块",
                    value = value,
                    onValueChange = { value = it },
                    onValueChangeFinished = { finishedCount++ },
                    modifier = Modifier.testTag(ROW_TAG),
                    valueRange = valueRange,
                    steps = steps,
                )
            }
        }
    }

    private fun drag(
        startFraction: Float,
        endFraction: Float,
    ) {
        compose.onNodeWithTag(ROW_TAG).performTouchInput {
            val y = height - 24.dp.toPx()
            down(Offset(width * startFraction, y))
            moveTo(Offset(width * endFraction, y))
        }
    }

    private fun sliderProgressInfo(): ProgressBarRangeInfo =
        compose
            .onNode(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
                useUnmergedTree = true,
            ).fetchSemanticsNode()
            .config[SemanticsProperties.ProgressBarRangeInfo]

    private companion object {
        const val ROW_TAG = "settings_slider_row_interaction"
    }
}
