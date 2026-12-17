package com.miniocean404.sdk.player.ui.state

import android.content.ComponentName
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Format
import com.miniocean404.sdk.player.AppPlayerView
import com.miniocean404.sdk.player.VideoQualitySelection
import com.miniocean404.sdk.player.effect.PictureEffectUnavailableReason
import com.miniocean404.sdk.player.effect.PicturePreset
import com.miniocean404.sdk.player.effect.PictureProfile
import com.miniocean404.sdk.player.model.PlaybackMedia
import com.miniocean404.sdk.player.state.PlayState
import com.miniocean404.sdk.player.state.VideoSizeGate
import com.miniocean404.sdk.player.ui.DanmuComposer
import com.miniocean404.sdk.player.ui.DanmuMode
import com.miniocean404.sdk.player.ui.PlayerCapturedFrame
import com.miniocean404.sdk.player.ui.PlayerImageShare
import com.miniocean404.sdk.player.ui.cast.CastMediaPublisher
import com.miniocean404.sdk.player.ui.cast.RemotePlayback
import com.miniocean404.sdk.player.ui.cast.isRemoteCastMedia
import com.miniocean404.sdk.player.ui.danmu.DanmuCue
import com.miniocean404.sdk.player.ui.model.CastVideo
import com.miniocean404.sdk.player.ui.model.Subtitle
import kotlinx.coroutines.flow.StateFlow

public class PlayerUiState internal constructor() {
    internal val danmuComposer = DanmuComposer()

    public var playState: PlayState by mutableStateOf(PlayState.IDLE)
        private set
    internal var playerState: Int by mutableStateOf(AppPlayerView.PLAYER_NORMAL)
        private set
    public var duration: Int by mutableStateOf(0)
        private set
    public var position: Int by mutableStateOf(0)
        private set
    internal var bufferedPercent: Int by mutableStateOf(0)
        private set
    public var locked: Boolean by mutableStateOf(false)
        private set

    public var controlsVisible: Boolean by mutableStateOf(false)
        private set
    public var dragging: Boolean by mutableStateOf(false)
        private set
    public var seekPreviewPositionMs: Long by mutableStateOf(0L)
        private set

    internal var seekHintVisible: Boolean by mutableStateOf(false)
        private set
    internal var seekHintForward: Boolean by mutableStateOf(true)
        private set
    internal var seekHintText: String by mutableStateOf("")
        private set

    internal var slideHintVisible: Boolean by mutableStateOf(false)
        private set
    internal var slideHintFraction: Float by mutableStateOf(0f)
        private set
    internal var slideHintBrightness: Boolean by mutableStateOf(true)
        private set
    internal var slideHintThin: Boolean by mutableStateOf(false)
        private set
    internal var doubleTapPaused: Boolean by mutableStateOf(false)
        private set

    internal var holdGestureHint: HoldGestureHint? by mutableStateOf(null)
        private set
    internal val speedBoostVisible: Boolean get() = holdGestureHint != null
    internal val holdGestureActive: Boolean
        get() =
            when (holdGestureHint) {
                null, HoldGestureHint.Locked, HoldGestureHint.Restored -> false
                else -> true
            }
    public var speedBoostValue: Float by mutableStateOf(3.0f)
        private set

    public var title: String by mutableStateOf("")
        private set
    internal var videoSize: String by mutableStateOf(VideoSizeGate.UNKNOWN)
        private set
    public var videoRect: VideoRect by mutableStateOf(VideoRect(0, 0, 0, 0))
        private set
    internal var videoQuality: String by mutableStateOf("")
        private set
    internal var audioChannelCount: Int by mutableIntStateOf(0)
        private set
    internal var scaleIndex: Int by mutableIntStateOf(0)
        private set
    internal var sysTime: String by mutableStateOf("")
        private set
    internal var batteryPercent: Int by mutableStateOf(-1)
        private set
    internal var batteryCharging: Boolean by mutableStateOf(false)
        private set
    internal var wifiConnected: Boolean by mutableStateOf(false)
        private set
    internal var netSpeedTopRight: String by mutableStateOf("")
        private set
    internal var netSpeedCenter: String by mutableStateOf("")
        private set

