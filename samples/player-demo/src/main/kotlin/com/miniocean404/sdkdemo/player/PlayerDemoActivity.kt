package com.miniocean404.sdkdemo.player

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.miniocean404.sdk.player.engine.PlayerEngine
import com.miniocean404.sdk.player.engine.PlayerEngineConfig

@OptIn(UnstableApi::class)
class PlayerDemoActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var engine: PlayerEngine? = null
    private lateinit var decoder: TextView
    private lateinit var position: TextView
    private val readPosition =
        object : Runnable {
            override fun run() {
                val player = engine?.player ?: return
                position.text = player.currentPosition.toString()
                main.postDelayed(this, 200)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        decoder =
            TextView(this).apply {
                id = R.id.player_demo_decoder
                setText(R.string.player_demo_decoder_pending)
            }
        position =
            TextView(this).apply {
                id = R.id.player_demo_position
                text = "0"
            }
        val content =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val margin = (24 * resources.displayMetrics.density).toInt()
                setPadding(margin, margin, margin, margin)
                addView(
                    Button(this@PlayerDemoActivity).apply {
                        id = R.id.player_demo_play
                        setText(R.string.player_demo_play)
                        setOnClickListener { playAlac() }
                    },
                )
                addView(
                    Button(this@PlayerDemoActivity).apply {
                        setText(R.string.player_demo_pause)
                        setOnClickListener { engine?.player?.pause() }
                    },
                )
                addView(TextView(this@PlayerDemoActivity).apply { setText(R.string.player_demo_decoder_label) })
                addView(decoder)
                addView(TextView(this@PlayerDemoActivity).apply { setText(R.string.player_demo_position_label) })
                addView(position)
            }
        setContentView(content)
        content.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION") // 样例保留 API 24 的系统栏边距。
            view.setPadding(
                view.paddingLeft,
                insets.systemWindowInsetTop + view.paddingLeft,
                view.paddingRight,
                insets.systemWindowInsetBottom + view.paddingLeft,
            )
            insets
        }
    }

    private fun playAlac() {
        releaseEngine()
        decoder.setText(R.string.player_demo_decoder_pending)
        position.text = "0"
        val playback = PlayerEngine(this, PlayerEngineConfig(enableLog = true))
        engine = playback
        val player = checkNotNull(playback.player) { "Player SDK 未创建 Media3 播放器" }
        player.addAnalyticsListener(
            object : AnalyticsListener {
                override fun onAudioDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    initializedTimestampMs: Long,
                    initializationDurationMs: Long,
                ) {
                    decoder.text = decoderName
                    Log.i("PlayerDemo", "audioDecoderInitialized decoder=$decoderName")
                }
            },
        )
        player.addListener(
            object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    decoder.text = error.errorCodeName
                    Log.e("PlayerDemo", "ALAC 播放失败", error)
                }
            },
        )
        playback.setDataSource("asset:///player-demo-alac.m4a", null)
        check(playback.prepare()) { "Player SDK 无法准备 ALAC 样例" }
        playback.start()
        main.post(readPosition)
    }

    override fun onStop() {
        engine?.player?.pause()
        super.onStop()
    }

    override fun onDestroy() {
        releaseEngine()
        super.onDestroy()
    }

    private fun releaseEngine() {
        main.removeCallbacks(readPosition)
        engine?.release()
        engine = null
    }
}
