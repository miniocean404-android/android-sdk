package com.miniocean404.sdk.player.ui.controller

import android.webkit.WebView
import androidx.media3.ui.SubtitleView
import com.miniocean404.sdk.player.MyVideoView
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import com.miniocean404.sdk.player.ui.widget.SimpleSubtitleView
import org.json.JSONObject
import java.util.HashMap

public interface PlayerControlApi {
    public fun setKernelProvider(view: MyVideoView?) {
    }

    public fun getSubtitleView(): SimpleSubtitleView

    public fun getLyricView(): SimpleSubtitleView

    public fun getExoSubtitleView(): SubtitleView

    public fun getUiState(): PlayerUiState

    public fun setListener(listener: VodControlListener?) {
    }

    public fun setPlayerConfig(playerCfg: JSONObject)

    public fun showParse(userJxList: Boolean)

    public fun setPreviewMode(previewMode: Boolean)

    public fun setTitle(playTitleInfo: String) {
    }

    public fun setUrlTitle(playTitleInfo: String) {
    }

    public fun setHasDanmu(hasDanmu: Boolean)

    public fun setCanChangePosition(canChangePosition: Boolean)

    public fun setEnableInNormal(enableInNormal: Boolean)

    public fun setGestureEnabled(gestureEnabled: Boolean)

    public fun toggleControlBar()

    public fun hidePauseRoot()

    public fun onNewPlayStarted(sameContent: Boolean)

    public fun adoptCurrentContent()

    public fun setLifecyclePaused(paused: Boolean)

    public fun setExitPaused(paused: Boolean)

    public fun resetSpeed()

    public fun onBackPressed(): Boolean

    public fun switchPlayer(): Boolean

    public fun stopOther()

    public fun playM3u8(
        url: String?,
        headers: HashMap<String, String>?,
    )

    public fun encodeUrl(url: String?): String

    public fun firstUrlByArray(url: String?): String

    public fun evaluateScript(
        sourceBean: com.miniocean404.sdk.player.model.SourceInfo?,
        url: String?,
        view: WebView?,
    )

    public fun getWebPlayUrlIfNeeded(webPlayUrl: String?): String
}
