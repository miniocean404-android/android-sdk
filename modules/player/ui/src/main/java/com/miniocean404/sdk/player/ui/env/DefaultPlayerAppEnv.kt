package com.miniocean404.sdk.player.ui.env

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerHelper
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.model.ParseOption
import com.miniocean404.sdk.player.model.SourceInfo
import com.miniocean404.sdk.player.port.DanmakuGateway
import com.miniocean404.sdk.player.ui.cast.CAST_LOCAL_NETWORK_PERMISSION
import com.miniocean404.sdk.player.ui.cast.CastMediaPublisher
import com.miniocean404.sdk.player.ui.cast.DLNACastManager
import com.miniocean404.sdk.player.ui.cast.hasCastLocalNetworkPermission
import com.miniocean404.sdk.player.ui.danmu.DanmakuApi
import com.miniocean404.sdk.player.ui.model.CastDevice
import com.miniocean404.sdk.player.ui.model.CastVideo
import com.miniocean404.sdk.player.ui.model.DanmuSearchResult
import com.miniocean404.sdk.player.ui.model.Subtitle
import com.miniocean404.sdk.player.ui.subtitle.SubtitleSearchClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Authenticator
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.ProxySelector

/** 原版播放器需要的在线字幕、弹幕及 DLNA 环境；业务页面只负责选择媒体。 */
public class DefaultPlayerAppEnv(
    private val context: Context,
    private val httpClient: OkHttpClient,
    override val castMediaPublisher: CastMediaPublisher?,
    override val shareAuthority: String?,
) : PlayerAppEnv,
    DanmakuGateway {
    public constructor(context: Context, httpClient: OkHttpClient) : this(context, httpClient, null)

    public constructor(
        context: Context,
        httpClient: OkHttpClient,
        castMediaPublisher: CastMediaPublisher?,
    ) : this(context, httpClient, castMediaPublisher, null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val subtitles = SubtitleSearchClient()

    override fun parseOptions(): List<ParseOption> = PlayerGateways.source().parseOptions()

    override fun setDefaultParse(option: ParseOption) {
        require(option in parseOptions()) { "解析源不存在：$option" }
        PlayerKv.put("default_parse", option.toString())
    }

    override fun danmakuSearchAvailable(): Boolean = true

    override fun searchDanmakuList(
        word: String,
        episode: String,
        callback: PlayerAppEnv.DanmakuListCallback,
    ) {
        scope.launch {
            try {
                callback.onSuccess(DanmakuApi.searchList(word, episode))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                callback.onError("弹幕搜索失败：${e.message}")
            }
        }
    }

    override fun loadDanmakuResult(
        result: DanmuSearchResult?,
        callback: PlayerAppEnv.DanmakuResultCallback,
    ) {
        scope.launch {
            try {
                callback.onSuccess(DanmakuApi.loadSearchResult(result))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                callback.onError("弹幕加载失败：${e.message}")
            }
        }
    }

    override fun cancelDanmakuSearch(): Unit = DanmakuApi.cancel()

    override fun canSearch(source: SourceInfo?): Boolean = DanmakuApi.canSearch(source)

    override fun search(
        vodName: String,
        seriesName: String,
        callback: DanmakuGateway.SearchCallback,
    ) {
        scope.launch {
            val result = DanmakuApi.search(vodName, seriesName)
            if (result.isNullOrBlank()) callback.onNotFound() else callback.onFound(result)
        }
    }

    override fun cancelSearch(): Unit = cancelDanmakuSearch()

    override fun isCastPermissionGranted(context: Context): Boolean = hasCastLocalNetworkPermission(context)

    override fun requestCastPermission(
        activity: Activity,
        autoRequest: Boolean,
        onResult: (Boolean) -> Unit,
    ) {
        if (isCastPermissionGranted(activity)) {
            onResult(true)
            return
        }
        require(activity is ComponentActivity) { "投屏权限申请需要 ComponentActivity 宿主" }
        lateinit var launcher: ActivityResultLauncher<String>
        launcher =
            activity.activityResultRegistry.register(
                "avbox_cast_permission_${System.nanoTime()}",
                ActivityResultContracts.RequestPermission(),
            ) { granted ->
                launcher.unregister()
                onResult(granted)
            }
        launcher.launch(CAST_LOCAL_NETWORK_PERMISSION)
    }

    override fun startCastDiscovery(
        context: Context,
        onDevice: (CastDevice) -> Unit,
    ): PlayerAppEnv.CastDiscoveryHandle {
        check(isCastPermissionGranted(context)) { "发现投屏设备前需要局域网权限" }
        val manager = DLNACastManager.get()
        val collector = scope.launch { manager.devices.collect { devices -> devices.forEach(onDevice) } }
        manager.init(context)
        return object : PlayerAppEnv.CastDiscoveryHandle {
            override fun stop(context: Context) {
                collector.cancel()
                manager.release(context)
            }
        }
    }

    override fun castTo(
        device: CastDevice,
        video: CastVideo,
        onResult: (Boolean, String?) -> Unit,
    ) {
        DLNACastManager.get().startVideo(context, device, video, castMediaPublisher) { error ->
            onResult(error == null, error)
        }
    }

    override fun invalidateExternalPlayers(): Unit = PlayerHelper.invalidatePlayersExistInfo()

    override fun stopExternalPlayers(): Unit = Unit

    override fun searchSubtitles(
        word: String,
        page: Int,
    ): Unit = subtitles.searchResult(word, page)

    override fun loadSubtitleZipContents(item: Subtitle): Unit = subtitles.searchResultSubtitleUrls(item)

    override fun resolveSubtitleUrl(
        item: Subtitle,
        onResolved: (Subtitle) -> Unit,
    ) {
        subtitles.getSubtitleUrl(item, { resolved -> onResolved(resolved) }, {
            scope.launch { Toast.makeText(context, "字幕下载地址解析失败，请重新选择字幕", Toast.LENGTH_LONG).show() }
        })
    }

    override fun pickEpisodeSubtitle(
        releaseUrl: String,
        episodeName: String,
        fileNameHint: String?,
        onPicked: (Subtitle?) -> Unit,
        onFailed: () -> Unit,
    ) {
        subtitles.pickEpisodeSubtitle(releaseUrl, episodeName, fileNameHint, { onPicked(it) }, onFailed)
    }

    override fun onSubtitleResults(callback: (SubtitleSearchPage?) -> Unit): Runnable {
        val collector = scope.launch { subtitles.searchResult.collect { result -> callback(result) } }
        return Runnable { collector.cancel() }
    }

    override fun readLocalFile(path: String): String = File(path).readText()

    override fun baseHttpClient(): OkHttpClient = httpClient

    override fun proxySelector(): ProxySelector? = httpClient.proxySelector

    override fun proxyAuthenticator(): Authenticator = httpClient.proxyAuthenticator

    override fun appCacheDir(): File = context.cacheDir

    override suspend fun saveSubtitleCache(
        key: String,
        value: Any?,
    ) {
        require(value is String) { "字幕缓存必须保存文件路径或内联字幕" }
        PlayerKv.put("avbox_subtitle_$key", value)
    }

    override suspend fun httpGetRaw(
        url: String,
        headers: Map<String, String>,
    ): PlayerAppEnv.RawHttpPayload {
        val request =
            Request
                .Builder()
                .url(url)
                .apply { headers.forEach { (name, value) -> header(name, value) } }
                .build()
        return PlayerHttp.await(httpClient.newCall(request)).use { response ->
            val bytes = response.body.bytes()
            if (!response.isSuccessful) {
                throw IOException(
                    "字幕或弹幕请求失败：HTTP ${response.code}，地址：$url，响应：${bytes.toString(Charsets.UTF_8).take(512)}",
                )
            }
            PlayerAppEnv.RawHttpPayload(bytes, response.headers.toMultimap())
        }
    }
}