    internal var topLeftVisible: Boolean by mutableStateOf(false)
        private set
    internal var topRightVisible: Boolean by mutableStateOf(false)
        private set
    internal var sysTimeVisible: Boolean by mutableStateOf(false)
        private set
    internal var netSpeedTopRightVisible: Boolean by mutableStateOf(false)
        private set

    internal var backVisible: Boolean by mutableStateOf(false)
        private set
    internal var lockState: LockVisibility by mutableStateOf(LockVisibility.GONE)
        private set

    public var infoOsdVisible: Boolean by mutableStateOf(false)
        private set
    public var infoOsdLeft: List<Pair<String, String>> by mutableStateOf(emptyList())
        private set
    internal var infoOsdRight: List<Pair<String, String>> by mutableStateOf(emptyList())
        private set
    public var infoOsdFooter: Pair<String, String>? by mutableStateOf(null)
        private set
    internal var showParseRow: Boolean by mutableStateOf(false)
        private set
    internal var isPortrait: Boolean by mutableStateOf(true)
        private set
    internal var playerType: Int by mutableStateOf(2)
        private set
    internal var liveButtonsVisible: Boolean by mutableStateOf(true)
        private set
    internal var danmuMode by mutableStateOf(DanmuMode.OFF)
        private set
    internal var danmuTemporarilyClosed by mutableStateOf(false)
        private set
    public val danmuOpen: Boolean get() = danmuMode != DanmuMode.OFF && !danmuTemporarilyClosed
    internal var danmuSelectedHintVisible: Boolean by mutableStateOf(false)
        private set
    internal var danmuSearchAvailable: Boolean by mutableStateOf(false)
        private set
    public var sessionVod: PlaybackMedia? by mutableStateOf(null)
        private set
    internal var previewMode: Boolean by mutableStateOf(false)
        private set

    internal var allowVerticalGesturesInPreview: Boolean = false
        private set
    internal var timeStartText: String by mutableStateOf("")
        private set
    internal var timeEndText: String by mutableStateOf("")
        private set
    internal var parseListVersion: Int by mutableStateOf(0)
        private set

    public var selectDialog: SelectDialogState? by mutableStateOf(null)
        private set

    internal var playbackModeMenuExpanded by mutableStateOf(false)
        private set

    internal fun updatePlaybackModeMenuExpanded(expanded: Boolean) {
        playbackModeMenuExpanded = expanded
    }

    internal var imageShare: PlayerImageShare? by mutableStateOf(null)
        private set
    internal var captureCard: PlayerCapturedFrame? by mutableStateOf(null)
        private set

    internal fun showCapture(frame: PlayerCapturedFrame) {
        captureCard = frame
    }

    internal fun dismissCapture() {
        captureCard = null
    }

    internal fun openImageShare(share: PlayerImageShare) {
        dismissCapture()
        imageShare = share
    }

    internal fun dismissSharePanel() {
        imageShare = null
    }

    public var paramsSheet: ParamsSheetState? by mutableStateOf(null)
        private set

    internal var paramsPanel: ParamsPanel by mutableStateOf(ParamsPanel.More)
        private set
    private var returnToMore = false

    internal var trackSheet: TrackSheetState? by mutableStateOf(null)
        private set

    internal fun openSelectDialog(dialog: SelectDialogState) {
        selectDialog = dialog
    }

    internal fun dismissSelectDialog() {
        selectDialog = null
    }

    internal fun openParamsSheet(
        sheet: ParamsSheetState,
        panel: ParamsPanel,
    ) {
        if (paramsSheet == null || paramsPanel != panel) {
            returnToMore = paramsSheet != null && paramsPanel == ParamsPanel.More && panel != ParamsPanel.More
        }
        paramsSheet = sheet
        paramsPanel = panel
    }

    internal fun backFromParamsPanel() {
        if (returnToMore) {
            returnToMore = false
            paramsPanel = ParamsPanel.More
        } else {
            dismissParamsSheet()
        }
    }

