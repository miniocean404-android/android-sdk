package com.miniocean404.sdk.player.ui.music

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.miniocean404.sdk.player.state.PlayState
import com.miniocean404.sdk.player.ui.PlayerTipState
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.state.CastSheetState

public enum class MusicPlayMode(
    @StringRes public val labelRes: Int,
) {
    SINGLE(R.string.sdk_player_ui_music_mode_single),
    LIST(R.string.sdk_player_ui_music_mode_list),
    ORDER(R.string.sdk_player_ui_music_mode_order),
    ;

    public fun toggled(): MusicPlayMode =
        when (this) {
            SINGLE -> LIST
            LIST -> ORDER
            ORDER -> SINGLE
        }

    /** 完播后的队列位置；单曲循环返回自身，顺序播放到末尾返回 null。 */
    public fun nextIndex(
        current: Int,
        count: Int,
    ): Int? {
        if (current !in 0 until count) return null
        return when (this) {
            SINGLE -> current
            LIST -> (current + 1) % count
            ORDER -> (current + 1).takeIf { it < count }
        }
    }

    public companion object {
        public fun of(name: String?): MusicPlayMode = entries.firstOrNull { it.name == name } ?: ORDER
    }
}

public class MusicPlayerState {
    internal var queueVisible by mutableStateOf(false)
        private set

    public fun showQueue() {
        queueVisible = true
    }

    internal fun hideQueue() {
        queueVisible = false
    }

    internal var tip by mutableStateOf(PlayerTipState())
        private set
    internal var title by mutableStateOf("")
        private set
    internal var subtitle by mutableStateOf("")
        private set
    internal var sourceName by mutableStateOf("")
        private set
    internal var artwork by mutableStateOf("")
        private set
    internal var playing by mutableStateOf(false)
        private set
    internal var buffering by mutableStateOf(false)
        private set
    internal var positionMs by mutableStateOf(0L)
        private set
    internal var durationMs by mutableStateOf(0L)
        private set
    internal var lyrics by mutableStateOf<List<LyricLine>>(emptyList())
        private set
    internal var lyricSource by mutableStateOf<String?>(null)
        private set
    internal var queue by mutableStateOf<List<String>>(emptyList())
        private set
    internal var queueIndex by mutableStateOf(0)
        private set
    internal var waveSeed by mutableStateOf(0)
        private set
    public var playMode: MusicPlayMode by mutableStateOf(MusicPlayMode.ORDER)
        private set
    internal var collected by mutableStateOf(false)
        private set
    internal var castSheet by mutableStateOf<CastSheetState?>(null)
        private set

    public fun applyTick(
        positionMs: Long,
        durationMs: Long,
        buffering: Boolean,
        playing: Boolean,
    ) {
        this.positionMs = positionMs
        this.durationMs = durationMs
        this.buffering = buffering
        this.playing = playing
    }

    public fun applyPlayState(
        playState: PlayState,
        durationMs: Long,
    ) {
        when (playState) {
            PlayState.PREPARING, PlayState.BUFFERING -> {
                buffering = true
            }

            PlayState.PREPARED, PlayState.BUFFERED -> {
                buffering = false
            }

            PlayState.PLAYING -> {
                buffering = false
                playing = true
            }

            PlayState.PAUSED, PlayState.COMPLETED, PlayState.ERROR -> {
                buffering = false
                playing = false
            }

            PlayState.IDLE, PlayState.START_ABORT -> {}
        }
        this.durationMs = durationMs
    }

    public fun updatePlaying(playing: Boolean) {
        this.playing = playing
    }

    public fun updatePosition(positionMs: Long) {
        this.positionMs = positionMs
    }

    internal fun updateQueueIndex(index: Int) {
        queueIndex = index
    }

    public fun applyMeta(
        title: String,
        subtitle: String,
        sourceName: String,
        artwork: String,
        queue: List<String>,
        queueIndex: Int,
        seedKey: String,
    ) {
        this.title = title
        this.subtitle = subtitle
        this.sourceName = sourceName
        this.artwork = artwork
        this.queue = queue
        this.queueIndex = queueIndex
        this.waveSeed = seedKey.hashCode()
    }

    public fun beginLyric(source: String): Boolean {
        if (source == lyricSource) return false
        lyricSource = source
        return true
    }

    public fun applyLyric(
        source: String,
        lines: List<LyricLine>,
    ) {
        if (source == lyricSource) lyrics = lines
    }

    public fun clearLyric() {
        lyricSource = null
        lyrics = emptyList()
    }

    internal fun applyTip(tip: PlayerTipState) {
        this.tip = tip
    }

    public fun applyTip(
        msg: String,
        loading: Boolean,
        error: Boolean,
    ) {
        tip = PlayerTipState(msg, loading, error)
    }

    internal fun clearTip() {
        tip = PlayerTipState()
    }

    internal fun updateArtwork(url: String?) {
        artwork = url.orEmpty()
    }

    public fun updatePlayMode(mode: MusicPlayMode) {
        playMode = mode
    }

    public fun updateCollected(collected: Boolean) {
        this.collected = collected
    }

    public fun openCastSheet(sheet: CastSheetState) {
        castSheet = sheet
    }

    internal fun dismissCastSheet() {
        castSheet = null
    }
}
