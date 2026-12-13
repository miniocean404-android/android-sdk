package com.miniocean404.sdk.player.ui.controller

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.miniocean404.sdk.player.ExoPlayer
import com.miniocean404.sdk.player.MyVideoView
import com.miniocean404.sdk.player.PlayerHelper
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.model.ParseOption
import com.miniocean404.sdk.player.ui.DanmuMode
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import com.miniocean404.sdk.player.ui.state.LockVisibility
import com.miniocean404.sdk.player.ui.state.ParamsPanel
import com.miniocean404.sdk.player.ui.state.PlayerActions
import com.miniocean404.sdk.player.ui.state.PlayerMediaActions
import com.miniocean404.sdk.player.ui.state.PlayerMoreActions
import com.miniocean404.sdk.player.ui.state.SelectDialogState
import org.json.JSONException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SEEK_MAX = 1000

internal class PlayerActionsDelegate(
    private val host: VideoPlayerController,
) : PlayerActions {
    override val moreActions get() = host.listener as? PlayerMoreActions

    override val mediaActions: PlayerMediaActions? get() = host.listener as? PlayerMediaActions

    private val idleHideMillis = 10000L

    internal class SeekOrigin(
        val view: MyVideoView,
        val progress: ProgressSnapshot,
    ) {
        private val mediaPlayer = view.mediaPlayer
        private val contentGen = view.contentGen

        fun matches(host: VideoPlayerController): Boolean =
            host.playerView === view && view.videoController === host &&
                view.contentGen == contentGen && view.mediaPlayer === mediaPlayer
    }

    private data class SeekPreview(
        val id: Long,
        val origin: SeekOrigin,
    )

    private var nextSeekId = 0L
    private var seekPreview: SeekPreview? = null
    private var keySeekId: Long? = null
    private var keySeekProgress = 0
    private val keySeekCommitRunnable by lazy { Runnable { keySeekId?.let(::onSeekFinished) } }

    override fun toggleControls() {
        if (!host.state.controlsVisible) showBottom() else hideBottom()
    }

    private fun showBottom() {
        applyShowBottom()
    }

    fun applyShowBottom() {
        host.updateDanmuSearchBtnState()
        host.state.updateControlsVisible(true)
        host.state.updateTopLeftVisible(true)
        host.state.updateTopRightVisible(true)
        host.state.updateNetSpeedTopRightVisible(true)
        host.state.updateSysTimeVisible(true)
        host.state.updateBackVisible(!host.state.isPortrait)
        host.showLockView()
        keepControlsAlive()
    }

    fun hideBottom() {
        host.uiHandler.removeCallbacks(host.idleHideRunnable)
        host.state.updatePlaybackModeMenuExpanded(false)
        seekPreview?.let { onSeekCancelled(it.id) }
        host.state.updateControlsVisible(false)
        host.state.updateTopLeftVisible(false)
        host.state.updateTopRightVisible(false)
        host.state.updateNetSpeedTopRightVisible(false)
        host.state.updateSysTimeVisible(false)
        host.state.updateBackVisible(false)
        host.uiHandler.removeCallbacks(host.lockHideRunnable)
        if (host.state.lockState != LockVisibility.GONE) {
            host.state.updateLockState(LockVisibility.HIDDEN)
        }
    }

    override fun keepControlsAlive() {
        if (host.state.controlsVisible) {
            host.uiHandler.removeCallbacks(host.idleHideRunnable)
            host.uiHandler.postDelayed(host.idleHideRunnable, idleHideMillis)
        }
    }

    override fun onNextClicked() {
        host.listener?.playNext(false)
        keepControlsAlive()
    }

    override fun onPreClicked() {
        host.listener?.playPre()
        keepControlsAlive()
    }

    override fun onPlayPauseClicked() {
        if (host.state.tipVisible && !host.isInPlaybackState()) return
        host.videoView?.togglePlay()
        keepControlsAlive()
    }

    override fun onScaleClicked() {
        keepControlsAlive()
        host.config.showScaleDialog()
    }

    override fun onScaleLongClicked() {
        keepControlsAlive()
        host.config.applyScale(0)
    }

    override fun onSpeedClicked() {
        keepControlsAlive()
        val sheet = host.config.buildParamsSheet() ?: return
        host.state.openParamsSheet(sheet, ParamsPanel.Speed)
    }

    override fun onSpeedLongClicked() {
        keepControlsAlive()
        host.config.applySpeed(1.0f)
    }

    override fun onPlayerClicked() {
        keepControlsAlive()
        val cfg = host.playerConfig ?: return
        val existPlayerTypes = PlayerHelper.getExistPlayerTypes()
        if (existPlayerTypes.isEmpty()) return
        val current = cfg.optInt("pl", 2)
        var nextIdx = 0
        for (i in existPlayerTypes.indices) {
            if (current == existPlayerTypes[i]) {
                nextIdx = if (i == existPlayerTypes.size - 1) 0 else i + 1
            }
        }
        host.config.applyPlayer(existPlayerTypes[nextIdx])
        hideBottom()
    }

    override fun onPlayerLongClicked() {
        keepControlsAlive()
        try {
            val cfg = host.playerConfig ?: return
            val playerType = cfg.getInt("pl")
            var defaultPos = 0
            val players = PlayerHelper.getExistPlayerTypes()
            val names = ArrayList<String>()
            for (p in players.indices) {
                names.add(PlayerHelper.getPlayerName(players[p]))
                if (players[p] == playerType) {
                    defaultPos = p
                }
            }
            host.state.openSelectDialog(
                SelectDialogState(
                    tip = host.context.getString(R.string.sdk_player_ui_player_select_player),
                    items = names,
                    defaultIndex = defaultPos,
                    onSelected = { pos ->
                        if (players[pos] != playerType) {
                            host.config.applyPlayer(players[pos])
                            hideBottom()
                        }
                    },
                ),
            )
        } catch (e: JSONException) {
            PlayerLog.e("VideoPlayerController", e)
        }
    }

    override fun onTimeStartClicked() {
        keepControlsAlive()
        host.config.markTimeStart()
    }

    override fun onTimeStartLongClicked() {
        host.config.setTimeMark("st", 0)
    }

    override fun onTimeEndClicked() {
        keepControlsAlive()
        host.config.markTimeEnd()
    }

    override fun onTimeEndLongClicked() {
        host.config.setTimeMark("et", 0)
    }

    override fun onTimeResetClicked() {
        keepControlsAlive()
        host.listener?.updatePlayerCfg {
            it.put("st", 0)
            it.put("et", 0)
        }
    }

    override fun onEpisodeClicked() {
        host.listener?.showEpisodes()
        keepControlsAlive()
    }

    override fun onCastClicked() {
        host.listener?.clickCast()
    }

    override fun onSubtitleClicked() {
        host.listener?.selectSubtitle()
        keepControlsAlive()
    }

    override fun onSubtitleLongClicked() {
        host.listener?.closeSubtitles()
        hideBottom()
        Toast.makeText(host.context, host.context.getString(R.string.sdk_player_ui_player_subtitle_closed), Toast.LENGTH_SHORT).show()
    }

    override fun onAudioTrackClicked() {
        host.listener?.selectAudioTrack()
        host.config.refreshParamsSheet()
        keepControlsAlive()
    }

    override fun onVideoTrackClicked() {
        host.listener?.selectVideoTrack()
        host.config.refreshParamsSheet()
        keepControlsAlive()
    }

    override fun onDanmuComposeClicked() {
        if (host.state.danmuOpen) host.danmuComposer.open()
        keepControlsAlive()
    }

    override fun onDanmuSettingClicked() {
        host.listener?.showDanmuSetting()
    }

    override fun onDanmuSettingLongClicked() {
        val opened = host.listener?.toggleTemporaryDanmu() ?: return
        hideBottom()
        val message = if (opened) R.string.sdk_player_ui_player_danmu_opened else R.string.sdk_player_ui_player_danmu_temp_closed
        Toast.makeText(host.context, message, Toast.LENGTH_SHORT).show()
    }

    override fun cycleDanmuMode() {
        host.listener?.toggleDanmu() ?: return
        host.updateDanmuBtnState()
        host.state.showDanmuSelectedHint(host.state.danmuMode == DanmuMode.SELECTED && host.state.danmuOpen)
        keepControlsAlive()
    }

    override fun onDanmuSearchClicked() {
        host.listener?.searchDanmuUi(false)
        hideBottom()
    }

    override fun onDanmuSearchLongClicked() {
        host.listener?.searchDanmuUi(true)
        hideBottom()
    }

    override fun onRotateClicked() {
        if (host.state.locked) return
        val toPortrait =
            host.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT
        host.playerActivity()?.requestedOrientation =
            if (toPortrait) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        hideBottom()
    }

    override fun onParamsClicked() {
        keepControlsAlive()
        val sheet = host.config.buildParamsSheet() ?: return
        host.state.openParamsSheet(sheet, ParamsPanel.More)
    }

    override fun onMiscClicked() {
        keepControlsAlive()
        val sheet = host.config.buildParamsSheet() ?: return
        host.state.openParamsSheet(sheet, ParamsPanel.Misc)
    }

    override fun onInfoOsdClicked() {
        host.state.updateInfoOsdVisible(!host.state.infoOsdVisible)
        val exo = host.videoView?.mediaPlayer as? ExoPlayer
        if (host.state.infoOsdVisible) {
            exo?.setFrameRateTracking(true)
            InfoOsdText.refreshInfoOsd(
                host.context,
                host.state,
                host.videoView,
                host.playerActivity(),
                runCatching { host.videoView?.tcpSpeed ?: 0L }.getOrDefault(0L),
            )
        } else {
            exo?.setFrameRateTracking(false)
        }
        if (host.state.overlayPanelOpen) keepControlsAlive() else hideBottom()
    }

    override fun onBackClicked() {
        (host.playerActivity() as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
    }

    override fun onLockClicked() {
        val newLocked = !host.state.locked
        host.state.updateLocked(newLocked)
        if (newLocked) hideBottom()
        host.showLockView()
    }

    override fun onParseSelected(position: Int) {
        val parseOptions = PlayerAppEnvHolder.get().parseOptions()
        if (position < 0 || position >= parseOptions.size) return
        val option: ParseOption = parseOptions[position]
        PlayerAppEnvHolder.get().setDefaultParse(option)
        host.state.updateParseListVersion(host.state.parseListVersion + 1)
        host.listener?.changeParse(option)
        hideBottom()
    }

    fun seekOrigin(): SeekOrigin? {
        val view = host.playerView ?: return null
        val snapshot = host.progressSnapshot() ?: return null
        return SeekOrigin(view, snapshot).takeIf { it.matches(host) && snapshot.durationMs > 0 }
    }

    override fun onSeekStarted(): Long? = seekOrigin()?.let(::beginSeek)

    fun beginSeek(origin: SeekOrigin): Long? {
        if (seekPreview != null || !origin.matches(host)) return null
        if (!host.state.controlsVisible) applyShowBottom()
        hideSeekHint()
        hideSlideHint()
        val snapshot = origin.progress
        val position = snapshot.positionMs.coerceIn(0, snapshot.durationMs)
        val id = ++nextSeekId
        seekPreview = SeekPreview(id, origin)
        host.state.updateDuration(snapshot.durationMs)
        host.state.updatePosition(position)
        host.state.updateSeekPreviewPositionMs(position.toLong())
        host.state.updateDragging(true)
        host.stopProgress()
        host.uiHandler.removeCallbacks(host.idleHideRunnable)
        return id
    }

    private fun activeSeek(id: Long): SeekOrigin? {
        val preview = seekPreview ?: return null
        if (preview.id != id) return null
        if (preview.origin.matches(host)) return preview.origin
        clearSeek()
        hideSeekHint()
        return null
    }

    fun previewSeekDelta(
        id: Long,
        deltaMs: Long,
    ) {
        val snapshot = activeSeek(id)?.progress ?: return
        val target = (snapshot.positionMs + deltaMs).coerceIn(0L, snapshot.durationMs.toLong())
        host.state.updateSeekPreviewPositionMs(target)
    }

    override fun onSeekPreview(
        id: Long,
        progress: Int,
    ) {
        val snapshot = activeSeek(id)?.progress ?: return
        host.state.updateSeekPreviewPositionMs(seekBarToPosition(progress, snapshot.durationMs))
    }

    override fun onSeekFinished(id: Long) {
        val origin = activeSeek(id) ?: return
        val target = host.state.seekPreviewPositionMs
        origin.view.seekTo(target)
        if (activeSeek(id) == null) return
        origin.view.saveCurrentProgress()
        host.state.updatePosition(target.toInt())
        onSeekCancelled(id)
    }

    override fun onSeekCancelled(id: Long) {
        if (activeSeek(id) == null) return
        clearSeek()
        host.startProgress()
        keepControlsAlive()
    }

    fun clearSeek() {
        if (seekPreview == null) return
        seekPreview = null
        host.state.updateDragging(false)
        keySeekId = null
        keySeekProgress = 0
        host.uiHandler.removeCallbacks(keySeekCommitRunnable)
    }

    override fun onSeekStep(dir: Int) {
        val id = keySeekId ?: onSeekStarted()?.also { keySeekId = it } ?: return
        val snapshot = activeSeek(id)?.progress ?: return
        val duration = snapshot.durationMs
        keySeekProgress = (keySeekProgress + keySeekIncrement(duration) * dir).coerceIn(0, SEEK_MAX)
        onSeekPreview(id, keySeekProgress)
        host.updateSeekUiHint(snapshot.positionMs, host.state.seekPreviewPositionMs.toInt())
        host.uiHandler.removeCallbacks(keySeekCommitRunnable)
        host.uiHandler.postDelayed(keySeekCommitRunnable, 400)
    }

    override fun onSeekRelative(deltaMs: Long) {
        val origin = seekOrigin() ?: return
        val snapshot = origin.progress
        if (!host.state.controlsVisible) applyShowBottom()
        val current = snapshot.positionMs
        val target = (current + deltaMs).coerceIn(0L, snapshot.durationMs.toLong())
        seekPreview?.let { onSeekCancelled(it.id) }
        origin.view.seekTo(target)
        if (!origin.matches(host)) return
        host.state.updatePosition(target.toInt())
        host.state.updateSeekPreviewPositionMs(target)
        host.updateSeekUiHint(current, target.toInt())
        origin.view.saveCurrentProgress()
        keepControlsAlive()
    }

    private fun seekBarToPosition(
        progress: Int,
        duration: Int,
    ): Long {
        if (duration <= 0) return 0L
        return duration.toLong() * progress.coerceIn(0, SEEK_MAX) / SEEK_MAX
    }

    private fun keySeekIncrement(duration: Int): Int {
        val increment: Long =
            when {
                duration > 3 * 60 * 60 * 1000 -> 5 * 60 * 1000L
                duration > 30 * 60 * 1000 -> 60 * 1000L
                duration > 15 * 60 * 1000 -> 30 * 1000L
                duration > 10 * 60 * 1000 -> 15 * 1000L
                else -> 10 * 1000L
            }
        return maxOf(1, (increment * SEEK_MAX / duration).toInt())
    }

    override fun refreshSystemInfo() {
        val view = host.videoView ?: return
        host.state.updateSysTime(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
        InfoOsdText.readBattery(host.context, host.state)
        val connectivity = host.context.getSystemService(ConnectivityManager::class.java)
        val capabilities = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
        host.state.updateWifiConnected(capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true)
        val speed = runCatching { view.tcpSpeed }.getOrDefault(0L)
        host.state.updateNetSpeedTopRight(PlayerHelper.getDisplaySpeed(speed, true))
        host.state.updateNetSpeedCenter(PlayerHelper.getDisplaySpeed(speed, false))
        val size = runCatching { view.videoSize }.getOrDefault(intArrayOf(0, 0))
        host.state.updateVideoSize(host.videoSizeGate.textFor(size[0], size[1]))
        host.state.updateVideoQuality(host.videoSizeGate.qualityFor(size[0], size[1]))
        if (host.state.infoOsdVisible) InfoOsdText.refreshInfoOsd(host.context, host.state, host.videoView, host.playerActivity(), speed)
    }

    override fun hideSeekHint() {
        host.state.updateSeekHintVisible(false)
    }

    override fun hideSlideHint() {
        host.state.updateSlideHintVisible(false)
    }
}