    internal fun dismissParamsSheet() {
        returnToMore = false
        paramsSheet = null
        paramsPanel = ParamsPanel.More
    }

    internal fun openTrackSheet(sheet: TrackSheetState) {
        trackSheet = sheet
    }

    internal fun dismissTrackSheet() {
        trackSheet = null
    }

    public var tipMsg: String by mutableStateOf("")
        private set
    public var tipLoading: Boolean by mutableStateOf(false)
        private set
    public var tipErr: Boolean by mutableStateOf(false)
        private set

    internal val tipVisible: Boolean get() = tipLoading || tipErr

    internal fun applyTip(
        msg: String,
        loading: Boolean,
        err: Boolean,
    ) {
        tipMsg = msg
        tipLoading = loading
        tipErr = err
    }

    internal var danmuSettingSheet: DanmuSettingSheetState? by mutableStateOf(null)
        private set
    internal var danmuSearchSheet: DanmuSearchSheetState? by mutableStateOf(null)
        private set
    public var subtitleSheet: SubtitleSheetState? by mutableStateOf(null)
        private set
    internal var subtitleSearchSheet: SubtitleSearchSheetState? by mutableStateOf(null)
        private set
    internal var canCastCurrentMedia by mutableStateOf(true)
        private set
    public var castSheet: CastSheetState? by mutableStateOf(null)
        private set
    public var episodeSheetOpen: Boolean by mutableStateOf(false)
        private set

    internal fun openDanmuSettingSheet(sheet: DanmuSettingSheetState) {
        danmuSettingSheet = sheet
    }

    internal fun dismissDanmuSettingSheet() {
        danmuSettingSheet = null
    }

    internal fun openDanmuSearchSheet(sheet: DanmuSearchSheetState) {
        danmuSearchSheet = sheet
    }

    internal fun dismissDanmuSearchSheet() {
        danmuSearchSheet = null
    }

    internal fun openSubtitleSheet(sheet: SubtitleSheetState) {
        subtitleSheet = sheet
    }

    internal fun dismissSubtitleSheet() {
        subtitleSheet = null
    }

    internal fun openSubtitleSearchSheet(sheet: SubtitleSearchSheetState) {
        subtitleSearchSheet = sheet
    }

    internal fun dismissSubtitleSearchSheet() {
        subtitleSearchSheet = null
    }

    internal fun updateCastMedia(
        url: String?,
        publisher: CastMediaPublisher?,
    ) {
        // 解析中的片库标识可能没有协议，仅拦截明确的本地路径和 URI（包括 file:/ 形式）。
        val local =
            url != null && (
                url.startsWith('/') || url.startsWith("file:", ignoreCase = true) || url.startsWith("content:", ignoreCase = true)
            )
        canCastCurrentMedia = publisher != null || !local
    }

    internal fun openCastSheet(
        active: RemotePlayback?,
        select: suspend () -> CastSelection?,
    ) {
        if (!canCastCurrentMedia && active == null) return
        castSheet = CastSheetState({ canCastCurrentMedia }, select)
    }

    public fun dismissCastSheet() {
        castSheet = null
    }

    internal fun setEpisodeSheetVisible(open: Boolean) {
        episodeSheetOpen = open
    }

    internal fun clearOverlays() {
        danmuComposer.close()
        dismissSharePanel()
        dismissCapture()
        selectDialog = null
        playbackModeMenuExpanded = false
        paramsSheet = null
        paramsPanel = ParamsPanel.More
        trackSheet = null
        danmuSettingSheet = null
        danmuSearchSheet = null
        subtitleSheet = null
        subtitleSearchSheet = null
        castSheet = null
        episodeSheetOpen = false
    }

    public val overlayPanelOpen: Boolean
        get() = playbackModeMenuExpanded || modalPanelOpen

    internal val modalPanelOpen: Boolean
        get() = paramsSheet != null || otherPanelOpen

    internal val visibleParamsSheet: ParamsSheetState?
        get() = if (otherPanelOpen) null else paramsSheet

