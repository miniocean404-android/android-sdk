package com.miniocean404.sdk.player.effect

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.PlaybackVideoGraphWrapper
import androidx.media3.exoplayer.video.VideoFrameReleaseControl
import com.miniocean404.sdk.player.PlayerDecodeKind
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.VideoCodecObserver
import com.miniocean404.sdk.player.engine.CodecPreferences

internal class ReplayableCacheVideoRenderer(
    builder: MediaCodecVideoRenderer.Builder,
    private val lateThresholdToDropDecoderInputUs: Long,
    private val videoCodecObserver: VideoCodecObserver?,
) : MediaCodecVideoRenderer(builder) {
    @OptIn(ExperimentalApi::class)
    override fun createPlaybackVideoGraphWrapper(
        context: Context,
        videoFrameReleaseControl: VideoFrameReleaseControl,
    ): PlaybackVideoGraphWrapper =
        PlaybackVideoGraphWrapper
            .Builder(context, videoFrameReleaseControl)
            .setEnablePlaylistMode(true)
            .experimentalSetLateThresholdToDropInputUs(
                if (lateThresholdToDropDecoderInputUs != C.TIME_UNSET) {
                    -lateThresholdToDropDecoderInputUs
                } else {
                    C.TIME_UNSET
                },
            ).setClock(clock)
            .setEnableReplayableCache(true)
            .build()

    override fun onCodecInitialized(
        name: String,
        configuration: MediaCodecAdapter.Configuration,
        initializedTimestampMs: Long,
        initializationDurationMs: Long,
    ) {
        super.onCodecInitialized(name, configuration, initializedTimestampMs, initializationDurationMs)
        val info = configuration.codecInfo
        val kind = PlayerDecodeKind.videoDecodeKindOf(name, info.softwareOnly)
        videoCodecObserver?.onCodecInitialized(name, kind)
        PlayerLog.i(
            "echo-exo-codec-init: name=$name kind=$kind hw=${info.hardwareAccelerated}" +
                " swOnly=${info.softwareOnly} preferSoft=${CodecPreferences.isPreferSoftwareDecode()}",
        )
    }

    override fun onEnabled(
        joining: Boolean,
        mayRenderFirstFrame: Boolean,
    ) {
        super.onEnabled(joining, mayRenderFirstFrame)
        PlayerLog.i("echo-exo-renderer: enabled joining=$joining firstFrame=$mayRenderFirstFrame")
    }

    override fun onDisabled() {
        PlayerLog.i("echo-exo-renderer: disabled")
        super.onDisabled()
    }

    override fun onReset() {
        PlayerLog.i("echo-exo-renderer: reset")
        super.onReset()
    }

    override fun handleMessage(
        messageType: Int,
        message: Any?,
    ) {
        if (messageType == Renderer.MSG_SET_VIDEO_OUTPUT_RESOLUTION && getSurface() == null) {
            PlayerLog.i("echo-exo-renderer: drop output-size (surface null)")
            return
        }
        super.handleMessage(messageType, message)
    }
}
