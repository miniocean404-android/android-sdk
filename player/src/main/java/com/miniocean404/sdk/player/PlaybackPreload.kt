package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.PreloadManagerHolder
import com.miniocean404.sdk.player.port.PlayFetcher
import com.miniocean404.sdk.player.state.PlayState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject

internal class PlaybackPreload(
    private val host: Host,
) {
    internal interface Host {
        fun view(): PlaybackViewBridge?

        fun playFetcher(): PlayFetcher?

        fun ensureFetch()

        fun onPreloadedResult(info: JSONObject?)
    }

    private var preloadCoordinator: PreloadCoordinator? = null
    private var preloadReadyListener: PreloadManagerHolder.ReadyListener? = null
    private var collectJob: Job? = null

    fun init() {
        if (host.playFetcher() == null) host.ensureFetch()
        val fetcher = host.playFetcher()
        preloadCoordinator = PreloadCoordinator(fetcher)
        if (fetcher != null) {
            collectJob =
                CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
                    fetcher.preloadResults.collect { info -> preloadCoordinator?.handlePreloadResult(info) }
                }
        }
        val listener =
            PreloadManagerHolder.ReadyListener { _ ->
                val view = host.view()
                if (view == null || !view.isPageAlive()) return@ReadyListener
                view.runOnUi {
                    val current = host.view()
                    current?.showPreloadReadyTip()
                }
            }
        preloadReadyListener = listener
        PreloadManagerHolder.setReadyListener(listener)
    }

    fun onPlayerState(playState: PlayState) {
        val coordinator = preloadCoordinator ?: return
        val view = host.view()
        if (view == null) return
        if (playState == PlayState.PLAYING || playState == PlayState.BUFFERED) {
            coordinator.scheduleEvaluate(view.buildPreloadSnapshot())
        } else if (playState == PlayState.BUFFERING) {
            coordinator.onMainPlayerBuffering()
        }
    }

    fun consumeResult(progressKey: String?): Boolean {
        val coordinator = preloadCoordinator ?: return false
        val preResult = coordinator.consumeResult(progressKey)
        if (preResult != null) {
            host.onPreloadedResult(preResult)
            return true
        }
        coordinator.dropPreloadData()
        return false
    }

    fun invalidate() {
        preloadCoordinator?.invalidate()
    }

    fun destroy() {
        PreloadManagerHolder.clearReadyListener(preloadReadyListener)
        preloadReadyListener = null
        collectJob?.cancel()
        collectJob = null
        preloadCoordinator?.destroy()
        preloadCoordinator = null
    }
}
