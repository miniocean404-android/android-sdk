package com.miniocean404.sdk.player

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.text.TextUtils
import android.view.KeyEvent
import androidx.annotation.RequiresApi
import coil3.Image
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.target.Target
import coil3.toBitmap
import java.lang.ref.WeakReference
import java.util.UUID

public class PlaybackService : Service() {
    private var mediaSession: MediaSession? = null
    private var pendingNotificationUpdate: Runnable? = null
    private var sessionActivity: PendingIntent? = null
    private var commandUri: Uri? = null
    private var title: String? = "TVBox"
    private var subtitle: String? = ""
    private var artworkUrl: String = ""
    private var artwork: Bitmap? = null
    private var hasPrevious = false
    private var hasNext = false
    private var position: Long = 0
    private var duration: Long = 0
    private var playing: Boolean = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val lockHandler = Handler(Looper.getMainLooper())

    // 长播放期间用短时限锁续期，保证系统可回收异常残留的 CPU 锁。
    private val wakeLockRenewal =
        object : Runnable {
            override fun run() {
                if (!playing) return
                refreshWakeLock()
                lockHandler.postDelayed(this, WAKE_LOCK_RENEW_INTERVAL_MS)
            }
        }

    private var isForeground = false
    private var idleForegroundStart = false
    private var releaseEngineOnDestroy = false

