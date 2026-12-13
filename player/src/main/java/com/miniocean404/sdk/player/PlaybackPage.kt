package com.miniocean404.sdk.player

import android.view.ViewGroup

public interface PlaybackPage {
    /** 只有挂载到 Activity 的页面能作为系统媒体卡的返回目标。 */
    public val playbackTaskId: Int? get() = null

    public fun renderSlot(): ViewGroup

    public fun viewBridge(): PlaybackViewBridge

    public fun onServiceStopped()

    /**
     * 只播声音、不需要画面的页面（音乐页）。这类页面的渲染视图由
     * [MusicSessionDelegate.ensureAudioOnlyRender] 统一切成 TextureView，
     * 因此接管播放器时不必先按配置重建渲染视图。
     */
    public fun isAudioOnlyPage(): Boolean = false
}
