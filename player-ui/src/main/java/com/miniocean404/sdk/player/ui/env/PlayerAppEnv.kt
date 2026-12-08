package com.miniocean404.sdk.player.ui.env

import android.app.Activity
import android.content.Context
import com.miniocean404.sdk.player.model.ParseOption
import com.miniocean404.sdk.player.ui.cast.CastMediaPublisher
import com.miniocean404.sdk.player.ui.model.CastDevice
import com.miniocean404.sdk.player.ui.model.CastVideo
import com.miniocean404.sdk.player.ui.model.DanmuSearchResult
import com.miniocean404.sdk.player.ui.model.Subtitle
import okhttp3.Authenticator
import okhttp3.OkHttpClient
import java.net.ProxySelector

public interface PlayerAppEnv {
    /**
     * 宿主 FileProvider 的 authority，对应 cacheDir 下的 player-video-share/ 与 player-image-share/。
     * 传 null 时，播放器仍可分享远程链接及已有授权的 content URI。
     */
    public val shareAuthority: String?
        get() = null

    public fun parseOptions(): List<ParseOption>

    public fun setDefaultParse(option: ParseOption)

    public fun danmakuSearchAvailable(): Boolean

    public fun searchDanmakuList(
        word: String,
        episode: String,
        callback: DanmakuListCallback,
    )

    public fun loadDanmakuResult(
        result: DanmuSearchResult?,
        callback: DanmakuResultCallback,
    )

    public fun cancelDanmakuSearch()

    public val castMediaPublisher: CastMediaPublisher? get() = null

    public fun isCastPermissionGranted(context: Context): Boolean

    public fun requestCastPermission(
        activity: Activity,
        autoRequest: Boolean,
        onResult: (Boolean) -> Unit,
    )

    public fun startCastDiscovery(
        context: Context,
        onDevice: (CastDevice) -> Unit,
    ): CastDiscoveryHandle

    public fun castTo(
        device: CastDevice,
        video: CastVideo,
        onResult: (Boolean, String?) -> Unit,
    )

    public fun invalidateExternalPlayers()

    public fun stopExternalPlayers()

    public fun searchSubtitles(
        word: String,
        page: Int,
    )

    public fun loadSubtitleZipContents(item: Subtitle)

    public fun resolveSubtitleUrl(
        item: Subtitle,
        onResolved: (Subtitle) -> Unit,
    )

    public fun pickEpisodeSubtitle(
        releaseUrl: String,
        episodeName: String,
        fileNameHint: String?,
        onPicked: (Subtitle?) -> Unit,
        onFailed: () -> Unit,
    )

    public fun onSubtitleResults(callback: (SubtitleSearchPage?) -> Unit): Runnable

    public fun readLocalFile(path: String): String

    public fun baseHttpClient(): OkHttpClient?

    public fun proxySelector(): ProxySelector?

    public fun proxyAuthenticator(): Authenticator?

    public fun appCacheDir(): java.io.File

    public suspend fun saveSubtitleCache(
        key: String,
        value: Any?,
    )

    public suspend fun httpGetRaw(
        url: String,
        headers: Map<String, String>,
    ): RawHttpPayload

    public class RawHttpPayload(
        public val bytes: ByteArray,
        public val headers: Map<String, List<String>>,
    )

    public interface DanmakuListCallback {
        public fun onSuccess(list: List<DanmuSearchResult>?)

        public fun onError(message: String?)
    }

    public interface DanmakuResultCallback {
        public fun onSuccess(danmu: String?)

        public fun onError(message: String?)
    }

    public interface CastDiscoveryHandle {
        public fun stop(context: Context)
    }
}

public data class SubtitleSearchPage(
    public val subtitleList: List<Subtitle>?,
    public val isZip: Boolean? = null,
    public val isNew: Boolean? = null,
)

public object PlayerAppEnvHolder {
    @Volatile
    public var impl: PlayerAppEnv? = null

    internal fun get(): PlayerAppEnv {
        val env = impl
        requireNotNull(env) { "PlayerAppEnv not bound" }
        return env
    }
}
