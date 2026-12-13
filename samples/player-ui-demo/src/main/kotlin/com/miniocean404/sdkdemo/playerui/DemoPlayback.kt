package com.miniocean404.sdkdemo.playerui

import android.content.Context
import android.net.Uri
import com.miniocean404.sdk.player.PlaybackSession
import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.ParseOption
import com.miniocean404.sdk.player.model.PlaybackMedia
import com.miniocean404.sdk.player.model.SourceInfo
import com.miniocean404.sdk.player.port.PlayFetcher
import com.miniocean404.sdk.player.port.ProgressGateway
import com.miniocean404.sdk.player.port.SourceGateway
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import org.json.JSONObject
import java.io.File

private const val DEMO_SOURCE = "demo"

internal data class DemoLibrary(
    val video: List<MediaEpisode>,
    val audio: List<MediaEpisode>,
    val subtitle: Uri,
    val danmaku: String,
)

/** 将样例视频保存在宿主目录，供播放器按本地文件播放及导出。须在 IO 线程调用。 */
internal fun demoLibrary(context: Context): DemoLibrary {
    val directory = File(context.cacheDir, "demo-media")
    check(directory.isDirectory || directory.mkdirs()) { "无法创建样例媒体目录：$directory" }

    fun copyAsset(name: String): Uri {
        val destination = File(directory, name)
        context.assets.open(name).use { input -> destination.outputStream().use { input.copyTo(it) } }
        return Uri.fromFile(destination)
    }

    return DemoLibrary(
        video =
            listOf(
                MediaEpisode(context.getString(R.string.player_ui_demo_video_pattern), copyAsset("player-test-pattern.mp4").toString()),
                MediaEpisode(
                    context.getString(R.string.player_ui_demo_video_embedded),
                    copyAsset("player-test-embedded-cues.mp4").toString(),
                ),
            ),
        audio =
            listOf(
                MediaEpisode(context.getString(R.string.player_ui_demo_audio_first), "asset:///player-test-japanese.m4a"),
                MediaEpisode(context.getString(R.string.player_ui_demo_audio_second), "asset:///player-test-english.m4a"),
            ),
        subtitle = copyAsset("baseline-cues.srt"),
        danmaku =
            context.assets
                .open("player-danmu-render.xml")
                .bufferedReader()
                .use { it.readText() },
    )
}

internal fun demoSession(
    episodes: List<MediaEpisode>,
    index: Int,
    title: String,
): PlaybackSession {
    val media =
        PlaybackMedia(
            id = title,
            name = title,
            pic = null,
            playFlag = DEMO_SOURCE,
            playIndex = index,
            sourceKey = DEMO_SOURCE,
            series = mapOf(DEMO_SOURCE to episodes),
            playNote = "",
            playerCfg = "",
        )
    return PlaybackSession(media, DEMO_SOURCE, true)
}

/** 样例只解析本地直链，按播放和预加载的原入口交付结果。 */
internal object DemoSource : SourceGateway {
    override fun source(key: String): SourceInfo? = if (key == DEMO_SOURCE) SourceInfo(key, key, 0, false, 2, 15, null) else null

    override fun newPlayFetcher(): PlayFetcher = DemoFetcher()

    override fun parseOptions(): List<ParseOption> = emptyList()

    override fun saveCurrentSourceKey(key: String) = Unit

    override fun clearCurrentSourceKey() = Unit

    override fun vipParseFlags(): List<String> = emptyList()

    override fun noAdByFlag(flag: String?): Boolean = false

    override fun checkReplaceProxy(url: String): String = url

    override fun localProxyAddress(loopback: Boolean): String = ""

    override suspend fun fetchText(
        url: String,
        headers: Map<String, String>,
    ): String = unavailable()

    override fun putM3u8Content(content: String): String = unavailable()

    override fun publishDashData(base64: String): Unit = unavailable()

    override fun hostScriptFor(url: String): String = ""

    override fun defaultParse(): ParseOption? = null

    override fun jsonExt(
        key: String,
        jxs: LinkedHashMap<String, String>,
        url: String,
    ): JSONObject = unavailable()

    override fun jsonExtMix(
        flag: String,
        key: String,
        name: String,
        jxs: LinkedHashMap<String, HashMap<String, String>>,
        url: String,
    ): JSONObject = unavailable()

    override fun superParseBuildTargets(
        jxs: LinkedHashMap<String, HashMap<String, String>>,
        flag: String,
    ): Nothing = unavailable()