    private fun text(resId: Int): String {
        val app: Context? = applicationContext
        return if (app == null) getString(resId) else PlayerText.get(app, resId)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        releaseEngineOnDestroy = false
        PlayerLog.i(TAG + " host onCreate (engine=" + (if (engine == null) "none" else "alive") + ")")
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (instance == null) instance = this
        when (intent?.action) {
            ACTION_START_FOREGROUND -> {
                acceptForegroundStart(startId)
            }

            ACTION_HOST -> {
                if (engine == null || idleForegroundStart) stopIfIdle(startId)
            }

            else -> {
                val validCommand =
                    intent != null && commandUri != null && intent.data == commandUri && handleSessionAction(intent)
                if (!validCommand) stopIfIdle(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun acceptForegroundStart(startId: Int) {
        // 系统已接收启动。必须先满足提升时限，即使音乐播放已在等待期间结束。
        val promoted = isForeground || promoteWithMinimumNotification()
        val latest = foregroundHandoff.claimAcceptedStart()
        if (!promoted) {
            owner = null
        } else if (latest != null && getOwner() != null) {
            publishSession(latest)
            return
        }
        idleForegroundStart = mediaSession == null
        stopIfIdle(startId)
    }

    private fun stopIfIdle(startId: Int) {
        if (foregroundHandoff.isStarting || (mediaSession != null && getOwner() != null)) return
        // 只有系统确认这是最新送达的启动，才移除同一个通知 ID。新启动仍在路上时保留前台状态。
        if (!stopSelfResult(startId)) return
        if (instance === this) {
            instance = null
            owner = null
        }
        stopPlaybackSession()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        // 系统按包通知任务移除；关闭同包其他首页或返回入口时，原播放任务仍可用。
        val ownerTaskId = engine?.playbackTaskId
        if (rootIntent?.component?.className == PlaybackReturnActivity::class.java.name ||
            (ownerTaskId != null && activePlaybackTask(ownerTaskId) != null)
        ) {
            super.onTaskRemoved(rootIntent)
            return
        }
        PlayerLog.i(TAG + " host onTaskRemoved → release engine")
        releaseEngineOnDestroy = true
        forceStopSession(this)
        if (!foregroundHandoff.isStarting) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        PlayerLog.i(TAG + " host onDestroy")
        val ownedHost = instance === this
        if (ownedHost) {
            instance = null
            if (!foregroundHandoff.isStarting) owner = null
        }
        stopPlaybackSession()
        if (releaseEngineOnDestroy && instance == null && !foregroundHandoff.isStarting) {
            releaseEngine()
            PlayerLog.i(TAG + " engine released (task removed)")
        } else if (ownedHost && !foregroundHandoff.isStarting) {
            engine?.keepKernelAfterServiceDestroy()
        }
        super.onDestroy()
    }

    private fun createMediaSession() {
        val session = MediaSession(this, "TVBoxPlayback")

        fun activeOwner() = if (mediaSession === session) getOwner() else null
        session.setCallback(
            object : MediaSession.Callback() {
                override fun onPlay() {
                    val host = activeOwner()
                    if (host != null) host.resumeFromMediaSession()
                }

                override fun onPause() {
                    val host = activeOwner()
                    if (host != null) host.pauseFromMediaSession()
                }

                override fun onSkipToPrevious() {
                    val host = activeOwner()
                    if (hasPrevious && host != null) {
                        host.playPrevious()
                    }
                }

                override fun onSkipToNext() {
                    val host = activeOwner()
                    if (hasNext && host != null) {
                        host.playNext(false)
                    }
                }

                override fun onStop() {
                    val host = activeOwner()
                    if (host != null) {
                        host.stopFromMediaSession()
                        if (mediaSession === session) forceStopSession(this@PlaybackService)
                    }
                }

                override fun onSeekTo(pos: Long) {
                    val host = activeOwner()
                    if (host != null) host.seekFromMediaSession(pos)
                }
            },
            Handler(Looper.getMainLooper()),
        )
        commandUri =
            Uri
                .Builder()
                .scheme("playback")
                .authority(packageName)
                .appendPath(UUID.randomUUID().toString())
                .build()
        val open =
            Intent(this, PlaybackReturnActivity::class.java)
                .setData(commandUri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        sessionActivity = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE)
        session.setSessionActivity(sessionActivity)
        registerMediaButtons(session)
        mediaSession = session
    }

    @Suppress("DEPRECATION")
    @SuppressLint("UnspecifiedImmutableFlag")
    private fun registerMediaButtons(session: MediaSession) {
        val receiver = ComponentName(this, PlaybackMediaButtonReceiver::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            session.setMediaButtonBroadcastReceiver(receiver)
        } else {
            val intent = Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(receiver)
            // 系统在发出 PendingIntent 时填入实际 KeyEvent。
            session.setMediaButtonReceiver(PendingIntent.getBroadcast(this, 0, intent, 0))
        }
    }

    private fun promoteWithMinimumNotification(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val config = PlayerSdk.playbackConfig?.notification
        if (config == null) {
            PlayerLog.e(TAG, "无法提升播放服务：Application 未绑定播放器通知", null)
            return false
        }
        return try {
            val channel = NotificationChannel(config.channelId, config.channelName, config.channelImportance)
            channel.description = config.channelDescription
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            val notification =
                Notification
                    .Builder(this, config.channelId)
                    .setSmallIcon(config.smallIcon)
                    .setContentTitle(getString(R.string.sdk_player_player_notification_starting))
                    .setShowWhen(false)
                    .setOngoing(true)
                    .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(config.id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(config.id, notification)
            }
            isForeground = true
            true
        } catch (denied: IllegalStateException) {
            PlayerLog.e(TAG, "系统拒绝提升播放服务", denied)
            false
        } catch (denied: SecurityException) {
            PlayerLog.e(TAG, "播放器 Manifest 缺少前台服务权限", denied)
            false
        }
    }

    private fun handleSessionAction(intent: Intent): Boolean {
        val host = getOwner() ?: return false
        when (intent.action) {
            ACTION_STOP -> {
                val session = mediaSession
                host.stopFromMediaSession()
                if (mediaSession === session) forceStopSession(this)
            }

            ACTION_PLAY -> {
                host.resumeFromMediaSession()
            }

            ACTION_PAUSE -> {
                host.pauseFromMediaSession()
            }

            ACTION_PREVIOUS -> {
                if (hasPrevious) host.playPrevious()
            }

            ACTION_NEXT -> {
                if (hasNext) host.playNext(false)
            }

            ACTION_SEEK -> {
                host.seekFromMediaSession(intent.getLongExtra(EXTRA_SEEK, 0))
            }

            else -> {
                return false
            }
        }
        return true
    }

    private fun publishSession(update: SessionUpdate) {
        idleForegroundStart = false
        releaseEngineOnDestroy = false
        val newSession = mediaSession == null
        if (newSession) createMediaSession()
        title = update.info.title
        subtitle = update.info.subtitle
        hasPrevious = update.info.hasPrevious
        hasNext = update.info.hasNext
        position = update.position
        duration = update.duration
        playing = update.playing
        acquirePlaybackLocks()
        updateArtwork(update.info.artwork)
        updateSessionState()
        if (newSession) publishNotification() else scheduleNotificationUpdate()
    }

    private fun updateArtwork(url: String?) {
        if (TextUtils.equals(artworkUrl, url)) return
        artworkUrl = url ?: ""
        artwork = null
        if (TextUtils.isEmpty(artworkUrl)) return
        val requestedArtwork = artworkUrl
        val session = mediaSession
        val request =
            ImageRequest
                .Builder(this)
                .data(artworkUrl)
                .size(256, 256)
                // MediaSession 会在软件 Canvas 上缩放封面。
                .allowHardware(false)
                .target(
                    object : Target {
                        override fun onSuccess(result: Image) {
                            if (mediaSession !== session || artworkUrl != requestedArtwork) return
                            artwork = result.toBitmap()
                            updateSessionState()
                            scheduleNotificationUpdate()
                        }
                    },
                ).build()
        SingletonImageLoader.get(this).enqueue(request)
    }

    private fun updateSessionState() {
        val session = mediaSession ?: return
        val metadata =
            MediaMetadata
                .Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, subtitle)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, subtitle)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, subtitle)
        if (duration > 0) metadata.putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
        if (!TextUtils.isEmpty(artworkUrl)) {
            metadata.putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, artworkUrl)
        }
        val art = artwork
        if (art != null) metadata.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
        session.setMetadata(metadata.build())
        var action =
            PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP
        if (hasPrevious) action = action or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (hasNext) action = action or PlaybackState.ACTION_SKIP_TO_NEXT
        val state = if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        session.setPlaybackState(
            PlaybackState
                .Builder()
                .setActions(action)
                .setState(state, position, if (playing) engine?.player()?.speed ?: 1f else 0f)
                .build(),
        )
        session.setActive(true)
    }

