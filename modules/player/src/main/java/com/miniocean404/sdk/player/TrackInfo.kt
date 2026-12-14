package com.miniocean404.sdk.player

import androidx.media3.common.Format

public data class VideoQualitySelection(
    val automatic: Boolean,
    val adaptive: Boolean,
    val playingFormat: Format?,
)

public class TrackInfo {
    public var videoQuality: VideoQualitySelection? = null
        internal set

    private val audio: MutableList<TrackInfoBean> = ArrayList()
    private val video: MutableList<TrackInfoBean> = ArrayList()
    private val subtitle: MutableList<TrackInfoBean> = ArrayList()

    public fun getAudio(): MutableList<TrackInfoBean> = audio

    internal fun getAudioSelected(track: Boolean): Int = getSelected(audio, track)

    public fun getSubtitleSelected(track: Boolean): Int = getSelected(subtitle, track)

    internal fun getSelected(
        list: List<TrackInfoBean>,
        track: Boolean,
    ): Int {
        var i = 0
        for (trackInfoBean in list) {
            if (trackInfoBean.selected) return if (track) trackInfoBean.trackId else i
            i++
        }
        return 99999
    }

    internal fun addAudio(audio: TrackInfoBean) {
        this.audio.add(audio)
    }

    public fun getVideo(): MutableList<TrackInfoBean> = video

    internal fun getVideoSelected(track: Boolean): Int = getSelected(video, track)

    internal fun addVideo(video: TrackInfoBean) {
        this.video.add(video)
    }

    public fun getSubtitle(): MutableList<TrackInfoBean> = subtitle

    internal fun addSubtitle(subtitle: TrackInfoBean) {
        this.subtitle.add(subtitle)
    }
}
