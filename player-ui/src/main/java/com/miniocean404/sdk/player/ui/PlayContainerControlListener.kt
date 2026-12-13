package com.miniocean404.sdk.player.ui

import android.text.TextUtils
import android.widget.Toast
import com.miniocean404.sdk.player.EpisodeRepeat
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.TrackMemory
import com.miniocean404.sdk.player.model.ParseOption
import com.miniocean404.sdk.player.ui.controller.VodControlListener
import com.miniocean404.sdk.player.ui.danmu.DanmuLoadController
import com.miniocean404.sdk.player.ui.state.DanmuSettingSheetState
import com.miniocean404.sdk.player.ui.state.PlayerMediaActions
import com.miniocean404.sdk.player.ui.state.PlayerMoreActions
import org.json.JSONArray
import org.json.JSONObject
import java.util.HashMap

internal class PlayContainerControlListener(
    private val container: PlayContainer,
) : VodControlListener,
    PlayerMoreActions,
    PlayerMediaActions by container.mediaActions {
    override val openAudioPlayback get() = container.openAudioPlayback
    override val sleepTimer get() = container.scheduler.sleepTimer
    override val repeat get() = container.scheduler.episodeRepeat

    override fun selectRepeat(value: EpisodeRepeat) = container.scheduler.selectRepeat(value)

    override fun forgetTracks() {
        TrackMemory.delete(container.trackMemoryKey())
        Toast.makeText(container.context, R.string.sdk_player_ui_player_tracks_forgotten, Toast.LENGTH_SHORT).show()
    }

    override fun sourceQualities(): List<String> {
        val quality = container.scheduler.quality() ?: return emptyList()
        val pairs = JSONArray(quality.getString("url"))
        return (0 until pairs.length() step 2).map { pairs.getString(it) }
    }

    override fun selectSourceQuality(index: Int) {
        if (!container.selectQuality(index)) {
            Toast.makeText(container.context, R.string.sdk_player_ui_player_source_quality_failed, Toast.LENGTH_SHORT).show()
        }
    }

    override fun showDanmuSetting() {
        if (!container.isAttached()) return
        val danmu = container.danmuLoadController ?: return
        container.playerController.getUiState().openDanmuSettingSheet(
            DanmuSettingSheetState(
                onOpenSearch = { container.openDanmuSearchSheet() },
                onReset = {
                    DanmuHelper.reset()
                    selectDanmuMode(danmu, DanmuMode.FULL)
                    container.applyDanmuSettings(true)
                },
                onSettingsApplied = container::applyDanmuSettings,
                onModeSelected = { mode -> selectDanmuMode(danmu, mode) },
                currentDanmu = danmu::currentDanmu,
            ),
        )
    }

    override fun toggleDanmu(): Boolean {
        val danmu = container.danmuLoadController ?: return false
        val wasOpen = DanmuHelper.isOpen()
        val opened = danmu.toggle()
        if (!wasOpen && opened) container.scheduler.resumeDanmuSearch()
        return opened
    }

    override fun toggleTemporaryDanmu(): Boolean? = container.danmuLoadController?.toggleTemporaryDanmu()

    private fun selectDanmuMode(
        danmu: DanmuLoadController,
        mode: DanmuMode,
    ) {
        val wasOpen = DanmuHelper.isOpen()
        danmu.selectMode(mode)
        if (!wasOpen && danmu.isOpen) container.scheduler.resumeDanmuSearch()
    }

    override fun isDanmuOpen(): Boolean = container.danmuLoadController?.isOpen ?: DanmuHelper.isOpen()

    override fun showEpisodes() {
        container.pageHostRef?.showEpisodeSheet()
    }

    override fun searchDanmuUi(longClick: Boolean) {
        container.openDanmuSearchSheet()
    }

    override fun playNext(rmProgress: Boolean) {
        val preProgressKey = container.scheduler.progressKey()
        val preOwner = container.scheduler.progressOwner()
        container.playNext(rmProgress)
        if (rmProgress && preProgressKey != null) {
            PlayerGateways.progress().clear(preOwner ?: "", preProgressKey, discard = true)
        }
    }

    override fun playPre() {
        container.playPrevious()
    }

    override fun changeParse(pb: ParseOption) {
        container.scheduler.requestParse(pb)
    }

    override fun updatePlayerCfg(
        suppressAutoSwitch: Boolean,
        suppressDecodeFallback: Boolean,
        mutate: (JSONObject) -> Unit,
    ) {
        container.scheduler.updatePlayerCfg(mutate, suppressAutoSwitch, suppressDecodeFallback)
    }

    override fun replay(replay: Boolean) {
        container.reviveEngineIfReleased()
        container.scheduler.prepareUserReplay()
        if (replay) {
            container.playViaScheduler(true)
        } else {
            container.replayCurrentAddress()
        }
    }

    override fun onNearEndProgress(
        positionMs: Long,
        durationMs: Long,
    ) {
        if (container.isAttached() && !container.isAudioOnlyPage()) {
            container.scheduler.onNearEndProgress(positionMs, durationMs)
        }
    }

    override fun closeSubtitles() {
        container.closeSubtitles()
    }

    override fun selectSubtitle() {
        try {
            container.selectMySubtitle()
        } catch (e: Exception) {
            PlayerLog.e("PlayContainer", e)
        }
    }

    override fun selectAudioTrack() {
        container.selectMyAudioTrack()
    }

    override fun selectVideoTrack() {
        container.selectMyVideoTrack()
    }

    override fun prepared() {
        container.initSubtitleView()
        container.kernelView?.prepared()
        container.startDanmuIfReady()
    }

    override fun startPlayUrl(
        url: String,
        headers: HashMap<String, String>?,
    ) {
        if (!TextUtils.isEmpty(container.scheduler.m3u8SourceUrl()) &&
            !container.scheduler.isM3u8ProxyUrl(url)
        ) {
            container.scheduler.clearM3u8ProxyUrl()
        }
        container.scheduler.goPlayUrl(url, headers)
    }

    override fun onM3u8ProxyUrl(
        proxyUrl: String,
        sourceUrl: String,
    ) {
        container.scheduler.onM3u8ProxyResolved(proxyUrl, sourceUrl)
    }

    override fun clickCast() {
        container.showCastDialog()
    }
}
