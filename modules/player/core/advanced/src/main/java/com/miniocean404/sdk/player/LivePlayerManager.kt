package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.PlayerKvKeys
import com.miniocean404.sdk.player.PlayerLog
import org.json.JSONException
import org.json.JSONObject

internal class LivePlayerManager {
    private var sessionDecode: String? = null

    fun init(videoView: MyVideoView) {
        getDefaultLiveChannelPlayer(videoView)
    }

    fun getDefaultLiveChannelPlayer(videoView: MyVideoView) {
        PlayerHelper.updateCfg(videoView, buildConfig())
    }

    private fun effectiveDecode(): String = sessionDecode ?: PlayerKv.get(PlayerKvKeys.EXO_DECODE, "硬解码") // i18n: keep

    val livePlayerType: Int
        get() = if ("软解码" == effectiveDecode()) 1 else 0 // i18n: keep

    val livePlayerScale: Int
        get() = PlayerKv.get(PlayerKvKeys.LIVE_PLAY_SCALE, 0)

    fun changeLivePlayerType(
        videoView: MyVideoView,
        playerType: Int,
    ) {
        sessionDecode = if (playerType == 1) "软解码" else "硬解码" // i18n: keep
        PlayerHelper.updateCfg(videoView, buildConfig())
    }

    fun changeLivePlayerScale(
        videoView: MyVideoView,
        playerScale: Int,
    ) {
        videoView.setScreenScaleType(playerScale)
        PlayerKv.put(PlayerKvKeys.LIVE_PLAY_SCALE, playerScale)
    }

    private fun buildConfig(): JSONObject {
        val cfg = JSONObject()
        try {
            cfg.put("exo", effectiveDecode()) // i18n: keep
            cfg.put("pr", PlayerKv.get(PlayerKvKeys.PLAY_RENDER, 1))
            cfg.put("sc", PlayerKv.get(PlayerKvKeys.LIVE_PLAY_SCALE, 0))
        } catch (e: JSONException) {
            PlayerLog.e("LivePlayerManager", e)
        }
        return cfg
    }
}
