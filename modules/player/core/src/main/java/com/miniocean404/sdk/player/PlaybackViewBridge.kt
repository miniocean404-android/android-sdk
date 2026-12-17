package com.miniocean404.sdk.player

import android.content.Context
import android.webkit.WebView
import com.miniocean404.sdk.player.KernelPlayer
import com.miniocean404.sdk.player.VideoCodecInfo
import com.miniocean404.sdk.player.model.PlaybackMedia
import com.miniocean404.sdk.player.state.PlayState
import org.json.JSONObject
import java.util.HashMap

public interface PlaybackViewBridge {
    public fun isPageAlive(): Boolean

    public fun runOnUi(action: Runnable)

    public fun context(): Context

    public fun playbackHost(): PlaybackHostApi

    public fun toast(text: CharSequence)

    public fun showTip(
        msg: String,
        loading: Boolean,
        error: Boolean,
    )

    public fun hideTipOnUiThread()

    public fun showErrorWithRetry(
        err: String,
        finish: Boolean,
    )

    public fun requestNotificationPermission()

    public fun playState(): PlayState

    public fun currentPosition(): Long

    public fun duration(): Long

    public fun isPlaying(): Boolean

    public fun mediaPlayer(): KernelPlayer?

    public fun isKernelErrored(): Boolean

    /** 已下发给播放器的地址；与 webPlayUrl 不一致说明内容还在切换途中。 */
    public fun currentUrl(): String?

    public fun onSessionVodUpdated(vod: PlaybackMedia)

    public fun releasePlayer()

    public fun setTitle(title: String)

    public fun stopOtherPlayers()

    public fun resetDanmu()

    public fun startDanmuIfReady()

    public fun clearLyric()

    public fun clearArtwork()

    public fun clearVideoFrame()

    public fun setSubtitleViewVisible(visible: Boolean)

    public fun onNewPlayStarted(sameContent: Boolean)

    public fun applyPlayerConfigToView(forceKernel: Int)

    public fun useTextureRenderForAudio()

    public fun switchRenderToTexture()

    public fun ensureRenderViewMatchesConfig()

    public fun playExternalPlayer(
        playerType: Int,
        url: String,
        title: String,
        subtitle: String?,
        headers: HashMap<String, String>?,
        progress: Long,
    ): Boolean

    public fun playM3u8(
        url: String,
        headers: HashMap<String, String>,
    )

    public fun playM3u8(
        url: String,
        headers: HashMap<String, String>?,
        gen: Int,
    )

    public fun startVideoPlayback(
        url: String,
        headers: HashMap<String, String>?,
        forceExoPlayer: Boolean,
    )

    public fun switchPlayerKernel(): Boolean

    public fun applyPlayerConfig(cfg: JSONObject)

    public fun videoCodecInfo(): VideoCodecInfo

    public fun firstUrlByArray(url: String): String

    public fun setArtwork(url: String)

    public fun showParse(show: Boolean)

    public fun checkDanmu(
        danmaku: String,
        onFailed: Runnable?,
    )

    public fun encodeUrl(url: String): String

    public fun evaluateScript(
        url: String,
        webView: WebView?,
    )

    public fun newSniffWebView(): WebView?

    public fun attachSniffWebView(webView: WebView)

    public fun buildPreloadSnapshot(): PreloadCoordinator.Snapshot?

    public fun showPreloadReadyTip()

    public fun hidePreloadReadyTip()

    public fun onLinesExhausted(): Boolean
}