    private val otherPanelOpen: Boolean
        get() =
            danmuComposer.isOpen || imageShare != null || selectDialog != null || trackSheet != null || danmuSettingSheet != null ||
                danmuSearchSheet != null || subtitleSheet != null || subtitleSearchSheet != null ||
                castSheet != null || episodeSheetOpen

    internal val danmuBtnVisible: Boolean get() = danmuOpen

    internal val episodeBtnVisible: Boolean
        get() {
            val vod = sessionVod ?: return false
            val flag = vod.playFlag ?: return false
            return (vod.series?.get(flag)?.size ?: 0) > 1
        }

    internal var lifecyclePaused: Boolean by mutableStateOf(false)
        private set

    internal var canChangePosition: Boolean by mutableStateOf(true)
        private set

    internal var enableInNormal: Boolean by mutableStateOf(false)
        private set

    internal var gestureSwitch: Boolean by mutableStateOf(true)
        private set

    internal var speedOld: Float by mutableStateOf(1.0f)
        private set

    internal var exitPaused: Boolean by mutableStateOf(false)
        private set

    internal val playbackActive: Boolean
        get() =
            lifecyclePaused ||
                playState == PlayState.PLAYING ||
                playState == PlayState.BUFFERING ||
                playState == PlayState.BUFFERED

    internal val pauseOverlayVisible: Boolean
        get() = playState == PlayState.PAUSED && !controlsVisible && !lifecyclePaused && !exitPaused

    internal val seekPreviewOrPosition: Int
        get() = if (dragging && duration > 0) seekPreviewPositionMs.toInt().coerceIn(0, duration) else position

    internal val loadingVisible: Boolean
        get() = playState == PlayState.PREPARING || playState == PlayState.BUFFERING

    internal val centerControlsVisible: Boolean
        get() = controlsVisible && !loadingVisible && !tipVisible && !locked

    internal val netSpeedCenterVisible: Boolean
        get() = playState == PlayState.IDLE && !previewMode

    internal fun updateDragging(value: Boolean) {
        dragging = value
    }

    internal fun updateLockState(value: LockVisibility) {
        lockState = value
    }

    internal fun updateLocked(value: Boolean) {
        locked = value
    }

    public fun updatePosition(value: Int) {
        position = value
    }

    internal fun updateSysTimeVisible(value: Boolean) {
        sysTimeVisible = value
    }

    internal fun updateVideoSize(value: String) {
        videoSize = value
    }

    internal fun updateExitPaused(value: Boolean) {
        exitPaused = value
    }

    internal fun updateSeekPreviewPositionMs(value: Long) {
        seekPreviewPositionMs = value
    }

    internal fun updateBackVisible(value: Boolean) {
        backVisible = value
    }

    internal fun updateHoldGestureHint(value: HoldGestureHint?) {
        holdGestureHint = value
    }

    internal fun updateTopLeftVisible(value: Boolean) {
        topLeftVisible = value
    }

    internal fun updateControlsVisible(value: Boolean) {
        controlsVisible = value
    }

    internal fun updateSpeedOld(value: Float) {
        speedOld = value
    }

    internal fun updateNetSpeedTopRightVisible(value: Boolean) {
        netSpeedTopRightVisible = value
    }

    public fun updateDuration(value: Int) {
        duration = value
    }

    internal fun updateSlideHintVisible(value: Boolean) {
        slideHintVisible = value
    }

    internal fun updateTopRightVisible(value: Boolean) {
        topRightVisible = value
    }

    internal fun updateIsPortrait(value: Boolean) {
        isPortrait = value
    }

    internal fun updateSeekHintVisible(value: Boolean) {
        seekHintVisible = value
    }

    internal fun updateNetSpeedCenter(value: String) {
        netSpeedCenter = value
    }

    internal fun updateInfoOsdVisible(value: Boolean) {
        infoOsdVisible = value
    }

    internal fun updateSlideHint(
        fraction: Float,
        brightness: Boolean,
        thin: Boolean,
    ) {
        slideHintFraction = fraction
        slideHintBrightness = brightness
        slideHintThin = thin
    }

    internal fun updateDoubleTapPaused(value: Boolean) {
        doubleTapPaused = value
    }

    internal fun updateSeekHintForward(value: Boolean) {
        seekHintForward = value
    }

