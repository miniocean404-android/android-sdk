package com.miniocean404.sdk.player.ui.cast

import android.net.Uri
import com.miniocean404.sdk.player.ui.model.CastVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.InetAddress

/** 发布用户已选中的媒体。address 为发现本次接收端时使用的手机网卡地址。 */
public fun interface CastMediaPublisher {
    /** 在 IO 线程调用。失败时抛出 IOException 或 SecurityException，并回收已分配资源。 */
    public fun publish(
        uri: Uri,
        address: InetAddress,
    ): CastMediaPublication
}

/** 当前远端会话可使用的 HTTP/HTTPS 地址。close 可重复调用，须使地址失效。 */
public interface CastMediaPublication : AutoCloseable {
    public val url: String

    public override fun close()
}

internal fun isRemoteCastMedia(url: String): Boolean =
    url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

internal fun isLocalCastMedia(url: String): Boolean =
    url.startsWith('/') || url.startsWith("content://", ignoreCase = true) || url.startsWith("file://", ignoreCase = true)

internal class CastMediaSessions {
    private val lock = Mutex()

    suspend fun withVideo(
        video: CastVideo,
        address: InetAddress?,
        publisher: CastMediaPublisher?,
        cast: suspend (CastVideo, Uri?) -> Unit,
    ) {
        // 换设备时等旧 URL 完全回收，才允许新会话发布或发起控制命令。
        lock.withLock {
            if (isRemoteCastMedia(video.url)) {
                cast(video, null)
                return@withLock
            }
            if (!isLocalCastMedia(video.url)) throw IOException("投屏不支持此视频地址类型")
            if (publisher == null) throw IOException("当前播放器不支持投屏本地视频")
            if (address == null) throw IOException("找不到接收端所在的局域网接口")
            val uri = if (video.url.startsWith('/')) Uri.fromFile(File(video.url)) else Uri.parse(video.url).normalizeScheme()
            var publication: CastMediaPublication? = null
            try {
                // 在 IO 块内记录所有权，即使取消发生在结果回到主线程之前也能关闭发布。
                withContext(Dispatchers.IO) { publication = publisher.publish(uri, address) }
                val url = checkNotNull(publication).url
                if (!isRemoteCastMedia(url)) throw IOException("本地视频发布没有返回可访问的 HTTP 地址")
                cast(CastVideo(url, video.name, null, video.position), uri)
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { publication?.close() }
            }
        }
    }
}
