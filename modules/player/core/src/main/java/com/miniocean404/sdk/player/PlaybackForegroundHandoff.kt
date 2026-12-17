package com.miniocean404.sdk.player

/** 在主线程交接系统已接收的启动和最新播放状态，两者可以分别失效。 */
internal class PlaybackForegroundHandoff<T : Any> {
    private var snapshot: T? = null
    var isStarting = false
        private set

    /** 返回是否需要向系统发出新的前台启动。 */
    fun stage(latest: T): Boolean {
        snapshot = latest
        if (isStarting) return false
        isStarting = true
        return true
    }

    fun invalidatePlayback() {
        snapshot = null
    }

    fun claimAcceptedStart(): T? {
        val latest = snapshot
        rejectStart()
        return latest
    }

    fun rejectStart() {
        isStarting = false
        invalidatePlayback()
    }
}
