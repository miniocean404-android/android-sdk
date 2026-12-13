package com.miniocean404.sdk.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.PlayerKvKeys
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.PreloadCachePolicy
import com.miniocean404.sdk.player.PreloadManagerHolder
import com.miniocean404.sdk.player.port.PlayFetcher
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

public class PreloadCoordinator(
    private val playFetcher: PlayFetcher?,
) {
    public class Snapshot(
        @JvmField internal val context: Context,
        @JvmField internal val sourceKey: String,
        @JvmField internal val playFlag: String?,
        @JvmField internal val currentKey: String?,
        @JvmField internal val nextKey: String,
        @JvmField internal val nextUrl: String?,
        @JvmField internal val nextSubtitleKey: String,
        @JvmField internal val startSkipMs: Long,
        @JvmField internal val exoKernel: Boolean,
    )

    private class CachedEntry(
        val info: JSONObject,
        val at: Long,
    )

    private val handler = Handler(Looper.getMainLooper())
    private val evaluatePending = AtomicBoolean(false)

    private var requestToken: String? = null
    private var gaveUpKey: String? = null
    private var preloadedKey: String? = null
    private var activeSnapshot: Snapshot? = null
    private var bufferingCooldownUntil = 0L
    private var replayReadyPending = false

    private val cache = LinkedHashMap<String, CachedEntry>()

    private val bufferingYield =
        Runnable {
            PlayerLog.i("echo-preload-yield: sustained buffering")
            PreloadManagerHolder.clearAll()
            preloadedKey = null
            bufferingCooldownUntil = System.currentTimeMillis() + BUFFERING_COOLDOWN_MS
        }

    internal fun scheduleEvaluate(snapshot: Snapshot?) {
        if (snapshot == null || !PreloadManagerHolder.enabled()) {
            PlayerLog.i("echo-preload-skip: " + if (snapshot == null) "no next episode" else "switch off")
            return
        }
        handler.removeCallbacks(bufferingYield)
        postEvaluate(snapshot, EVALUATE_DELAY_MS)
    }

    private fun postEvaluate(
        snapshot: Snapshot,
        delayMs: Long,
    ) {
        if (!evaluatePending.compareAndSet(false, true)) return
        handler.postDelayed({
            evaluatePending.set(false)
            evaluate(snapshot)
        }, delayMs)
    }

    internal fun invalidate() {
        handler.removeCallbacksAndMessages(null)
        evaluatePending.set(false)
        replayReadyPending = false
        requestToken = null
        activeSnapshot = null
    }

    internal fun dropPreloadData() {
        preloadedKey = null
        PreloadManagerHolder.clearAll()
    }

    internal fun onMainPlayerBuffering() {
        if (!PreloadManagerHolder.enabled()) return
        bufferingCooldownUntil = System.currentTimeMillis() + BUFFERING_COOLDOWN_MS
        replayReadyPending = true
        handler.removeCallbacks(bufferingYield)
        handler.postDelayed(bufferingYield, BUFFERING_YIELD_MS)
    }

    internal fun destroy() {
        handler.removeCallbacksAndMessages(null)
        evaluatePending.set(false)
        replayReadyPending = false
        requestToken = null
        activeSnapshot = null
        clearCache()
        PreloadManagerHolder.release()
    }

    private fun evaluate(snapshot: Snapshot) {
        if (!PreloadManagerHolder.enabled()) return
        if (!snapshot.exoKernel) {
            PlayerLog.i("echo-preload-skip: non-exo kernel")
            return
        }
        if (replayReadyPending) {
            replayReadyPending = false
            if (snapshot.nextKey == preloadedKey) {
                PreloadManagerHolder.replayReadyIfCompleted()
            }
        }
        val cooldownRemain = bufferingCooldownUntil - System.currentTimeMillis()
        if (cooldownRemain > 0) {
            PlayerLog.i("echo-preload-skip: buffering cooldown, retry in " + cooldownRemain + "ms")
            postEvaluate(snapshot, cooldownRemain)
            return
        }
        if (snapshot.nextKey == snapshot.currentKey) return
        if (gaveUpKey != null && snapshot.currentKey == gaveUpKey) return
        if (snapshot.nextKey == preloadedKey) {
            PlayerLog.i("echo-preload-skip: already preloaded")
            return
        }
        if (preloadedKey != null) {
            dropPreloadData()
        }
        if (snapshot.nextKey == requestToken) {
            PlayerLog.i("echo-preload-skip: resolving in-flight")
            return
        }
        val nextUrl = requireNotNull(snapshot.nextUrl)
        activeSnapshot = snapshot
        requestToken = snapshot.nextKey + PRELOAD_KEY_SUFFIX
        PlayerLog.i("echo-preload-resolve: " + nextUrl)
        val vm = requireNotNull(playFetcher)
        vm.getPlayForPreload(
            snapshot.sourceKey,
            snapshot.playFlag,
            snapshot.nextKey + PRELOAD_KEY_SUFFIX,
            nextUrl,
            snapshot.nextSubtitleKey + PRELOAD_KEY_SUFFIX,
        )
    }

    internal suspend fun handlePreloadResult(info: JSONObject?) {
        val snapshot = activeSnapshot
        val token = requestToken
        requestToken = null
        if (snapshot == null || token == null) {
            PlayerLog.i("echo-preload-result-drop: no active snapshot (late result)")
            return
        }
        if (info == null || token != info.optString("proKey", "")) {
            PlayerLog.i("echo-preload-giveup: stale result, target=" + token)
            gaveUp(snapshot)
            return
        }
        val msg = info.optString("msg", "")
        val parse = info.optString("parse", "1") == "1"
        val jx = info.optString("jx", "0") == "1"
        val playUrl = info.optString("playUrl", "")
        val rawUrl = info.opt("url")
        val url =
            if (rawUrl is JSONArray) {
                rawUrl.toString()
            } else if (rawUrl == null) {
                ""
            } else {
                rawUrl.toString()
            }
        if (parse || jx || playUrl.isNotEmpty() || msg.isNotEmpty() ||
            url.isEmpty() ||
            url.startsWith("[") ||
            url.startsWith("data:application")
        ) {
            val reason =
                if (parse) {
                    "parse=1"
                } else if (jx) {
                    "jx=1"
                } else if (playUrl.isNotEmpty()) {
                    "playUrl=" + playUrl
                } else if (msg.isNotEmpty()) {
                    "msg=" + msg
                } else if (url.isEmpty()) {
                    "empty url"
                } else if (url.startsWith("[")) {
                    "array url"
                } else {
                    "data: url"
                }
            PlayerLog.i("echo-preload-giveup: " + reason)
            gaveUp(snapshot)
            return
        }
        if (isLocalProxyUrl(url)) {
            PlayerLog.i("echo-preload-giveup: local proxy url")
            gaveUp(snapshot)
            return
        }
        if (url.contains(".m3u8") &&
            PlayerKv.get(PlayerKvKeys.M3U8_PURIFY, false) &&
            !PlayerGateways.source().noAdByFlag(snapshot.playFlag)
        ) {
            PlayerLog.i("echo-preload-giveup: m3u8 purify on, url=" + url)
            gaveUp(snapshot)
            return
        }
        val headers = extractHeaders(info)
        var startPos = snapshot.startSkipMs
        if (!PlayerGateways.progress().isIncognito()) {
            try {
                val history = PlayerGateways.progress().readCacheHistory(snapshot.nextKey)
                var rec = 0L
                if (history is Long) {
                    rec = history
                } else if (history is String) {
                    rec = history.toLong()
                }
                startPos = maxOf(startPos, rec)
            } catch (ignored: Throwable) {
                PlayerLog.d("PreloadCoordinator", "read saved progress failed, use snapshot start")
            }
        }
        preloadedKey = snapshot.nextKey
        PlayerLog.i("echo-preload-resolve-ok: " + url)
        Preconnect.warm(url, headers)
        try {
            info.put("proKey", snapshot.nextKey)
            info.put("subtKey", snapshot.nextSubtitleKey)
        } catch (ignored: Throwable) {
            PlayerLog.d("PreloadCoordinator", "mark preload result keys failed")
        }
        putCache(snapshot.nextKey, info)
        PreloadManagerHolder.preload(snapshot.context, url, headers, startPos)
    }

    internal fun consumeResult(realKey: String?): JSONObject? {
        if (realKey == null) return null
        if (!PreloadManagerHolder.enabled()) {
            if (cache.isNotEmpty()) cache.clear()
            return null
        }
        val entry = cache.remove(realKey) ?: return null
        if (PreloadCachePolicy.isExpired(System.currentTimeMillis(), entry.at)) {
            PlayerLog.i("echo-preload-cache-expired: " + realKey)
            return null
        }
        PlayerLog.i("echo-preload-cache-hit: " + realKey + " size=" + cache.size)
        return entry.info
    }

    private fun clearCache() {
        cache.clear()
    }

    private fun putCache(
        key: String,
        info: JSONObject,
    ) {
        val now = System.currentTimeMillis()
        val entries = cache.entries.iterator()
        while (entries.hasNext()) {
            if (PreloadCachePolicy.isExpired(now, entries.next().value.at)) entries.remove()
        }
        cache[key] = CachedEntry(info, now)
        val keys = cache.keys.iterator()
        while (PreloadCachePolicy.sizeExceeded(cache.size) && keys.hasNext()) {
            keys.next()
            keys.remove()
        }
        PlayerLog.i("echo-preload-cache-put: " + key + " size=" + cache.size)
    }

    private fun gaveUp(snapshot: Snapshot) {
        gaveUpKey = snapshot.currentKey
    }

    internal companion object {
        private const val EVALUATE_DELAY_MS = 2000L

        private const val BUFFERING_YIELD_MS = 4000L
        private const val BUFFERING_COOLDOWN_MS = 5_000L
        private const val PRELOAD_KEY_SUFFIX = "-preload"

        private fun isLocalProxyUrl(url: String): Boolean =
            url.startsWith("http://127.0.0.1") || url.startsWith("https://127.0.0.1") ||
                url.startsWith("http://localhost") || url.startsWith("https://localhost")

        private fun extractHeaders(info: JSONObject): HashMap<String, String>? = PlayResultHeaders.extractPlayHeaders(info)
    }
}
