package com.miniocean404.sdk.player.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.text.TextUtils
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.media3.common.text.Cue
import androidx.media3.ui.CaptionStyleCompat
import com.miniocean404.sdk.player.ExoPlayer
import com.miniocean404.sdk.player.KernelPlayer
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.TrackInfo
import com.miniocean404.sdk.player.TrackMemory
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.SubtitleHelper
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import com.miniocean404.sdk.player.ui.state.SelectDialogState
import com.miniocean404.sdk.player.ui.state.SubtitleSearchSheetState
import com.miniocean404.sdk.player.ui.state.SubtitleSheetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

internal class PlayContainerSubtitles(
    private val host: PlayContainer,
) {
    private val exoCues: MutableList<Cue> = ArrayList()

    private var exoInternalSubtitle: Boolean = false

    private var subtitleDecisionSeq: Int = 0

    private var subtitleInitSeq: Int = 0

    private val cuesListener = ExoPlayer.OnCuesListener(::onExoCues)
    private var cuesPlayer: ExoPlayer? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun setSubtitle(path: String?) {
        if (path != null && path.length > 0) {
            subtitleDecisionSeq++
            hideExoInternalSubtitle()
            host.playerController.getSubtitleView().setVisibility(View.GONE)
            host.playerController.getSubtitleView().setSubtitlePath(path)
            setSubtitleViewTextStyle(PlayerKv.get(PlayerUiKvKeys.SUBTITLE_TEXT_STYLE, 0))
            host.playerController.getSubtitleView().setVisibility(View.VISIBLE)
        }
    }

    fun selectMySubtitle() {
        try {
            if (!host.isAttached()) return
            val view = host.kernelView ?: return
            val uiState = host.playerController.getUiState()
            val mediaPlayer = view.mediaPlayer
            val hasInternal = host.playerController.getSubtitleView().hasInternal || hasExoInternalSubtitle(mediaPlayer)
            val exoInternal = mediaPlayer is ExoPlayer && exoInternalSubtitle
            uiState.openSubtitleSheet(
                SubtitleSheetState(
                    exoInternal,
                    hasInternal,
                    {
                        selectMyInternalSubtitle()
                    },
                    {
                        openLocalSubtitleChooser()
                    },
                    {
                        openSubtitleSearchSheet()
                    },
                    { style ->
                        PlayerKv.put(PlayerUiKvKeys.SUBTITLE_TEXT_STYLE, style)
                        setSubtitleViewTextStyle(style)
                    },
                    {
                        applySubtitleTextSize()
                    },
                    {
                        SubtitleHelper.reset()
                        setSubtitleViewTextStyle(0)
                        applySubtitleTextSize()
                    },
                ),
            )
        } catch (e: Exception) {
            PlayerLog.e("PlayContainer", e)
            Toast.makeText(host.context, "打开字幕设置失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun openLocalSubtitleChooser() {
        host.pageHostRef?.launchLocalSubtitlePicker()
    }

    fun onLocalSubtitlePicked(uri: Uri) {
        val activity = host.attachedActivity
        if (activity == null || activity.isFinishing) return
        val memoryKey = trackMemoryKey()
        val episodeKey = host.scheduler.progressKey()
        val decisionSeq = subtitleDecisionSeq
        Thread {
            try {
                var name = queryDisplayName(activity, uri)
                if (name == null || !name.contains(".")) name = "local_subtitle.srt"
                name = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                val dst = File(activity.cacheDir, "subtitle_" + System.currentTimeMillis() + "_" + name)
                activity.contentResolver.openInputStream(uri).use { input ->
                    java.io.FileOutputStream(dst).use { out ->
                        val buf = ByteArray(8192)
                        var len = 0
                        requireNotNull(input) { "subtitle input stream is null" }
                        while (input.read(buf).also { len = it } > 0) out.write(buf, 0, len)
                    }
                }
                val path = dst.absolutePath
                activity.runOnUiThread {
                    if (!isSubtitleResultCurrent(memoryKey, episodeKey, decisionSeq)) return@runOnUiThread
                    PlayerLog.i("echo-Local Subtitle Path: " + path)
                    TrackMemory.saveSubtitle(trackMemoryKey(), TrackMemory.subtitleLocal(path))
                    setSubtitle(path)
                }
            } catch (e: Exception) {
                PlayerLog.e("echo-Local Subtitle copy err: " + e)
                activity.runOnUiThread {
                    if (host.isAttached()) {
                        Toast
                            .makeText(
                                activity,
                                host.context.getString(R.string.sdk_player_ui_toast_subtitle_read_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                    }
                }
            }
        }.start()
    }

    private fun queryDisplayName(
        activity: Activity,
        uri: Uri,
    ): String? {
        try {
            activity.contentResolver.query(uri, null, null, null, null).use { c ->
                if (c != null && c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        } catch (ignored: Exception) {
            PlayerLog.d("PlayContainer", "query display name failed, keep null")
        }
        return null
    }

    private fun openSubtitleSearchSheet() {
        if (!host.isAttached()) return
        val vod = host.scheduler.vod() ?: return
        val playFlag = vod.playFlag ?: ""
        val word =
            if (playFlag.contains("Ali") || playFlag.contains("parse")) {
                vod.playNote
            } else {
                vod.name
            }
        val uiState = host.playerController.getUiState()
        val memoryKey = trackMemoryKey()
        val episodeKey = host.scheduler.progressKey()
        val decisionSeq = subtitleDecisionSeq
        uiState.openSubtitleSearchSheet(
            SubtitleSearchSheetState(word) { subtitle, releaseUrl ->
                if (host.isAttached()) {
                    runOnUi {
                        if (!isSubtitleResultCurrent(memoryKey, episodeKey, decisionSeq)) return@runOnUi
                        val zimuUrl = subtitle.url
                        PlayerLog.i("echo-Remote Subtitle Url: " + zimuUrl)
                        TrackMemory.saveSubtitle(
                            trackMemoryKey(),
                            TrackMemory.subtitleOnline(releaseUrl, subtitle.name),
                        )
                        setSubtitle(zimuUrl)
                    }
                }
            },
        )
    }

    fun setSubtitleViewTextStyle(style: Int) {
        if (style == 0) {
            host.playerController.getSubtitleView().setTextColor(
                requireNotNull(ContextCompat.getColorStateList(host.context, R.color.sdk_player_ui_color_FFFFFF)) {
                    "subtitle text color resource missing"
                },
            )
        } else if (style == 1) {
            host.playerController.getSubtitleView().setTextColor(
                requireNotNull(ContextCompat.getColorStateList(host.context, R.color.sdk_player_ui_color_FFB6C1)) {
                    "subtitle text color resource missing"
                },
            )
        }
        applyExoSubtitleStyle()
    }

    fun selectMyInternalSubtitle() {
        val view = host.kernelView ?: return
        val mediaPlayer = view.mediaPlayer
        var trackInfo: TrackInfo? = null
        if (mediaPlayer is ExoPlayer) {
            trackInfo = mediaPlayer.getTrackInfo()
        }
        if (trackInfo == null) {
            Toast
                .makeText(
                    host.context,
                    host.context.getString(R.string.sdk_player_ui_player_no_internal_subtitle),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        val bean = trackInfo.getSubtitle()
        if (bean.isEmpty()) {
            Toast
                .makeText(
                    host.context,
                    host.context.getString(R.string.sdk_player_ui_player_no_internal_subtitle),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        val names = ArrayList<String>()
        for (item in bean) names.add(item.name ?: "")
        PlayerLog.i(
            "echo-setTrack subtitle-list: count=" + bean.size +
                " selected=" + trackInfo.getSubtitleSelected(false) + " names=" + names,
        )
        host.playerController.getUiState().openSelectDialog(
            SelectDialogState(
                host.context.getString(R.string.sdk_player_ui_player_switch_internal_subtitle),
                names,
                trackInfo.getSubtitleSelected(false),
            ) { pos ->
                if (pos >= 0 && pos < bean.size) {
                    val value = bean[pos]
                    try {
                        subtitleDecisionSeq++
                        for (subtitle in bean) {
                            subtitle.selected = TrackSelectorDelegate.isSameTrack(subtitle, value)
                        }
                        if (mediaPlayer is ExoPlayer) {
                            host.playerController.getSubtitleView().setVisibility(View.GONE)
                            host.playerController.getSubtitleView().destroy()
                            host.playerController.getSubtitleView().clearSubtitleCache()
                            host.playerController.getSubtitleView().isInternal = false
                            exoInternalSubtitle = true
                            mediaPlayer.setTrack(value)
                            mediaPlayer.setInternalSubtitleDelay(SubtitleHelper.getTimeDelay())
                            host.playerController.getExoSubtitleView().setVisibility(View.VISIBLE)
                            applyExoSubtitleSettings()
                        }
                    } catch (e: Exception) {
                        PlayerLog.e("PlayContainerSubtitles", e)
                        Toast.makeText(host.context, "切换字幕轨道失败：${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            },
        )
    }

    private fun hasExoInternalSubtitle(mediaPlayer: KernelPlayer?): Boolean {
        if (mediaPlayer !is ExoPlayer) return false
        val trackInfo = mediaPlayer.getTrackInfo()
        return !trackInfo.getSubtitle().isEmpty()
    }

    private fun hideExoInternalSubtitle() {
        exoInternalSubtitle = false
        exoCues.clear()
        host.playerController.getExoSubtitleView().setCues(exoCues)
        host.playerController.getExoSubtitleView().setVisibility(View.GONE)
    }

    private fun onExoCues(cues: List<Cue>?) {
        if (!host.isAttached() || !exoInternalSubtitle) return
        exoCues.clear()
        if (cues != null) exoCues.addAll(cues)
        runOnUi {
            applyExoSubtitleSettings()
        }
    }

    private fun applyExoSubtitleSettings() {
        if (!exoInternalSubtitle) return
        applyExoSubtitleStyle()
        val scale = SubtitleHelper.getExoSubtitleScale() / 100f
        val position = SubtitleHelper.getExoSubtitlePosition()
        host.playerController.getExoSubtitleView().setFractionalTextSize(0.0533f * scale)
        host.playerController.getExoSubtitleView().setBottomPaddingFraction(limit(0.08f + position / 100f, 0f, 0.9f))

        val displayCues = exoCues.map { it.withPlaybackLayout(scale, position) }
        host.playerController.getExoSubtitleView().setCues(displayCues)
    }

    private fun applyExoSubtitleStyle() {
        val style = PlayerKv.get(PlayerUiKvKeys.SUBTITLE_TEXT_STYLE, 0)
        val textColor =
            requireNotNull(
                ContextCompat.getColorStateList(
                    host.context,
                    if (style == 1) R.color.sdk_player_ui_color_FFB6C1 else R.color.sdk_player_ui_color_FFFFFF,
                ),
            ) {
                "exo subtitle text color resource missing"
            }.defaultColor
        host.playerController.getExoSubtitleView().setStyle(
            CaptionStyleCompat(
                textColor,
                Color.TRANSPARENT,
                Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                Color.BLACK,
                Typeface.DEFAULT_BOLD,
            ),
        )
    }

    private fun limit(
        value: Float,
        min: Float,
        max: Float,
    ): Float = Math.max(min, Math.min(max, value))

    fun initSubtitleView() {
        val seq = ++subtitleInitSeq
        scope.launch {
            val view = host.kernelView ?: return@launch
            val lyricKey = host.scheduler.lyricCacheKey()
            val subtitleKey = host.scheduler.subtitleCacheKey()
            val cachedPaths =
                async(Dispatchers.IO) {
                    cachedPlayPath(lyricKey) to cachedPlayPath(subtitleKey)
                }
            var trackInfo: TrackInfo? = null
            val mediaPlayer = view.mediaPlayer
            cuesPlayer?.clearOnCuesListener(cuesListener)
            cuesPlayer = null
            host.playerController.getLyricView().setTextSize(if (host.playerController.getUiState().previewMode) 16f else 24f)
            applySubtitleTextSize()
            host.playerController.getLyricView().setVisibility(View.GONE)
            host.playerController.getLyricView().reset()
            host.playerController.getLyricView().bindToMediaPlayer(mediaPlayer)
            host.playerController.getLyricView().setMergeSameTime(true)
            host.playerController.getLyricView().setLyricMode(true)
            host.playerController.getLyricView().setPlaySubtitleCacheKey(lyricKey)
            host.playerController.getSubtitleView().hasInternal = false
            host.playerController.getSubtitleView().isInternal = false
            hideExoInternalSubtitle()
            val memoryKey = trackMemoryKey()
            if (mediaPlayer is ExoPlayer) {
                mediaPlayer.setContentKey(memoryKey)
                trackInfo = mediaPlayer.getTrackInfo()
                if (!trackInfo.getSubtitle().isEmpty()) {
                    host.playerController.getSubtitleView().hasInternal = true
                    exoInternalSubtitle = true
                    host.playerController.getExoSubtitleView().setVisibility(View.VISIBLE)
                    mediaPlayer.setInternalSubtitleDelay(SubtitleHelper.getTimeDelay())
                    mediaPlayer.setOnCuesListener(cuesListener)
                    cuesPlayer = mediaPlayer
                    applyExoSubtitleSettings()
                }
                mediaPlayer.restoreTracks()
            }
            val cached = cachedPaths.await()
            if (seq != subtitleInitSeq || !host.isAttached()) return@launch
            var lyricPath = host.scheduler.playLyric()
            if (lyricPath.isNullOrEmpty() || !lyricPath.startsWith("data:")) {
                if (!TextUtils.isEmpty(cached.first)) lyricPath = cached.first
            }
            if (!TextUtils.isEmpty(lyricPath)) {
                host.playerController.getLyricView().setSubtitlePath(lyricPath)
                host.playerController.getLyricView().setVisibility(View.VISIBLE)
            }
            host.playerController.getSubtitleView().bindToMediaPlayer(view.mediaPlayer)
            host.playerController.getSubtitleView().setPlaySubtitleCacheKey(subtitleKey)
            applySubtitleDecision(mediaPlayer, trackInfo, cached.second)
        }
    }

    private fun applySubtitleDecision(
        mediaPlayer: KernelPlayer?,
        trackInfo: TrackInfo?,
        cachedSubtitlePath: String,
    ) {
        val memoryKey = trackMemoryKey()
        subtitleDecisionSeq++
        val record = TrackMemory.loadSubtitle(memoryKey)
        if (TrackMemory.isSubtitleOff(record)) {
            closeSubtitleViews()
            return
        }
        if (TrackMemory.isSubtitleLocal(record)) {
            val path = TrackMemory.localPath(record)
            if (!TextUtils.isEmpty(path) && File(path).exists()) {
                setSubtitle(path)
                return
            }
            PlayerLog.i("echo-track-memory local subtitle gone, fallback: " + path)
        } else if (TrackMemory.isSubtitleOnline(record)) {
            val player = mediaPlayer
            val info = trackInfo
            resolveRememberedOnlineSubtitle(memoryKey, record) {
                applyDefaultSubtitle(player, info, cachedSubtitlePath)
            }
            return
        } else if (TrackMemory.isSubtitleTrack(record) && host.playerController.getSubtitleView().hasInternal) {
            showInternalSubtitle(mediaPlayer)
            return
        }
        applyDefaultSubtitle(mediaPlayer, trackInfo, cachedSubtitlePath)
    }

    private fun applyDefaultSubtitle(
        mediaPlayer: KernelPlayer?,
        trackInfo: TrackInfo?,
        subtitlePathCache: String,
    ) {
        if (!subtitlePathCache.isEmpty()) {
            hideExoInternalSubtitle()
            host.playerController.getSubtitleView().setSubtitlePath(subtitlePathCache)
            return
        }
        val playSubtitle = host.scheduler.playSubtitle()
        if (!playSubtitle.isNullOrEmpty()) {
            hideExoInternalSubtitle()
            host.playerController.getSubtitleView().setSubtitlePath(playSubtitle)
            return
        }
        if (!host.playerController.getSubtitleView().hasInternal) return
        ensureInternalSubtitleTrackSelected(mediaPlayer, trackInfo)
        showInternalSubtitle(mediaPlayer)
    }

    private fun showInternalSubtitle(mediaPlayer: KernelPlayer?) {
        if (mediaPlayer is ExoPlayer) {
            mediaPlayer.setInternalSubtitleDelay(SubtitleHelper.getTimeDelay())
            exoInternalSubtitle = true
            host.playerController.getExoSubtitleView().setVisibility(View.VISIBLE)
            applyExoSubtitleSettings()
        }
    }

    private fun ensureInternalSubtitleTrackSelected(
        mediaPlayer: KernelPlayer?,
        trackInfo: TrackInfo?,
    ) {
        if (mediaPlayer is ExoPlayer) {
            mediaPlayer.ensureSubtitleTrackSelected()
        }
    }

    private fun resolveRememberedOnlineSubtitle(
        memoryKey: String,
        record: String?,
        fallback: Runnable,
    ) {
        val releaseUrl = TrackMemory.onlineRelease(record)
        if (TextUtils.isEmpty(releaseUrl)) {
            runOnUi(fallback)
            return
        }
        val vod = host.scheduler.vod()
        val series = if (vod == null) null else host.scheduler.currentSeries(vod.playFlag, vod.playIndex)
        val episodeName = series?.name ?: ""
        val fileNameHint = TrackMemory.onlineFileName(record)
        val episodeKey = host.scheduler.progressKey()
        val decisionSeq = subtitleDecisionSeq
        PlayerLog.i("echo-track-memory online subtitle: release=" + releaseUrl + " episode=" + episodeName)
        PlayerAppEnvHolder.get().pickEpisodeSubtitle(
            releaseUrl,
            episodeName,
            fileNameHint,
            { subtitle ->
                runOnUi {
                    if (!isSubtitleResultCurrent(memoryKey, episodeKey, decisionSeq)) return@runOnUi
                    val url = subtitle?.url
                    if (subtitle == null || url.isNullOrEmpty()) {
                        PlayerLog.i("echo-track-memory online subtitle empty url, fallback")
                        fallback.run()
                        return@runOnUi
                    }
                    PlayerLog.i("echo-track-memory online subtitle picked: " + subtitle.name)
                    setSubtitle(url)
                }
            },
            {
                runOnUi {
                    if (!isSubtitleResultCurrent(memoryKey, episodeKey, decisionSeq)) return@runOnUi
                    PlayerLog.i("echo-track-memory online subtitle miss, fallback")
                    fallback.run()
                }
            },
        )
    }

    private fun isSubtitleResultCurrent(
        memoryKey: String,
        episodeKey: String?,
        decisionSeq: Int,
    ): Boolean {
        if (!host.isAttached() || subtitleDecisionSeq != decisionSeq) return false
        if (!TextUtils.equals(memoryKey, trackMemoryKey())) return false
        return TextUtils.equals(episodeKey, host.scheduler.progressKey())
    }

    private fun runOnUi(action: Runnable) {
        val activity = host.attachedActivity
        if (activity == null) return
        activity.runOnUiThread(action)
    }

    private fun closeSubtitleViews() {
        try {
            hideExoInternalSubtitle()
            host.playerController.getSubtitleView().setVisibility(View.GONE)
            host.playerController.getSubtitleView().destroy()
            host.playerController.getSubtitleView().clearSubtitleCache()
            host.playerController.getSubtitleView().isInternal = false
        } catch (e: Exception) {
            PlayerLog.e("echo-close-subtitle-error:" + e.message)
        }
    }

    fun closeSubtitles() {
        if (host.kernelView == null) return
        closeSubtitleViews()
        subtitleDecisionSeq++
        TrackMemory.saveSubtitle(trackMemoryKey(), TrackMemory.SUBTITLE_OFF)
    }

    fun trackMemoryKey(): String {
        val vod = host.scheduler.vod()
        if (vod == null) return ""
        return TrackMemory.contentKey(vod.sourceKey, vod.id)
    }

    private suspend fun cachedPlayPath(cacheKey: String?): String {
        if (cacheKey.isNullOrEmpty()) return ""
        val cached = PlayerGateways.progress().readCache(cacheKey)
        if (cached !is String) return ""
        val path = cached
        if (TextUtils.isEmpty(path)) return ""
        if (path.startsWith("data:")) return path
        return if (File(path).exists()) path else ""
    }

    fun clearLyricView() {
        host.playerController.getLyricView().setVisibility(View.GONE)
        host.playerController.getLyricView().destroy()
        host.playerController.getLyricView().setText("")
    }

    fun destroy() {
        subtitleDecisionSeq++
        subtitleInitSeq++
        scope.cancel()
        cuesPlayer?.clearOnCuesListener(cuesListener)
        cuesPlayer = null
        closeSubtitleViews()
        clearLyricView()
    }

    fun applySubtitleTextSize() {
        val size = SubtitleHelper.getTextSize(host.attachedActivity)
        host.playerController.getSubtitleView().setTextSize(
            if (host.playerController.getUiState().previewMode) size * 0.6f else size.toFloat(),
        )
        host.playerController.getSubtitleView().setSubtitleDelay(SubtitleHelper.getTimeDelay())
        (host.kernelView?.mediaPlayer as? ExoPlayer)?.setInternalSubtitleDelay(SubtitleHelper.getTimeDelay())
        applyExoSubtitleSettings()
    }
}

/** 保留解码器的原始 cue，以免重开面板或多次点按时叠加位移。 */
internal fun Cue.withPlaybackLayout(
    scale: Float,
    positionPercent: Float,
): Cue {
    // tx3g 会给文字指定分数行，SubtitleView 的底部留白仅影响未指定行的文字。
    if (bitmap == null && (positionPercent == 0f || line == Cue.DIMEN_UNSET || lineType != Cue.LINE_TYPE_FRACTION)) return this
    val builder = buildUpon()
    if (bitmap != null) {
        if (size != Cue.DIMEN_UNSET) builder.setSize((size * scale).coerceIn(0f, 1f))
        if (bitmapHeight != Cue.DIMEN_UNSET) builder.setBitmapHeight((bitmapHeight * scale).coerceIn(0f, 1f))
    }
    if (line != Cue.DIMEN_UNSET) builder.setLine((line - positionPercent / 100f).coerceIn(0f, 1f), lineType)
    return builder.build()
}
