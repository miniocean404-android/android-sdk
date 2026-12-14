package com.miniocean404.sdk.player

import android.net.Uri

public interface PlaybackHostApi {
    public fun setData(session: PlaybackSession)

    public fun play(reset: Boolean)

    public fun playNext(rmProgress: Boolean)

    public fun playPrevious()

    public fun selectQuality(position: Int): Boolean

    public fun setPreviewMode(previewMode: Boolean)

    public fun toggleControllerControls()

    public fun onBackPressed(): Boolean

    public fun setExitingPreview(exitingPreview: Boolean)

    public fun setPlayTitle(show: Boolean)

    public fun stopForSourceSwitch(tip: String)

    public fun clearSourceSwitchTip()

    public fun showCast()

    public fun onLocalSubtitlePicked(uri: Uri)

    public fun hostResume()

    public fun hostPause()

    public fun hostDestroy()

    public fun resumeFromMediaSession()

    public fun pauseFromMediaSession()

    public fun stopFromMediaSession()

    public fun seekFromMediaSession(position: Long)
}