    internal fun updateDanmuOpen(value: Boolean) {
        updateDanmuMode(if (value) DanmuMode.FULL else DanmuMode.OFF, temporarilyClosed = false)
    }

    internal fun updateDanmuMode(
        mode: DanmuMode,
        temporarilyClosed: Boolean,
    ) {
        danmuMode = mode
        danmuTemporarilyClosed = temporarilyClosed
        if (mode != DanmuMode.SELECTED || temporarilyClosed) danmuSelectedHintVisible = false
    }

    internal fun showDanmuSelectedHint(show: Boolean) {
        danmuSelectedHintVisible = show
    }

    internal fun updateBatteryCharging(value: Boolean) {
        batteryCharging = value
    }

    internal fun updatePlayState(value: PlayState) {
        playState = value
    }

    internal fun updateNetSpeedTopRight(value: String) {
        netSpeedTopRight = value
    }

    internal fun updateTitle(value: String) {
        title = value
    }

    internal fun updateSysTime(value: String) {
        sysTime = value
    }

    internal fun updateSessionVod(value: PlaybackMedia?) {
        sessionVod = value
    }

    internal fun updateLiveButtonsVisible(value: Boolean) {
        liveButtonsVisible = value
    }

    internal fun updatePlayerState(value: Int) {
        playerState = value
    }

    internal fun updateInfoOsdLeft(value: List<Pair<String, String>>) {
        infoOsdLeft = value
    }

    internal fun updateCanChangePosition(value: Boolean) {
        canChangePosition = value
    }

    internal fun updateGestureSwitch(value: Boolean) {
        gestureSwitch = value
    }

    internal fun updateLifecyclePaused(value: Boolean) {
        lifecyclePaused = value
    }

    internal fun updatePlayerType(value: Int) {
        playerType = value
    }

    internal fun updateShowParseRow(value: Boolean) {
        showParseRow = value
    }

    internal fun updateBatteryPercent(value: Int) {
        batteryPercent = value
    }

    internal fun updateEnableInNormal(value: Boolean) {
        enableInNormal = value
    }

    internal fun updateInfoOsdFooter(value: Pair<String, String>?) {
        infoOsdFooter = value
    }

    public fun updateAllowVerticalGesturesInPreview(value: Boolean) {
        allowVerticalGesturesInPreview = value
    }

    internal fun updatePreviewMode(value: Boolean) {
        previewMode = value
    }

    internal fun updateDanmuSearchAvailable(value: Boolean) {
        danmuSearchAvailable = value
    }

    internal fun updateTimeStartText(value: String) {
        timeStartText = value
    }

    internal fun updateScaleIndex(value: Int) {
        scaleIndex = value
    }

    internal fun updateWifiConnected(value: Boolean) {
        wifiConnected = value
    }

    internal fun updateVideoQuality(value: String) {
        videoQuality = value
    }

    internal fun updateAudioChannelCount(value: Int) {
        audioChannelCount = value.coerceAtLeast(0)
    }

    internal fun updateSeekHintText(value: String) {
        seekHintText = value
    }

    internal fun updateInfoOsdRight(value: List<Pair<String, String>>) {
        infoOsdRight = value
    }

    internal fun updateTimeEndText(value: String) {
        timeEndText = value
    }

    internal fun updateBufferedPercent(value: Int) {
        bufferedPercent = value
    }

    internal fun updateVideoRect(value: VideoRect) {
        videoRect = value
    }

    internal fun updateSpeedBoostValue(value: Float) {
        speedBoostValue = value
    }

    internal fun updateParseListVersion(value: Int) {
        parseListVersion = value
    }
}

internal enum class LockVisibility { GONE, HIDDEN, SHOWN }

public data class VideoRect(
    public val left: Int,
    public val top: Int,
    public val width: Int,
    public val height: Int,
) {
    public val empty: Boolean get() = width <= 0 || height <= 0
}

internal enum class HoldGestureHint { Forward, Rewind, ReleaseToLock, Locked, SlideToRestore, ReleaseToRestore, Restored }

