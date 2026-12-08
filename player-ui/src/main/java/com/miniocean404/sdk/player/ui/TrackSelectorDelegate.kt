package com.miniocean404.sdk.player.ui

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import com.miniocean404.sdk.player.MyVideoView
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.PlayerText
import com.miniocean404.sdk.player.TrackInfoBean
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import com.miniocean404.sdk.player.ui.state.TrackSheetOption
import com.miniocean404.sdk.player.ui.state.TrackSheetSection
import com.miniocean404.sdk.player.ui.state.TrackSheetSource
import com.miniocean404.sdk.player.ui.state.TrackSheetState
import com.miniocean404.sdk.player.R as CoreR

internal class TrackSelectorDelegate(
    private val host: Host,
) {
    interface Host {
        fun player(): MyVideoView?

        fun context(): Context

        fun uiState(): PlayerUiState
    }

    fun selectAudioTrack() {
        openTrackSheet(TrackSheetSection.Audio)
    }

    fun selectVideoTrack() {
        openTrackSheet(TrackSheetSection.Video)
    }

    private fun openTrackSheet(section: TrackSheetSection) {
        host.uiState().openTrackSheet(
            TrackSheetState(section, ::selectTrack, ::selectAutomaticVideo, ::trackSource, ::refreshTracks),
        )
        refreshTracks()
    }

    private fun trackSource(): TrackSheetSource {
        val view = host.player()
        return TrackSheetSource(view?.contentGen ?: 0, view?.exoPlayer?.trackChanges)
    }

    private fun refreshTracks() {
        val sheet = host.uiState().trackSheet ?: return
        val view = host.player()
        val info = view?.mediaPlayer?.getTrackInfo()
        val generation = view?.contentGen ?: 0
        sheet.videoTracks = options(info?.getVideo().orEmpty(), generation, CoreR.string.sdk_player_player_menu_video_track)
        sheet.audioTracks = options(info?.getAudio().orEmpty(), generation, CoreR.string.sdk_player_player_menu_audio_track)
        sheet.videoQuality = info?.videoQuality
    }

    private fun options(
        tracks: List<TrackInfoBean>,
        generation: Int,
        @StringRes kindRes: Int,
    ): List<TrackSheetOption> {
        val context = host.context()
        val kind = PlayerText.get(context, kindRes)
        val labels =
            tracks.mapIndexed { index, track ->
                val name = track.name.orEmpty().trim()
                name
                    .removePrefix("$kind${index + 1} ")
                    .removePrefix("- ")
                    .ifBlank { context.getString(R.string.sdk_player_ui_player_tracks_unnamed, index + 1) }
            }
        val counts = labels.groupingBy { it }.eachCount()
        return tracks.mapIndexedNotNull { index, track ->
            if (!track.supported) return@mapIndexedNotNull null
            val label = labels[index]
            TrackSheetOption(
                id = track.sheetId(),
                label = if (counts.getValue(label) > 1) "$kind${index + 1} $label" else label,
                selected = track.selected,
                formatKey = track.formatKey,
                contentGeneration = generation,
                format = track.format,
                language = track.language,
            )
        }
    }

    private fun selectTrack(option: TrackSheetOption) {
        if (host.uiState().trackSheet == null) return
        val view = host.player()
        val info = view?.mediaPlayer?.getTrackInfo()
        val video = info?.getVideo()?.firstOrNull { it.matches(option) }
        val track = video ?: info?.getAudio()?.firstOrNull { it.matches(option) }
        if (view == null || track == null || !track.supported || view.contentGen != option.contentGeneration) {
            reportTracksChanged()
            return
        }
        // 自动画质正在播放的轨仍可手动固定，已手动选中的轨不重复定位。
        if (track.selected && (video == null || info?.videoQuality?.automatic != true)) return
        if (switchTrack(view, track, video != null)) refreshTracks()
    }

    private fun selectAutomaticVideo(generation: Int) {
        val view = host.player()
        if (host.uiState().trackSheet == null) return
        if (view == null || view.contentGen != generation || view.exoPlayer?.selectAutomaticVideoQuality() != true) {
            reportTracksChanged()
            return
        }
        refreshTracks()
    }

    private fun reportTracksChanged() {
        refreshTracks()
        Toast.makeText(host.context(), R.string.sdk_player_ui_player_tracks_changed, Toast.LENGTH_SHORT).show()
    }

    private fun TrackInfoBean.sheetId(): String = "${renderId}_${trackGroupId}_$trackId"

    private fun TrackInfoBean.matches(option: TrackSheetOption): Boolean = sheetId() == option.id && formatKey == option.formatKey

    private fun switchTrack(
        view: MyVideoView,
        track: TrackInfoBean,
        seekBack: Boolean,
    ): Boolean {
        val progress = view.currentPosition
        PlayerLog.i(
            "echo-setTrack request: name=" + track.name + " render=" + track.renderId +
                " group=" + track.trackGroupId + " track=" + track.trackId +
                " pos=" + progress + " state=" + view.playState,
        )
        return try {
            view.selectTrack(track)
            if (seekBack) view.seekTo(progress)
            PlayerLog.i("echo-setTrack done: state=" + view.playState)
            true
        } catch (e: Exception) {
            PlayerLog.e("TrackSelectorDelegate", e)
            val context = host.context()
            val message = context.getString(R.string.sdk_player_ui_player_tracks_switch_failed, e.message ?: e.javaClass.simpleName)
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            false
        }
    }

    companion object {
        @JvmStatic
        fun isSameTrack(
            left: TrackInfoBean,
            right: TrackInfoBean,
        ): Boolean =
            left.renderId == right.renderId &&
                left.trackGroupId == right.trackGroupId &&
                left.trackId == right.trackId
    }
}
