package com.miniocean404.sdk.player

import android.text.TextUtils
import android.util.Base64
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerHelper
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.R
import com.miniocean404.sdk.player.engine.MediaSources
import com.miniocean404.sdk.player.engine.iso.headerValue
import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.PlaybackMedia
import com.miniocean404.sdk.player.port.DanmakuGateway
import com.miniocean404.sdk.player.port.PlayFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.Locale

internal class PlaybackFetch(
    private val controller: PlaybackController,
) {
    private var playFetcher: PlayFetcher? = null
    private var collectJob: Job? = null
    private var danmuMatch: DanmuMatch? = null

    private class DanmuMatch(
        val progressKey: String?,
        val playbackKey: String?,
        val source: String,
    ) {
        var needsSearch = source.isEmpty()
    }

    fun init() {
        val fetcher = PlayerGateways.source().newPlayFetcher()
        playFetcher = fetcher
        collectJob =
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
                fetcher.playResults.collect { info -> handlePlayResult(info) }
            }
    }

    fun release() {
        collectJob?.cancel()
        collectJob = null
        danmuMatch = null
    }

    fun deliver(info: JSONObject?) {
        if (collectJob?.isActive != true) return
        handlePlayResult(info)
    }

    fun sourceFetcher(): PlayFetcher? = playFetcher

    fun cancelPlayRequest() {
        playFetcher?.cancelPlayRequest()
    }

    private fun handlePlayResult(info: JSONObject?) {
        val prepareOnly = controller.isCastPrepareOnly()
        if (info == null) {
            if (!prepareOnly) controller.publishQuality(null)
        }
        if (info != null) {
            try {
                if (controller.isStalePlayResult(info)) {
                    PlayerLog.i("echo-ignore stale play result")
                    return
                }
                val view = controller.viewBridge()
                if (view != null && controller.isSwitchStopPending()) {
                    PlayerLog.i("echo-ignore play result while source switching")
                    return
                }
                controller.cancelResolvePlayUrlTimeout()
                if (!prepareOnly) controller.publishQuality(info)
                controller.setWebPlayUrl(null)
                controller.setProgressKey(info.opt("proKey") as? String)
                val parse = info.optString("parse", "1") == "1"
                val jx = info.optString("jx", "0") == "1"
                controller.setPlaySubtitle(info.optString("subt", ""))
                controller.setPlayLyric(info.optString("lyric", ""))
                controller.setLyricCacheKey(info.opt("lyricKey") as? String)
                if (TextUtils.isEmpty(controller.lyricCacheKey()) && !TextUtils.isEmpty(controller.progressKey())) {
                    controller.setLyricCacheKey(controller.progressKey() + "-lyric")
                }
                val lyrics = info.optJSONArray("lyrics")
                if (lyrics != null && lyrics.length() > 0) {
                    controller.setPlayLyric(getSubtitleUrl(lyrics.optJSONObject(0)))
                }
                val subtitles = info.optJSONArray("subs")
                if (subtitles != null) {
                    for (i in 0 until subtitles.length()) {
                        val obj = subtitles.optJSONObject(i) ?: continue
                        val url = getSubtitleUrl(obj)
                        val name = obj.optString("name", "")
                        if (isLyricSubtitle(name)) {
                            if (TextUtils.isEmpty(controller.playLyric())) controller.setPlayLyric(url)
                        } else if (TextUtils.isEmpty(controller.playSubtitle())) {
                            controller.setPlaySubtitle(url)
                        }
                    }
                }
                controller.setSubtitleCacheKey(info.opt("subtKey") as? String)
                val lyricPick = controller.playLyric()
                PlayerLog.i(
                    "echo-lyric pick: " +
                        if (lyricPick.isNullOrEmpty()) {
                            "none"
                        } else if (lyricPick.startsWith("data:")) {
                            "inline len=" + lyricPick.length
                        } else {
                            lyricPick
                        },
                )
                val playUrl = info.optString("playUrl", "")
                val flag = info.optString("flag")
                val rawUrl = info.opt("url")
                var url = if (rawUrl is JSONArray) rawUrl.toString() else rawUrl?.toString() ?: "null"
                if (url.startsWith("[") && view != null) {
                    url = view.firstUrlByArray(url)
                }
                var artwork = info.optString("artwork", "")
                if (TextUtils.isEmpty(artwork)) artwork = info.optString("cover", "")
                val vod = controller.vod()
                if (TextUtils.isEmpty(artwork) && !TextUtils.isEmpty(controller.playLyric()) && vod != null) {
                    artwork = vod.pic ?: ""
                }
                controller.setCurrentArtwork(artwork)
                if (view != null) view.setArtwork(artwork)
                val msg = info.optString("msg", "")
                if (!TextUtils.isEmpty(msg)) {
                    controller.handleResolvePlayUrlFailed(msg)
                    return
                }
                val iso = MediaSources.isIsoFormat(info.optString("format", "")) || MediaSources.isIsoUri(url)
                if (iso) PlayerLog.i("echo-iso-play: format=" + info.optString("format", ""))
                controller.setUserPickedLine(false)
                val danmaku = info.optString("danmaku", "").trim { it <= ' ' }
                controller.setWebUserAgent(null)
                controller.setWebHeaderMap(null)
                val extracted = PlaybackController.extractHeaders(info)
                val headers = if (iso) MediaSources.withIsoHeader(extracted) else extracted
                if (headers != null) {
                    controller.setWebHeaderMap(headers)
                    val ua = PlaybackController.headerValue(headers, "user-agent")
                    controller.setWebUserAgent(if (ua == null) null else ua.trim { it <= ' ' })
                }
                if (parse || jx) {
                    val userJxList = (playUrl.isEmpty() && (PlayerGateways.source().vipParseFlags() ?: emptyList()).contains(flag)) || jx
                    controller.initParse(flag, userJxList, playUrl, url)
                } else {
                    if (view != null) view.showParse(false)
                    if (view != null) controller.playUrl(playUrl + url, headers)
                }
                resolveDanmuSource(danmaku)
            } catch (th: Throwable) {
                controller.handleResolvePlayUrlFailed(PlaybackController.str(R.string.sdk_player_player_get_info_error))
            }
        } else {
            controller.handleResolvePlayUrlFailed(PlaybackController.str(R.string.sdk_player_player_get_info_error))
        }
    }

    private fun getSubtitleUrl(obj: JSONObject?): String {
        if (obj == null) return ""
        val format = obj.optString("format", "")
        val name = obj.optString("name", PlaybackController.str(R.string.sdk_player_player_menu_subtitle))
        var ext = ".srt"
        if ("text/x-ssa" == format) {
            ext = ".ass"
        } else if ("text/vtt" == format) {
            ext = ".vtt"
        } else if ("text/lrc" == format) {
            ext = ".lrc"
        }
        val filename = name + if (name.lowercase(Locale.ROOT).endsWith(ext)) "" else ext
        var url = obj.optString("url", "")
        val data = obj.optString("data", "")
        if (!TextUtils.isEmpty(data) && (TextUtils.isEmpty(url) || PlayerHelper.isLocalProxyUrl(url))) {
            url = "data:text/plain;base64," + Base64.encodeToString(data.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val view = controller.viewBridge()
            return if (view == null) url else "$url#" + view.encodeUrl(filename)
        }
        if (TextUtils.isEmpty(url) || hasExtension(url)) return url
        val view = controller.viewBridge()
        return if (view == null) url else "$url#" + view.encodeUrl(filename)
    }

    private fun isLyricSubtitle(name: String?): Boolean {
        if (name.isNullOrEmpty()) return false
        val value = name.lowercase(Locale.ROOT)
        return value.contains("lyric") || value.contains("lrc") || name.contains("歌词") // i18n: keep
    }

    internal fun resolveDanmuSource(source: String) {
        val match = DanmuMatch(controller.progressKey(), controller.currentSession()?.playbackKey(), source)
        danmuMatch = match
        if (source.isEmpty()) {
            checkDanmu("", null)
            resumeDanmuSearch()
        } else {
            checkDanmu(source) {
                if (!isCurrentDanmuMatch(match)) return@checkDanmu
                match.needsSearch = true
                resumeDanmuSearch()
            }
        }
    }

    internal fun resumeDanmuSearch() {
        val match = danmuMatch ?: return
        if (!match.needsSearch || !isCurrentDanmuMatch(match)) return
        val vod = controller.vod() ?: return
        val gateway = PlayerGateways.danmaku()
        if (!gateway.canSearch(controller.source())) return
        val series = controller.currentSeries(vod.playFlag, vod.playIndex)
        match.needsSearch = false
        gateway.search(
            vod.name,
            series?.name.orEmpty(),
            object : DanmakuGateway.SearchCallback {
                override fun onFound(url: String) = applySearchResult(url)

                override fun onNotFound() = applySearchResult("")

                private fun applySearchResult(result: String) {
                    // A source picked during the search owns the current timeline.
                    if (isCurrentDanmuMatch(match)) checkDanmu(result, null)
                }
            },
        )
    }

    private fun isCurrentDanmuMatch(match: DanmuMatch): Boolean =
        danmuMatch === match &&
            match.progressKey == controller.progressKey() &&
            match.playbackKey == controller.currentSession()?.playbackKey() &&
            match.source == controller.playDanmu().orEmpty()

    private fun hasExtension(path: String): Boolean {
        val lastDotIndex = path.lastIndexOf(".")
        val lastSlashIndex = Math.max(path.lastIndexOf("/"), path.lastIndexOf("\\"))
        return lastDotIndex > lastSlashIndex && lastDotIndex < path.length - 1
    }

    private fun checkDanmu(
        danmaku: String,
        onFailed: Runnable?,
    ) {
        controller.viewBridge()?.checkDanmu(danmaku, onFailed)
    }
}