internal enum class ParamsPanel { More, Speed, Misc }

internal enum class TrackSheetSection { Video, Audio, Filter }

internal data class TrackSheetSource(
    val generation: Int,
    val changes: StateFlow<Long>?,
)

internal data class TrackSheetOption(
    val id: String,
    val label: String,
    val selected: Boolean,
    val formatKey: String?,
    val contentGeneration: Int,
    val format: Format?,
    val language: String?,
)

internal class TrackSheetState(
    val initialSection: TrackSheetSection,
    val onTrackSelected: (TrackSheetOption) -> Unit,
    val onAutomaticVideoSelected: (Int) -> Unit,
    val trackSource: () -> TrackSheetSource,
    val refreshTracks: () -> Unit,
) {
    var videoTracks: List<TrackSheetOption> by mutableStateOf(emptyList())
    var audioTracks: List<TrackSheetOption> by mutableStateOf(emptyList())
    var videoQuality: VideoQualitySelection? by mutableStateOf(null)
    var picture: PictureParamsState? by mutableStateOf(null)
}

public class SelectDialogState internal constructor(
    internal val tip: String,
    internal val items: List<String>,
    internal val defaultIndex: Int,
    internal val onSelected: (Int) -> Unit,
)

public class ParamsChoice internal constructor(
    internal val options: List<String>,
    public val selected: Int,
    internal val onSelect: (Int) -> Unit,
)

internal class PlaybackSpeedState(
    val value: Float,
    val onSelect: (Float) -> Unit,
)

public class ParamsSheetState internal constructor(
    internal val speed: PlaybackSpeedState,
    public val player: ParamsChoice,
    public val scale: ParamsChoice,
    internal val picture: PictureParamsState,
    internal val timeStartText: String,
    internal val timeEndText: String,
    internal val onSetTimeStart: () -> Unit,
    internal val onSetTimeEnd: () -> Unit,
    internal val onResetTime: () -> Unit,
    internal val onSearchDanmu: (() -> Unit)?,
    internal val skipMarks: Boolean,
    internal val onSkipMarks: (Boolean) -> Unit,
)

internal class PictureParamsState(
    val preset: PicturePreset,
    tuning: PictureProfile,
    val unavailableReason: PictureEffectUnavailableReason,
    val anime4kTierText: String,
    val anime4kEnabled: Boolean,
    val anime4kUnavailable: Boolean,
    anime4kSharpen: Float,
    val anime4kDeblur: Boolean,
    val onAnime4kToggled: (Boolean) -> Unit,
    val onAnime4kSharpenChanged: (Float) -> Unit,
    val onAnime4kDeblurToggled: (Boolean) -> Unit,
    val onPresetSelected: (PicturePreset) -> Unit,
    val onTuningChanged: (PictureProfile) -> Unit,
    val onReset: () -> Unit,
    val onCompareChanged: (Boolean) -> Unit,
) {
    var tuning by mutableStateOf(tuning)
        private set

    var anime4kSharpen by mutableFloatStateOf(anime4kSharpen)
        private set

    internal fun updateTuning(profile: PictureProfile) {
        onTuningChanged(profile)
        tuning = profile
    }

    internal fun updateAnime4kSharpen(value: Float) {
        onAnime4kSharpenChanged(value)
        anime4kSharpen = value
    }
}

internal class DanmuSettingSheetState internal constructor(
    val onOpenSearch: () -> Unit,
    val onReset: () -> Unit,
    val onSettingsApplied: (Boolean) -> Unit,
    internal val onModeSelected: (DanmuMode) -> Unit,
    internal val currentDanmu: () -> List<DanmuCue>,
) {
    constructor(
        onOpenSearch: () -> Unit,
        onReset: () -> Unit = {},
        onSettingsApplied: (Boolean) -> Unit = {},
    ) : this(onOpenSearch, onReset, onSettingsApplied, {}, { emptyList() })
}

internal class DanmuSearchSheetState(
    val episode: String,
    val searchWord: String,
    val onLoad: (String) -> Unit,
)

