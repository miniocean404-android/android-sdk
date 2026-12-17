package com.miniocean404.sdk.player

import android.app.Activity
import android.app.ActivityManager
import android.app.PendingIntent
import android.content.Context

/** 系统媒体卡直接打开此入口；取得前台焦点后，仅将播放宿主所在任务带回前台。 */
internal class PlaybackReturnActivity : Activity() {
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || isFinishing) return
        try {
            val engine = PlaybackService.engineForMediaCard(intent.data) ?: return
            val ownerTaskId = engine.playbackTaskId
            if (ownerTaskId == null) {
                // 无界面内核没有播放任务，由宿主决定通知点击入口。
                try {
                    PlayerSdk.playbackConfig?.openApp?.send()
                } catch (canceled: PendingIntent.CanceledException) {
                    PlayerLog.e("PlaybackReturn", "宿主通知点击入口已失效", canceled)
                }
                return
            }
            try {
                activePlaybackTask(ownerTaskId)?.moveToFront()
            } catch (gone: IllegalArgumentException) {
                PlayerLog.e("PlaybackReturn", "播放任务已在返回前移除", gone)
            }
        } finally {
            finish()
        }
    }
}

/** RecentTaskInfo.id 在 API 24–28 同样可用，且能排除只留在最近列表的非活动任务。 */
@Suppress("DEPRECATION")
internal fun Context.activePlaybackTask(ownerTaskId: Int): ActivityManager.AppTask? =
    getSystemService(ActivityManager::class.java).appTasks.firstOrNull { task ->
        try {
            task.taskInfo?.id == ownerTaskId
        } catch (gone: IllegalArgumentException) {
            // 系统可能在枚举 appTasks 与读取 taskInfo 之间移除某个任务。
            PlayerLog.e("PlaybackReturn", "枚举播放任务时一个任务已被移除", gone)
            false
        }
    }
