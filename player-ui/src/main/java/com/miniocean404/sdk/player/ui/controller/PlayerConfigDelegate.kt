package com.miniocean404.sdk.player.ui.controller

import android.os.SystemClock
import com.miniocean404.sdk.player.PlayerHelper
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.VideoCodecInfo
import com.miniocean404.sdk.player.effect.PictureEffects
import com.miniocean404.sdk.player.effect.anime4k.Anime4kSettings
import com.miniocean404.sdk.player.effect.anime4k.Anime4kTier
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.UiPlayerUtils
import com.miniocean404.sdk.player.ui.state.ParamsChoice
import com.miniocean404.sdk.player.ui.state.ParamsSheetState
import com.miniocean404.sdk.player.ui.state.PictureParamsState
import com.miniocean404.sdk.player.ui.state.PlaybackSpeedState
import com.miniocean404.sdk.player.ui.state.SelectDialogState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import org.json.JSONException
import org.json.JSONObject

private const val SPEED_RETRY_MAX = 30
private const val DECODE_PENDING_TIMEOUT_MS = 10000L

internal class PlayerConfigDelegate(
    private val host: VideoPlayerController,
) {
    private data class PendingDecode(
        val value: String,
        val at: Long,
        val generation: Int,
    )

    private var speedRetryCount = 0

    private val pendingDecode = MutableStateFlow<PendingDecode?>(null)

    private val speedRetryRunnable by lazy { Runnable { applySpeedWhenReady() } }

    fun cancelSpeedRetry() {
        host.uiHandler.removeCallbacks(speedRetryRunnable)
    }

    fun updatePlayerCfgState() {
        val cfg = host.playerConfig ?: return
        host.state.updateScaleIndex(cfg.optInt("sc", 0).coerceIn(0, 5))
        try {
            val playerType = cfg.getInt("pl")
            host.state.updatePlayerType(playerType)
            val start = cfg.getInt("st")
            val end = cfg.getInt("et")
            host.state.updateTimeStartText(if (start == 0) "" else UiPlayerUtils.stringForTime(start * 1000))
            host.state.updateTimeEndText(if (end == 0) "" else UiPlayerUtils.stringForTime(end * 1000))
            refreshParamsSheet()
        } catch (e: JSONException) {
            PlayerLog.e("VideoPlayerController", e)
        }
    }

    private fun sheetPlayerOrder(types: List<Int>): List<Int> {
        val head = listOf(2)
        return head.filter { types.contains(it) } + types.filter { it !in head }
    }

    fun buildParamsSheet(): ParamsSheetState? {
        val cfg = host.playerConfig ?: return null
        val speed = cfg.optDouble("sp", 1.0).toFloat()
        val playerType = cfg.optInt("pl", 2)
        val players = sheetPlayerOrder(PlayerHelper.getExistPlayerTypes())
        val scaleType = cfg.optInt("sc", 0)
        return ParamsSheetState(
            speed = PlaybackSpeedState(speed, ::applySpeed),
            player =
                ParamsChoice(
                    options = players.map { PlayerHelper.getPlayerName(it) },
                    selected = players.indexOf(playerType).coerceAtLeast(0),
                    onSelect = { applyPlayer(players[it]) },
                ),
            scale =
                ParamsChoice(
                    options = (0..5).map { PlayerHelper.getScaleName(it) },
                    selected = scaleType.coerceIn(0, 5),
                    onSelect = { applyScale(it) },
                ),
            picture =
                PictureParamsState(
                    preset = PictureEffects.preset(),
                    tuning = PictureEffects.custom(),
                    unavailableReason = PictureEffects.unavailableReason(),
                    anime4kTierText = host.context.getString(Anime4kTier.current().labelRes),
                    anime4kEnabled = Anime4kSettings.enabled(),
                    anime4kUnavailable = PictureEffects.anime4kUnavailable(),
                    anime4kSharpen = Anime4kSettings.sharpen(),
                    anime4kDeblur = Anime4kSettings.deblur(),
                    onAnime4kToggled = {
                        Anime4kSettings.setEnabled(it)
                        restartForPictureIfNeeded()
                        refreshParamsSheet()
                    },
                    onAnime4kSharpenChanged = { PictureEffects.setAnime4kSharpen(it) },
                    onAnime4kDeblurToggled = {
                        Anime4kSettings.setDeblur(it)
                        restartForPictureIfNeeded()
                        refreshParamsSheet()
                    },
                    onPresetSelected = {
                        PictureEffects.selectPreset(it)
                        restartForPictureIfNeeded()
                        refreshParamsSheet()
                    },
                    onTuningChanged = {
                        PictureEffects.setCustom(it)
                        restartForPictureIfNeeded()
                    },
                    onReset = {
                        PictureEffects.reset()
                        restartForPictureIfNeeded()
                        refreshParamsSheet()
                    },
                    onCompareChanged = {
                        PictureEffects.compare(it)
                        restartForPictureIfNeeded()
                    },
                ),
            timeStartText = host.state.timeStartText,
            timeEndText = host.state.timeEndText,
            onSetTimeStart = { markTimeStart() },
            onSetTimeEnd = { markTimeEnd() },
            onResetTime = { host.actions.onTimeResetClicked() },
            onSearchDanmu =
                if (host.state.danmuSearchAvailable) {
                    { host.actions.onDanmuSearchClicked() }
                } else {
                    null
                },
            skipMarks = cfg.optBoolean("skipMarks", true),
            onSkipMarks = { enabled -> host.listener?.updatePlayerCfg { it.put("skipMarks", enabled) } },
        )
    }

    internal fun refreshParamsSheet() {
        val state = host.state
        val trackSheet = state.trackSheet
        if (state.paramsSheet == null && trackSheet == null) return
        val sheet = buildParamsSheet()
        trackSheet?.picture = sheet?.picture
        if (state.paramsSheet == null) return
        if (sheet == null) {
            state.dismissParamsSheet()
        } else {
            state.openParamsSheet(sheet, state.paramsPanel)
        }
    }

    private fun restartForPictureIfNeeded() {
        if (!PictureEffects.consumeRestartNeeded()) return
        host.videoView?.let {
            it.requireKernelRebuild()
            PlayerLog.i("echo-picture-effects: rebuild kernel on next start")
        }
        host.listener?.replay(false)
    }

    internal fun decodeChoiceFlow(cfg: JSONObject?): Flow<ParamsChoice> =
        combine(pendingDecode, host.videoCodecFlow) { pending, info ->
            buildDecodeChoice(pending, info, configuredExo(cfg))
        }

    internal fun decodeChoiceNow(cfg: JSONObject?): ParamsChoice =
        buildDecodeChoice(pendingDecode.value, host.videoCodecFlow.value, configuredExo(cfg))

    private fun configuredExo(cfg: JSONObject?): String = cfg?.optString("exo", "硬解码") ?: "硬解码" // i18n: keep

    private fun buildDecodeChoice(
        pending: PendingDecode?,
        info: VideoCodecInfo,
        configured: String,
    ): ParamsChoice =
        ParamsChoice(
            options =
                listOf(
                    host.context.getString(R.string.sdk_player_ui_player_decode_hard),
                    host.context.getString(R.string.sdk_player_ui_player_decode_soft),
                ),
            selected =
                pendingDecodeIndex(pending, info)
                    ?: PlayerHelper.decodeDisplayIndex(info.kind, configured),
            onSelect = { applyDecode(if (it == 1) "软解码" else "硬解码") }, // i18n: keep
        )

    private fun pendingDecodeIndex(
        pending: PendingDecode?,
        info: VideoCodecInfo,
    ): Int? =
        PlayerHelper.pendingDecodeIndex(
            pending?.value,
            pending?.at ?: 0L,
            pending?.generation ?: 0,
            SystemClock.elapsedRealtime(),
            info.generation,
            DECODE_PENDING_TIMEOUT_MS,
        )

    private fun decodeDisplayedIndex(cfg: JSONObject): Int =
        pendingDecodeIndex(pendingDecode.value, host.videoCodecFlow.value)
            ?: PlayerHelper.decodeDisplayIndex(host.videoCodecFlow.value.kind, configuredExo(cfg))

    fun applySpeed(value: Float) {
        host.gestureActions.cancelHold()
        host.actions.keepControlsAlive()
        host.listener?.updatePlayerCfg { it.put("sp", value.toDouble()) }
        host.state.updateSpeedOld(value)
        host.videoView?.setSpeed(value)
    }

    fun applyScale(index: Int) {
        host.actions.keepControlsAlive()
        host.listener?.updatePlayerCfg { it.put("sc", index) }
        host.videoView?.setScreenScaleType(index)
        host.state.updateScaleIndex(index)
    }

    fun applyPlayer(playerType: Int) {
        host.actions.keepControlsAlive()
        val cfg = host.playerConfig ?: return
        if (playerType == cfg.optInt("pl", 2)) return
        host.listener?.updatePlayerCfg(suppressAutoSwitch = true) { it.put("pl", playerType) }
        host.listener?.replay(false)
    }

    fun applyDecode(value: String) {
        host.actions.keepControlsAlive()
        val cfg = host.playerConfig ?: return
        if (decodeDisplayedIndex(cfg) == (if (value == "软解码") 1 else 0)) return // i18n: keep
        pendingDecode.value =
            PendingDecode(
                value,
                SystemClock.elapsedRealtime(),
                host.videoCodecFlow.value.generation,
            )
        host.listener?.updatePlayerCfg(suppressDecodeFallback = true) {
            it.put("exo", value) // i18n: keep
            it.put("exoSet", 1)
        }
        host.listener?.replay(false)
    }

    fun applySpeedWhenReady() {
        if (host.isInPlaybackState()) {
            speedRetryCount = 0
            try {
                host.playerConfig?.let { host.videoView?.setSpeed(it.getDouble("sp").toFloat()) }
            } catch (e: JSONException) {
                PlayerLog.e("VideoPlayerController", e)
            }
        } else if (speedRetryCount < SPEED_RETRY_MAX) {
            speedRetryCount++
            host.uiHandler.removeCallbacks(speedRetryRunnable)
            host.uiHandler.postDelayed(speedRetryRunnable, 100)
        }
    }

    fun markTimeStart() {
        val snapshot = host.progressSnapshot() ?: return
        val current = snapshot.positionMs
        if (current > snapshot.durationMs / 2) return
        setTimeMark("st", current / 1000)
    }

    fun markTimeEnd() {
        val snapshot = host.progressSnapshot() ?: return
        val current = snapshot.positionMs
        val duration = snapshot.durationMs
        if (current < duration / 2) return
        setTimeMark("et", (duration - current) / 1000)
    }

    fun setTimeMark(
        key: String,
        seconds: Int,
    ) {
        host.actions.keepControlsAlive()
        host.listener?.updatePlayerCfg { it.put(key, seconds) }
    }

    fun showScaleDialog() {
        try {
            val cfg = host.playerConfig ?: return
            val scaleType = cfg.getInt("sc")
            val scales = ArrayList<String>()
            for (i in 0..5) {
                scales.add(PlayerHelper.getScaleName(i))
            }
            host.state.openSelectDialog(
                SelectDialogState(
                    tip = host.context.getString(R.string.sdk_player_ui_player_select_scale),
                    items = scales,
                    defaultIndex = scaleType.coerceIn(0, 5),
                    onSelected = { index -> applyScale(index) },
                ),
            )
        } catch (e: JSONException) {
            PlayerLog.e("VideoPlayerController", e)
        }
    }
}
