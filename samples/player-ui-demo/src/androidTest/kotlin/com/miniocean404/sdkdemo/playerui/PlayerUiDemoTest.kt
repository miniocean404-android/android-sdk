package com.miniocean404.sdkdemo.playerui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Log
import android.view.KeyEvent
import android.view.View
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import com.miniocean404.sdk.player.ui.R as PlayerUiR

@RunWith(AndroidJUnit4::class)
class PlayerUiDemoTest {
    @get:Rule
    val compose = createAndroidComposeRule<PlayerUiDemoActivity>()

    @Test
    fun releaseInflatesVideoAndPlaysAudioFromTheHostMusicScreen() {
        waitForProgress("player_ui_demo_video_progress", 1_000f)
        val clock = compose.mainClock
        val previousAutoAdvance = clock.autoAdvance
        // 播放中的音乐波形持续请求下一帧，自动等待空闲会错过整段音轨。
        clock.autoAdvance = false
        try {
            compose.onNodeWithTag("player_ui_demo_music").performClick()
            val progress = waitForProgress("avbox_music_progress", 0.05f)
            Log.i("PlayerUiDemoTest", "音乐页播放进度=$progress")
            compose.onNodeWithTag("avbox_music_play_pause").performClick()
            clock.advanceTimeByFrame()
            compose.onNodeWithTag("avbox_music_back").performClick()
            clock.advanceTimeByFrame()
        } finally {
            clock.autoAdvance = previousAutoAdvance
        }
        waitForProgress("player_ui_demo_video_progress", 1_000f)
    }

    @Test
    fun releaseKeepsVideoPlayingAcrossFullscreenAndBack() {
        val embedded = waitForProgress("player_ui_demo_video_progress", 3_000f)
        compose.onNodeWithTag("player_ui_demo_fullscreen").performClick()
        val entered = waitForProgress("player_ui_demo_expanded_video", 0f)
        assertTrue("进入全屏后播放位置倒退 $embedded → $entered", entered >= embedded)
        compose.waitUntil("视频铺满横屏窗口，控制栏已收起", 20_000) {
            val size = compose.onNodeWithTag("player_ui_demo_expanded_video").fetchSemanticsNode().size
            size.width > size.height &&
                compose.runOnUiThread {
                    val window = checkNotNull(compose.activity.findViewById<View>(android.R.id.content))
                    size.width == window.width && size.height == window.height
                } && compose.onAllNodesWithTag("playerTopBarBack").fetchSemanticsNodes().isEmpty()
        }
        val fullscreen = waitForProgress("player_ui_demo_expanded_video", entered + 1_000f)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        val returned = waitForProgress("player_ui_demo_video_progress", 0f)
        assertTrue("退出全屏后播放位置倒退 $fullscreen → $returned", returned >= fullscreen)
        val playing = waitForProgress("player_ui_demo_video_progress", returned + 1_000f)
        Log.i("PlayerUiDemoTest", "内嵌、全屏和返回的播放位置 ms=$embedded → $entered → $fullscreen → $returned → $playing")
    }

    @Test
    fun releaseRendersTimedSubtitlesAndDanmuOnTheVideo() {
        waitForProgress("player_ui_demo_video_progress", 1_000f)
        compose.onNodeWithTag("player_ui_demo_subtitle").performClick()
        compose.onNodeWithTag("player_ui_demo_danmu").performClick()

        assertTrue("第一段字幕没有绘出", subtitlePixels(7_500f, 9_000f) > 0)
        val at = waitForProgress("player_ui_demo_video_progress", 9_100f)
        val danmu = layerPixels(PlayerUiR.id.sdk_player_ui_danmaku)
        val red = danmu.count { Color.alpha(it) > 0 && Color.red(it) > 180 && Color.green(it) < 32 && Color.blue(it) < 32 }
        val green = danmu.count { Color.alpha(it) > 0 && Color.green(it) > 180 && Color.red(it) < 32 && Color.blue(it) < 32 }
        val blue = danmu.count { Color.alpha(it) > 0 && Color.blue(it) > 180 && Color.red(it) < 32 && Color.green(it) < 32 }
        Log.i("PlayerUiDemoTest", "弹幕 $at ms，红、绿、蓝像素=$red,$green,$blue")
        assertTrue("样例弹幕未按时间绘出三种颜色", at < 11_000f && red > 0 && green > 0 && blue > 0)
        assertTrue("两段字幕之间应清空图层", subtitlePixels(9_600f, 11_000f) == 0)
        assertTrue("第二段字幕没有绘出", subtitlePixels(11_500f, 13_000f) > 0)
    }

    private fun subtitlePixels(
        start: Float,
        end: Float,
    ): Int {
        val at = waitForProgress("player_ui_demo_video_progress", start)
        assertTrue("字幕采样错过 $start 至 $end ms，实际 $at ms", at < end)
        val pixels = layerPixels(R.id.player_ui_demo_subtitle_layer).count { Color.alpha(it) > 0 }
        Log.i("PlayerUiDemoTest", "字幕 $at ms，可见像素=$pixels")
        return pixels
    }

    private fun layerPixels(id: Int): IntArray {
        val frame =
            compose.runOnUiThread {
                val layer = checkNotNull(compose.activity.findViewById<View>(id)) { "未找到图层 $id" }
                check(layer.isShown && layer.alpha > 0f && layer.width > 0 && layer.height > 0) { "图层 $id 不可见" }
                Bitmap.createBitmap(layer.width, layer.height, Bitmap.Config.ARGB_8888).also { layer.draw(Canvas(it)) }
            }
        try {
            return IntArray(frame.width * frame.height).also {
                frame.getPixels(it, 0, frame.width, 0, 0, frame.width, frame.height)
            }
        } finally {
            frame.recycle()
        }
    }

    private fun waitForProgress(
        tag: String,
        minimum: Float,
    ): Float {
        var position = 0f
        compose.waitUntil("$tag 播放进度超过 $minimum", 20_000) {
            if (!compose.mainClock.autoAdvance) compose.mainClock.advanceTimeByFrame()
            val node = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().singleOrNull()
            position = node?.config?.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.current ?: return@waitUntil false
            position > minimum
        }
        return position
    }
}