    override fun superParse(
        jxs: LinkedHashMap<String, HashMap<String, String>>,
        flag: String,
        webUrl: String,
        targets: Any?,
    ): JSONObject = unavailable()

    override fun superParseJsonJx(
        targets: Any?,
        webUrl: String,
    ): JSONObject = unavailable()

    override fun isVideoForParse(
        source: SourceInfo?,
        webUrl: String,
        url: String,
    ): Boolean = false

    override fun stopSuperParse() = Unit

    override fun isFilterForParse(
        webUrl: String,
        url: String,
    ): Boolean = false

    override fun isHeaderSendable(
        key: String,
        value: String,
    ): Boolean = true

    override fun adHostsRegex(): HashMap<String, ArrayList<String>> = hashMapOf()

    private fun unavailable(): Nothing = error("本地样例只提供固定媒体文件，无法解析网页或代理播放列表。")
}

private class DemoFetcher : PlayFetcher {
    private val play = Channel<JSONObject?>(Channel.BUFFERED)
    private val preload = Channel<JSONObject?>(Channel.BUFFERED)
    override val playResults = play.receiveAsFlow()
    override val preloadResults = preload.receiveAsFlow()

    override fun getPlay(
        sourceKey: String?,
        flag: String?,
        progressKey: String?,
        url: String?,
        subtitleCacheKey: String?,
    ) {
        play.trySend(result(flag, progressKey, url, subtitleCacheKey)).getOrThrow()
    }

    override fun getPlayForPreload(
        sourceKey: String?,
        playFlag: String?,
        progressKey: String?,
        url: String?,
        subtitleKey: String?,
    ) {
        preload.trySend(result(playFlag, progressKey, url, subtitleKey)).getOrThrow()
    }

    override fun cancelPlayRequest() {
        while (play.tryReceive().isSuccess) {
            // 取消的线路结果必须在下一次请求前清空。
        }
    }

    private fun result(
        flag: String?,
        progressKey: String?,
        url: String?,
        subtitleKey: String?,
    ): JSONObject =
        JSONObject()
            .put("parse", 0)
            .put("jx", 0)
            .put("flag", flag)
            .put("proKey", progressKey)
            .put("key", requireNotNull(url) { "缺少样例媒体地址：$progressKey" })
            .put("url", url)
            .put("subtKey", subtitleKey)
}

/** 样例每次从片头播放，进度网关只提供当前片库的选集顺序。 */
internal object DemoProgress : ProgressGateway {
    override fun ownerOf(media: PlaybackMedia?): String? = media?.id

    override fun canRecord(progressKey: String?): Boolean = false

    override fun save(
        owner: String?,
        progressKey: String?,
        positionMs: Long,
        durationMs: Long,
    ): Boolean = false

    override fun onPlayStart(progressKey: String?) = Unit

    override fun clear(
        owner: String?,
        progressKey: String?,
        discard: Boolean,
    ) = Unit

    override fun inherit(
        owner: String?,
        fromKey: String?,
        toKey: String?,
        positionMs: Long,
    ) = Unit

    override fun isIncognito(): Boolean = true

    override fun touchHistory(
        sourceKey: String?,
        media: PlaybackMedia?,
    ) = Unit

    override fun savePlayerConfig(
        media: PlaybackMedia,
        config: String,
    ) = Unit

    override fun lineFlagsInDisplayOrder(media: PlaybackMedia?): List<String> =
        media
            ?.series
            ?.keys
            .orEmpty()
            .filterNotNull()

    override fun lineFlagIndex(
        lineFlags: List<String>?,
        currentFlag: String?,
    ): Int = lineFlags.orEmpty().indexOf(currentFlag)

    override fun sameEpisodeIndex(
        current: MediaEpisode?,
        target: List<MediaEpisode>?,
        fallbackIndex: Int,
    ): Int = fallbackIndex

    override suspend fun readCache(urlKey: String): Nothing? = null

    override suspend fun readCacheHistory(progressKey: String): Nothing? = null

    override suspend fun deleteCache(key: String) = Unit

    override fun onEpisodeStart(media: PlaybackMedia?) = Unit

    override fun onProgress(
        media: PlaybackMedia?,
        positionMs: Int,
        durationMs: Int,
    ) = Unit

    override fun flushHistory(
        media: PlaybackMedia?,
        positionMs: Int,
        durationMs: Int,
    ): Boolean = false

    override fun markFinished(media: PlaybackMedia?) = Unit
}
