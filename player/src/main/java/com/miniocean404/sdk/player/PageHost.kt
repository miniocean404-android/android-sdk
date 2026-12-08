package com.miniocean404.sdk.player

import android.content.Context

public interface PageHost {
    public fun context(): Context

    public fun isPageAlive(): Boolean

    public fun runOnUi(action: Runnable)

    public fun toast(text: CharSequence)

    public fun launchLocalSubtitlePicker()

    public fun requestNotificationPermission()

    public fun showEpisodeSheet()

    public fun onPlaybackLinesExhausted(): Boolean
}
