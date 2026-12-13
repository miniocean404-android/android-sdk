package com.miniocean404.sdk.player

import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.res.Resources
import android.os.Bundle
import android.os.Looper
import androidx.annotation.DrawableRes
import okhttp3.OkHttpClient
import java.io.File

public object PlayerSdk {
    public data class Config(
        val debug: Boolean = false,
        val httpClient: OkHttpClient? = null,
        val contextWrapper: (Context) -> Context = { it },
        val logSink: PlayerLog.Sink? = null,
        val kvBackend: PlayerKv.Backend? = null,
        val localizer: PlayerText.Localizer? = null,
        val artworkLoader: PlayerEnv.ArtworkLoader? = null,
        val externalPlayerControl: PlayerEnv.ExternalPlayerControl? = null,
        val magnetHandler: com.miniocean404.sdk.player.port.MagnetHandler? = null,
        val memoryCacheClearer: Runnable? = null,
        val dataPortsInstaller: Runnable? = null,
    )

    public data class PlaybackNotification(
        val channelId: String,
        val channelName: String,
        val channelDescription: String,
        val channelImportance: Int,
        val id: Int,
        @param:DrawableRes val smallIcon: Int,
    )

    public data class PlaybackConfig(
        val preferences: PlayerKv.Backend,
        val cacheDirectory: () -> File,
        val openApp: PendingIntent,
        val notification: PlaybackNotification,
    )

    @Volatile
    private var initialized = false

    @Volatile
    internal var playbackConfig: PlaybackConfig? = null
        private set

    private val visibleActivities = mutableSetOf<Activity>()

    internal fun hasVisibleActivity(): Boolean = visibleActivities.isNotEmpty()

    /**
     * 在 Application.onCreate 的主线程绑定后台播放。重复传入同一 Application 和配置无副作用。
     * 缓存目录由播放器首次使用时解析，无需在应用启动阶段访问磁盘。
     * 配置无效时抛出 IllegalArgumentException，重复绑定不同配置时抛出 IllegalStateException。
     */
    public fun initializePlayback(
        application: Application,
        config: PlaybackConfig,
    ) {
        check(Looper.myLooper() == Looper.getMainLooper()) { "请在主线程初始化后台播放" }
        val previous = playbackConfig
        if (previous != null) {
            check(PlayerEnv.appContext === application && previous == config) { "后台播放已绑定其他配置" }
            return
        }
        val notification = config.notification
        require(notification.channelId.isNotBlank()) { "播放器通知渠道 ID 不能为空" }
        require(notification.channelName.isNotBlank()) { "播放器通知渠道名称不能为空" }
        require(notification.id > 0) { "播放器通知 ID 必须为正整数" }
        require(notification.channelImportance in NotificationManager.IMPORTANCE_MIN..NotificationManager.IMPORTANCE_HIGH) {
            "播放器通知渠道级别无效"
        }
        require(config.openApp.creatorPackage == application.packageName) { "播放器点击通知入口须由宿主创建" }
        val iconType =
            try {
                application.resources.getResourceTypeName(notification.smallIcon)
            } catch (missing: Resources.NotFoundException) {
                throw IllegalArgumentException("播放器通知小图标不存在", missing)
            }
        require(iconType == "drawable" || iconType == "mipmap") { "播放器通知小图标须为 drawable 或 mipmap" }

        PlayerEnv.appContext = application
        PlayerKv.bind(config.preferences)
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    visibleActivities.add(activity)
                }

                override fun onActivityStopped(activity: Activity) {
                    visibleActivities.remove(activity)
                }

                override fun onActivityCreated(
                    activity: Activity,
                    savedInstanceState: Bundle?,
                ) = Unit

                override fun onActivityResumed(activity: Activity) = Unit

                override fun onActivityPaused(activity: Activity) = Unit

                override fun onActivitySaveInstanceState(
                    activity: Activity,
                    outState: Bundle,
                ) = Unit

                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
        playbackConfig = config
        initialized = true
    }

    public fun initialize(
        context: Context,
        config: Config,
    ) {
        val appContext = context.applicationContext ?: context
        PlayerEnv.debug = config.debug
        PlayerEnv.appContext = appContext
        PlayerEnv.httpClient = config.httpClient
        PlayerEnv.contextWrapper = config.contextWrapper
        PlayerEnv.artworkLoader = config.artworkLoader
        PlayerEnv.externalPlayerControl = config.externalPlayerControl
        PlayerEnv.magnetHandler = config.magnetHandler
        PlayerEnv.memoryCacheClearer = config.memoryCacheClearer
        PlayerEnv.dataPortsInstaller = config.dataPortsInstaller
        config.logSink?.let { PlayerLog.sink = it }
        config.kvBackend?.let { PlayerKv.bind(it) }
        config.localizer?.let { PlayerText.localizer = it }
        initialized = true
    }

    public fun isInitialized(): Boolean = initialized

    public fun engine(context: Context): com.miniocean404.sdk.player.PlaybackEngine = PlaybackService.engine(context)

    public fun release() {
        PlaybackService.peek()?.release()
    }
}