public class SubtitleSheetState internal constructor(
    internal val exoInternal: Boolean,
    internal val hasInternal: Boolean,
    internal val onSelectInternal: () -> Unit,
    internal val onSelectLocal: () -> Unit,
    internal val onSelectRemote: () -> Unit,
    internal val onSelectStyle: (Int) -> Unit = {},
    internal val onTextSizeChange: () -> Unit = {},
    internal val onReset: () -> Unit = {},
)

internal class SubtitleSearchSheetState(
    val searchWord: String,
    val onLoadSubtitle: (Subtitle, String) -> Unit,
)

public class CastSelection internal constructor(
    public val video: CastVideo,
    public val onCastSuccess: () -> Unit,
)

public class CastSheetState private constructor(
    public val select: suspend () -> CastSelection?,
    internal val allowLocalFilePicker: Boolean,
    internal val canSendCurrentVideo: () -> Boolean,
) {
    internal constructor(canSendCurrentVideo: () -> Boolean, select: suspend () -> CastSelection?) : this({
        if (canSendCurrentVideo()) select() else null
    }, false, canSendCurrentVideo)

    internal constructor(video: CastVideo, canSendCurrentVideo: () -> Boolean, onCastSuccess: () -> Unit) : this(
        canSendCurrentVideo,
        { CastSelection(video, onCastSuccess) },
    )

    internal constructor(currentVideo: () -> CastVideo, onCastSuccess: () -> Unit) : this(currentVideo, onCastSuccess, false)

    /** 允许已接入发布器的宿主从投屏页显式选择本地视频。 */
    public constructor(currentVideo: () -> CastVideo, onCastSuccess: () -> Unit, allowLocalFilePicker: Boolean) : this({
        val video = currentVideo()
        // 详情数据可以来自外部片库，本地文件需要经过用户选择。
        if (isRemoteCastMedia(video.url)) CastSelection(video, onCastSuccess) else null
    }, allowLocalFilePicker, { true })

    internal constructor(video: CastVideo, onCastSuccess: () -> Unit) : this({ video }, onCastSuccess)
}

internal interface PlayerMediaActions {
    fun shareVideo()

    fun saveVideoFrame()

    fun openFilmShare()

    fun saveImage(bitmap: Bitmap)

    fun shareImage(
        bitmap: Bitmap,
        target: ComponentName?,
    )
}

internal interface PlayerActions {
    val moreActions: PlayerMoreActions? get() = null

    fun onDanmuComposeClicked() = Unit

    val mediaActions: PlayerMediaActions? get() = null

    fun toggleControls()

    fun keepControlsAlive()

    fun onNextClicked()

    fun onPreClicked()

    fun onPlayPauseClicked()

    fun onScaleClicked()

    fun onScaleLongClicked()

    fun onSpeedClicked()

    fun onSpeedLongClicked()

    fun onPlayerClicked()

    fun onPlayerLongClicked()

    fun onTimeStartClicked()

    fun onTimeStartLongClicked()

    fun onTimeEndClicked()

    fun onTimeEndLongClicked()

    fun onTimeResetClicked()

    fun onEpisodeClicked()

    fun onCastClicked()

    fun onSubtitleClicked()

    fun onSubtitleLongClicked()

    fun onAudioTrackClicked()

    fun onVideoTrackClicked()

    fun onDanmuSettingClicked()

    fun onDanmuSettingLongClicked()

    fun cycleDanmuMode() = onDanmuSettingLongClicked()

    fun onDanmuSearchClicked()

    fun onDanmuSearchLongClicked() = onDanmuSearchClicked()

    fun onRotateClicked()

    fun onParamsClicked()

    fun onMiscClicked()

    fun onInfoOsdClicked()

    fun onBackClicked()

    fun onLockClicked()

    fun onParseSelected(position: Int)

    fun onSeekStarted(): Long?

    fun onSeekPreview(
        id: Long,
        progress: Int,
    )

    fun onSeekFinished(id: Long)

    fun onSeekCancelled(id: Long)

    fun onSeekStep(dir: Int)

    fun onSeekRelative(deltaMs: Long)

    fun refreshSystemInfo()

    fun hideSeekHint()

    fun hideSlideHint()
}
