package com.miniocean404.sdkdemo.player

import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerDemoTest {
    @Test
    fun alacAdvancesPlaybackUsingTheActualFfmpegDecoder() {
        ActivityScenario.launch(PlayerDemoActivity::class.java).use { scenario ->
            scenario.onActivity { it.findViewById<View>(R.id.player_demo_play).performClick() }
            val deadline = SystemClock.elapsedRealtime() + 15_000
            do {
                var rendered = false
                scenario.onActivity {
                    val decoder = it.findViewById<TextView>(R.id.player_demo_decoder).text.toString()
                    val position =
                        it
                            .findViewById<TextView>(R.id.player_demo_position)
                            .text
                            .toString()
                            .toLong()
                    if (position > 1_000) {
                        assertTrue("实际解码器为 $decoder", decoder.startsWith("ffmpeg", ignoreCase = true))
                        Log.i("PlayerDemoTest", "实际解码器=$decoder 播放位置=$position")
                        rendered = true
                    }
                }
                if (rendered) return
                SystemClock.sleep(100)
            } while (SystemClock.elapsedRealtime() < deadline)
            error("ALAC 未从 Release 播放到 1 秒，请查看 PlayerDemo 和 ExoPlayer 日志。")
        }
    }

    @Test
    @Suppress("DEPRECATION") // 兼容 API 24 的 getPackageInfo 签名。
    fun manifestDeclaresPlaybackWithoutCastVoiceOrShare() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info =
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or
                    PackageManager.GET_ACTIVITIES or PackageManager.GET_PROVIDERS,
            )
        val playback = info.services.orEmpty().single { it.name == "com.miniocean404.sdk.player.PlaybackService" }
        assertFalse(playback.exported)
        val forbiddenPermissions =
            setOf(
                "android.permission.ACCESS_WIFI_STATE",
                "android.permission.CHANGE_WIFI_MULTICAST_STATE",
                "android.permission.ACCESS_LOCAL_NETWORK",
                "android.permission.RECORD_AUDIO",
            )
        assertEquals(
            emptySet<String>(),
            info.requestedPermissions
                .orEmpty()
                .toSet()
                .intersect(forbiddenPermissions),
        )
        assertFalse(info.services.orEmpty().any { it.name.contains(".cast.") })
        assertFalse(info.activities.orEmpty().any { it.name.contains(".cast.") })
        assertFalse(
            info.providers.orEmpty().any {
                it.name.endsWith("FileProvider") || it.authority.endsWith(".player.video") || it.authority.endsWith(".demo.exports")
            },
        )
    }
}