    // 退出时会在同一次主线程调用中先暂停再停止。合并后续通知，避免把即将失效的暂停通知交给系统。
    private fun scheduleNotificationUpdate() {
        val session = mediaSession ?: return
        if (pendingNotificationUpdate != null) return
        val update =
            Runnable {
                if (instance !== this || mediaSession !== session) return@Runnable
                pendingNotificationUpdate = null
                publishNotification()
            }
        pendingNotificationUpdate = update
        mainHandler.post(update)
    }

    // 媒体会话通知可在宿主未获得普通通知权限时发布。
    @SuppressLint("MissingPermission")
    private fun publishNotification() {
        if (!isForeground || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val config = checkNotNull(PlayerSdk.playbackConfig).notification
        getSystemService(NotificationManager::class.java).notify(config.id, buildNotification(config))
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildNotification(config: PlayerSdk.PlaybackNotification): Notification {
        val builder = Notification.Builder(this, config.channelId)
        builder
            .setSmallIcon(config.smallIcon)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(sessionActivity)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(playing)
            .setDeleteIntent(actionIntent(ACTION_STOP))
        val art = artwork
        if (art != null) builder.setLargeIcon(art)
        if (hasPrevious) {
            builder.addAction(
                notificationAction(
                    R.drawable.sdk_player_avbox_icon_previous,
                    text(R.string.sdk_player_player_notification_previous),
                    ACTION_PREVIOUS,
                ),
            )
        }
        builder.addAction(
            notificationAction(
                if (playing) R.drawable.sdk_player_avbox_icon_pause else R.drawable.sdk_player_avbox_icon_play,
                text(if (playing) R.string.sdk_player_common_pause else R.string.sdk_player_common_play),
                if (playing) ACTION_PAUSE else ACTION_PLAY,
            ),
        )
        if (hasNext) {
            builder.addAction(
                notificationAction(R.drawable.sdk_player_avbox_icon_next, text(R.string.sdk_player_player_notification_next), ACTION_NEXT),
            )
        }
        mediaSession?.let { session ->
            val count = 1 + listOf(hasPrevious, hasNext).count { it }
            builder.setStyle(
                Notification
                    .MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(*IntArray(count) { it }),
            )
        }
        return builder.build()
    }

    private fun notificationAction(
        resId: Int,
        title: String,
        action: String,
    ): Notification.Action =
        Notification.Action
            .Builder(
                Icon.createWithResource(this, resId),
                title,
                actionIntent(action),
            ).build()

    private fun actionIntent(action: String): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).setAction(action).setData(commandUri)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getService(this, action.hashCode(), intent, flags)
    }

