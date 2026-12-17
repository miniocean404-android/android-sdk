package com.miniocean404.sdk.player.engine

import android.content.Context
import android.os.SystemClock
import android.os.Trace
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.miniocean404.sdk.player.PlayerEnv
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.PlayerKvKeys
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.PlayerSdk
import java.io.File

public object PlayerCache {
    private const val DEFAULT_SIZE_BYTES = 512L * 1024 * 1024

    private const val CACHE_DIR_NAME = "exo-video-cache"

    @Volatile
    private var sharedCache: Cache? = null

    @Volatile
    private var sharedCacheSizeBytes: Long = DEFAULT_SIZE_BYTES

    @Volatile
    private var sizeExplicit = false

    @JvmStatic
    public fun getSharedCache(context: Context): Cache {
        val existing = sharedCache
        if (existing != null) return existing
        synchronized(PlayerCache::class.java) {
            sharedCache?.let { return it }
            ensureSizeFromConfig()
            val appContext = context.applicationContext
            val cacheDirectory = PlayerSdk.playbackConfig?.cacheDirectory?.invoke() ?: File(externalCacheDir(appContext), CACHE_DIR_NAME)
            Trace.beginSection("playerCache:buildSimpleCache")
            val created =
                try {
                    SimpleCache(
                        cacheDirectory,
                        LeastRecentlyUsedCacheEvictor(sharedCacheSizeBytes),
                        StandaloneDatabaseProvider(appContext),
                    )
                } finally {
                    Trace.endSection()
                }
            sharedCache = created
            return created
        }
    }

    @JvmStatic
    internal fun warmup(context: Context) {
        val start = SystemClock.elapsedRealtime()
        try {
            getSharedCache(context)
            if (PlayerEnv.debug) {
                PlayerLog.i("echo-playercache-warmup dt=" + (SystemClock.elapsedRealtime() - start) + "ms")
            }
        } catch (th: Throwable) {
            PlayerLog.e("PlayerCache", th)
        }
    }

    @JvmStatic
    public fun setSharedCacheSizeBytes(bytes: Long) {
        if (bytes > 0) {
            sharedCacheSizeBytes = bytes
            sizeExplicit = true
        }
    }

    private fun ensureSizeFromConfig() {
        if (sizeExplicit) return
        val mb = maxOf(128, PlayerKv.get(PlayerKvKeys.EXO_CACHE_SIZE_MB, PlayerKvKeys.EXO_CACHE_SIZE_MB_DEFAULT))
        sharedCacheSizeBytes = mb * 1024L * 1024L
    }

    private fun externalCacheDir(context: Context): File = context.externalCacheDir ?: context.cacheDir
}
