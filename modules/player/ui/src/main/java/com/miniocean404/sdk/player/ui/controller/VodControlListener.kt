package com.miniocean404.sdk.player.ui.controller

import com.miniocean404.sdk.player.model.ParseOption
import org.json.JSONObject
import java.util.HashMap

public interface VodControlListener {
    public fun playNext(rmProgress: Boolean)

    public fun playPre()

    public fun prepared()

    public fun changeParse(pb: ParseOption)

    public fun updatePlayerCfg(
        suppressAutoSwitch: Boolean = false,
        suppressDecodeFallback: Boolean = false,
        mutate: (JSONObject) -> Unit,
    )

    public fun replay(replay: Boolean)

    public fun onNearEndProgress(
        positionMs: Long,
        durationMs: Long,
    )

    public fun selectSubtitle()

    public fun closeSubtitles()

    public fun selectAudioTrack()

    public fun selectVideoTrack()

    public fun showDanmuSetting()

    public fun showEpisodes()

    public fun toggleDanmu(): Boolean

    /** 切换当前剧集的临时关闭状态。全局弹幕已关闭或当前不支持该操作时返回 null。 */
    public fun toggleTemporaryDanmu(): Boolean? = null

    public fun isDanmuOpen(): Boolean =
        com.miniocean404.sdk.player.ui.DanmuHelper
            .isOpen()

    public fun searchDanmuUi(longClick: Boolean)

    public fun startPlayUrl(
        url: String,
        headers: HashMap<String, String>?,
    )

    public fun onM3u8ProxyUrl(
        proxyUrl: String,
        sourceUrl: String,
    )

    public fun clickCast()
}