    private fun acquirePlaybackLocks() {
        if (!playing) {
            releasePlaybackLocks()
            return
        }
        acquireWifiLock()
        refreshWakeLock()
        lockHandler.removeCallbacks(wakeLockRenewal)
        lockHandler.postDelayed(wakeLockRenewal, WAKE_LOCK_RENEW_INTERVAL_MS)
    }

    private fun acquireWifiLock() {
        try {
            if (wifiLock == null) {
                val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                if (wifiManager != null) {
                    wifiLock = wifiManager.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "TVBox:Playback")
                    wifiLock?.setReferenceCounted(false)
                }
            }
            val lock = wifiLock
            if (lock != null && !lock.isHeld) {
                lock.acquire()
                PlayerLog.i("echo-music wifi lock acquired")
            }
        } catch (th: Throwable) {
            PlayerLog.i("echo-music wifi lock acquire failed: " + th.message)
        }
    }

    private fun refreshWakeLock() {
        try {
            if (wakeLock == null) {
                val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
                if (powerManager != null) {
                    wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TVBox:Playback")
                    wakeLock?.setReferenceCounted(false)
                }
            }
            val lock = wakeLock
            if (lock != null) {
                if (lock.isHeld) lock.release()
                lock.acquire(WAKE_LOCK_TIMEOUT_MS)
                PlayerLog.i("echo-music wake lock acquired")
            }
        } catch (th: Throwable) {
            PlayerLog.i("echo-music wake lock acquire failed: " + th.message)
        }
    }

    private fun releasePlaybackLocks() {
        lockHandler.removeCallbacks(wakeLockRenewal)
        try {
            val lock = wifiLock
            if (lock != null && lock.isHeld) {
                lock.release()
                PlayerLog.i("echo-music wifi lock released")
            }
        } catch (th: Throwable) {
            PlayerLog.i("echo-music wifi lock release failed: " + th.message)
        } finally {
            wifiLock = null
        }
        try {
            val lock = wakeLock
            if (lock != null && lock.isHeld) {
                lock.release()
                PlayerLog.i("echo-music wake lock released")
            }
        } catch (th: Throwable) {
            PlayerLog.i("echo-music wake lock release failed: " + th.message)
        } finally {
            wakeLock = null
        }
    }

    private fun getOwner(): PlaybackHostApi? {
        // 息屏唤醒后，系统按钮可能先于计时协程到达主线程。
        if (engine?.controller()?.expireSleepTimerIfDue() == true) return null
        val registered = owner?.get() ?: return null
        // 命令随内核跨页面交接。仍有页面时由当前宿主同步生命周期暂停标记。
        return if (registered === engine) {
            engine?.attachedPage()?.viewBridge()?.playbackHost() ?: registered
        } else {
            registered
        }
    }

    private fun stopPlaybackSession() {
        pendingNotificationUpdate?.let { mainHandler.removeCallbacks(it) }
        pendingNotificationUpdate = null
        playing = false
        releasePlaybackLocks()
        val session = mediaSession
        if (session != null) {
            session.setActive(false)
            session.release()
            mediaSession = null
        }
        sessionActivity?.cancel()
        sessionActivity = null
        commandUri = null
        artworkUrl = ""
        artwork = null
        if (isForeground) {
            isForeground = false
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private data class SessionUpdate(
        val info: SystemPlaybackInfo,
        val position: Long,
        val duration: Long,
        val playing: Boolean,
    )

    public companion object {
        private const val TAG = "echo-p2"
        private const val ACTION_HOST = "com.miniocean404.tvbox.playback.HOST"
        private const val ACTION_START_FOREGROUND = "com.miniocean404.tvbox.playback.START_FOREGROUND"
        private const val ACTION_PLAY = "com.miniocean404.tvbox.playback.PLAY"
        private const val ACTION_PAUSE = "com.miniocean404.tvbox.playback.PAUSE"
        private const val ACTION_PREVIOUS = "com.miniocean404.tvbox.playback.PREVIOUS"
        private const val ACTION_NEXT = "com.miniocean404.tvbox.playback.NEXT"
        private const val ACTION_STOP = "com.miniocean404.tvbox.playback.STOP"
        private const val ACTION_SEEK = "com.miniocean404.tvbox.playback.SEEK"
        private const val EXTRA_SEEK = "seek"
        private const val WAKE_LOCK_TIMEOUT_MS = 30_000L
        private const val WAKE_LOCK_RENEW_INTERVAL_MS = 20_000L

        private var instance: PlaybackService? = null
        private var engine: PlaybackEngine? = null
        private var owner: WeakReference<PlaybackHostApi>? = null

        private val mainHandler = Handler(Looper.getMainLooper())
        private val prewarmHandler = Handler(Looper.getMainLooper())
        private val foregroundHandoff = PlaybackForegroundHandoff<SessionUpdate>()

        internal fun dispatchMediaButton(event: KeyEvent) {
            val service = instance ?: return
            val session = service.mediaSession ?: return
            if (service.getOwner() == null || service.mediaSession !== session) return
            session.controller.dispatchMediaButtonEvent(event)
        }

        internal fun engineForMediaCard(uri: Uri?): PlaybackEngine? {
            val service = instance ?: return null
            if (uri == null || uri != service.commandUri || service.getOwner() == null) return null
            return engine
        }

        private fun sessionOwner(host: PlaybackHostApi): PlaybackHostApi = engine?.takeIf { it.attachedPage() === host } ?: host

        public fun ownsMediaSession(host: PlaybackHostApi?): Boolean = host != null && owner?.get() === sessionOwner(host)

        @JvmStatic
        public fun engine(context: Context): PlaybackEngine {
            val app = context.applicationContext
            var current = engine
            if (current == null) {
                current = PlaybackEngine(app)
                engine = current
                installDataPorts()
            }
            startHost(app)
            return current
        }

        @JvmStatic
        public fun peek(): PlaybackEngine? = engine

        private fun installDataPorts() {
            PlayerEnv.dataPortsInstaller?.run()
        }

        @JvmStatic
        public fun prewarm(
            context: Context,
            delayMs: Long,
        ) {
            if (!PlayerKv.get(PlayerKvKeys.KERNEL_PREWARM, PlayerKvKeys.KERNEL_PREWARM_DEFAULT)) return
            val app = context.applicationContext
            prewarmHandler.removeCallbacksAndMessages(null)
            prewarmHandler.postDelayed({ ensurePrewarmed(app) }, Math.max(0L, delayMs))
        }

        @JvmStatic
        public fun onPrewarmPreferenceChanged(
            context: Context,
            enabled: Boolean,
        ) {
            val app = context.applicationContext
            prewarmHandler.removeCallbacksAndMessages(null)
            if (!enabled) {
                val current = engine
                if (current != null) current.onPrewarmPreferenceChanged(false)
                return
            }
            ensurePrewarmed(app)
        }

        private fun ensurePrewarmed(app: Context) {
            if (!PlayerKv.get(PlayerKvKeys.KERNEL_PREWARM, PlayerKvKeys.KERNEL_PREWARM_DEFAULT)) return
            try {
                var current = engine
                if (current == null) {
                    current = PlaybackEngine(app)
                    engine = current
                    installDataPorts()
                }
                current.onPrewarmPreferenceChanged(true)
            } catch (th: Throwable) {
                PlayerLog.e(TAG + " prewarm failed: " + th.message)
            }
        }

        private fun startHost(app: Context) {
            if (instance != null || foregroundHandoff.isStarting) return
            try {
                app.startService(Intent(app, PlaybackService::class.java).setAction(ACTION_HOST))
            } catch (denied: IllegalStateException) {
                PlayerLog.e(TAG, "系统拒绝启动普通播放服务", denied)
            } catch (denied: SecurityException) {
                PlayerLog.e(TAG, "普通播放服务配置无效", denied)
            }
        }

        @JvmStatic
        internal fun isSupported(context: Context?): Boolean {
            if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            return !CoreText.isTv(context)
        }

        @JvmStatic
        internal fun updateSession(
            context: Context?,
            host: PlaybackHostApi,
            title: String?,
            subtitle: String?,
            artwork: String?,
            position: Long,
            duration: Long,
            playing: Boolean,
        ) = updateSession(
            context,
            host,
            SystemPlaybackInfo(title, subtitle, artwork, true, true),
            position,
            duration,
            playing,
        )

        internal fun updateSession(
            context: Context?,
            host: PlaybackHostApi,
            info: SystemPlaybackInfo,
            position: Long,
            duration: Long,
            playing: Boolean,
        ) {
            if (Looper.myLooper() != Looper.getMainLooper()) {
                mainHandler.post { updateSession(context, host, info, position, duration, playing) }
                return
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context == null || !isSupported(context)) return
            val activeEngine = engine ?: return
            if (activeEngine.waitingForVideoForeground || activeEngine.isServiceLostKept()) return
            val activeOwner = sessionOwner(host)
            if ((host is PlaybackEngine || host is PlaybackPage) && activeOwner !== activeEngine) return
            if (PlayerSdk.playbackConfig == null) {
                PlayerLog.e(TAG, "无法启动后台播放：Application 未绑定播放器通知", null)
                return
            }
            val update = SessionUpdate(info, position, duration, playing)
            val service = instance
            if (service?.isForeground == true) {
                owner = WeakReference(activeOwner)
                service.publishSession(update)
                return
            }
            if (!foregroundHandoff.isStarting && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !PlayerSdk.hasVisibleActivity()) {
                PlayerLog.i(TAG + " 后台播放启动已结束：宿主没有可见 Activity")
                return
            }
            owner = WeakReference(activeOwner)
            if (!foregroundHandoff.stage(update)) return
            startForegroundHost(context.applicationContext)
        }

        @RequiresApi(Build.VERSION_CODES.O)
        private fun startForegroundHost(app: Context) {
            val intent = Intent(app, PlaybackService::class.java).setAction(ACTION_START_FOREGROUND)
            try {
                checkNotNull(app.startForegroundService(intent)) { "Manifest 未声明播放服务" }
            } catch (denied: IllegalStateException) {
                foregroundHandoff.rejectStart()
                owner = null
                PlayerLog.e(TAG, "无法发起播放前台服务", denied)
            } catch (denied: SecurityException) {
                foregroundHandoff.rejectStart()
                owner = null
                PlayerLog.e(TAG, "播放前台服务配置无效", denied)
            }
        }

        @JvmStatic
        internal fun forceStopSession(context: Context?) {
            if (Looper.myLooper() != Looper.getMainLooper()) {
                mainHandler.post { forceStopSession(context) }
                return
            }
            owner = null
            foregroundHandoff.invalidatePlayback()
            instance?.stopPlaybackSession()
        }

        @JvmStatic
        internal fun stopSession(
            context: Context?,
            host: PlaybackHostApi?,
        ) {
            if (Looper.myLooper() != Looper.getMainLooper()) {
                mainHandler.post { stopSession(context, host) }
                return
            }
            val current = owner?.get()
            if (host != null && current != null && current !== sessionOwner(host)) return
            PlayerLog.i(
                TAG + " stopSession: ownerMatch=" + (host != null && current === sessionOwner(host)) +
                    " ownerAlive=" + (current != null) + " host=" + host,
            )
            forceStopSession(context)
        }

        private fun releaseEngine() {
            val current = engine
            engine = null
            current?.release()
        }

        @JvmStatic
        internal fun onEngineReleased(released: PlaybackEngine) {
            if (Looper.myLooper() != Looper.getMainLooper()) {
                mainHandler.post { onEngineReleased(released) }
                return
            }
            if (engine !== released) return
            engine = null
            foregroundHandoff.invalidatePlayback()
            owner = null
            PlayerLog.i(TAG + " engine self-released (idle)")
            val current = instance
            if (current != null) {
                current.stopPlaybackSession()
            }
        }
    }
}
