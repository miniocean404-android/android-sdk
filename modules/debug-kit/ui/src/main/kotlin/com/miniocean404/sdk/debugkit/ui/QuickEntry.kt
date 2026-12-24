package com.miniocean404.sdk.debugkit.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val SHORTCUT_ACTION = "com.miniocean404.debugkit.OPEN_SHORTCUT"
internal const val NOTIFICATION_ACTION = "com.miniocean404.debugkit.OPEN_NOTIFICATION"

@Serializable
internal data class EntryOptions(
    val shake: Boolean = false,
    val shortcut: Boolean = false,
    val notification: Boolean = false,
    val threshold: Int = 2,
    val cooldown: Int = 2,
    val feedback: Boolean = true,
) {
    init {
        require(threshold in 2..4 && cooldown in 1..5)
    }

    fun accepts(intent: Intent): Boolean =
        intent.data == null && intent.clipData == null && intent.extras == null &&
            when (intent.action) {
                SHORTCUT_ACTION -> shortcut
                NOTIFICATION_ACTION -> notification
                else -> false
            }
}

internal class ShakeGate {
    private var last: Long? = null

    fun accept(
        x: Float,
        y: Float,
        z: Float,
        millis: Long,
        threshold: Int,
        cooldown: Int,
    ): Boolean {
        val acceleration = threshold * SensorManager.GRAVITY_EARTH
        if (x * x + y * y + z * z < acceleration * acceleration) return false
        if (last?.let { millis - it < cooldown * 1000 } == true) return false
        last = millis
        return true
    }
}

internal object QuickEntry : Application.ActivityLifecycleCallbacks, SensorEventListener {
    private const val KEY = "quickEntry.v1"
    private const val CHANNEL = "debugkit.quick.entry"
    private const val ID = 107
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val writes = Mutex()
    private val ready = CompletableDeferred<Unit>()
    private val foreground = linkedSetOf<Activity>()
    private val gate = ShakeGate()
    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var app: Application
    private val sensors get() = requireNotNull(app.getSystemService(SensorManager::class.java))
    private var sensor: Sensor? = null
    private var listening = false
    private var options: EntryOptions? by mutableStateOf(null)
    private var notice by mutableStateOf("")

    fun install(app: Application) {
        if (this::app.isInitialized) return
        this.app = app
        sensor = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        app.registerActivityLifecycleCallbacks(this)
        scope.launch {
            DebugUiPreferences.load(KEY, "{}", { json.decodeFromString<EntryOptions>(it) }) { loaded ->
                options = loaded
                refreshSensor()
                notification(loaded.notification)
            }
            ready.complete(Unit)
        }
    }

    suspend fun accepts(intent: Intent): Boolean {
        ready.await()
        return options?.accepts(intent) == true
    }

    private fun save(value: EntryOptions) {
        val old = options
        options = value
        scope.launch {
            writes.withLock { DebugUiPreferences.write(KEY, json.encodeToString(value)) }
        }
        refreshSensor()
        if (old?.notification != value.notification) notification(value.notification)
        if (old?.shortcut != value.shortcut && Build.VERSION.SDK_INT >= 26) {
            val manager = requireNotNull(app.getSystemService(ShortcutManager::class.java))
            if (value.shortcut) {
                manager.enableShortcuts(listOf(CHANNEL))
                val shortcut =
                    ShortcutInfo
                        .Builder(app, CHANNEL)
                        .setShortLabel("调试面板")
                        .setIcon(Icon.createWithResource(app, android.R.drawable.ic_menu_manage))
                        .setIntent(entryIntent(SHORTCUT_ACTION))
                        .build()
                if (!manager.requestPinShortcut(shortcut, null)) notice = "桌面不支持固定快捷方式"
            } else {
                manager.disableShortcuts(listOf(CHANNEL))
            }
        }
    }

    private fun entryIntent(action: String) =
        Intent(app, QuickEntryActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    @Suppress("DEPRECATION")
    private fun notification(enabled: Boolean) {
        val manager = requireNotNull(app.getSystemService(NotificationManager::class.java))
        if (!enabled || !manager.areNotificationsEnabled()) {
            manager.cancel(CHANNEL, ID)
            if (enabled) notice = "通知未获允许"
            return
        }
        val builder =
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL, "调试入口", NotificationManager.IMPORTANCE_LOW))
                Notification.Builder(app, CHANNEL)
            } else {
                Notification.Builder(app)
            }
        val intent = PendingIntent.getActivity(app, ID, entryIntent(NOTIFICATION_ACTION), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            CHANNEL,
            ID,
            builder
                .setContentTitle("打开调试面板")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .setOngoing(true)
                .setContentIntent(intent)
                .build(),
        )
    }

    fun permissionResult(granted: Boolean) {
        notice = if (granted) "" else "通知未获允许"
        scope.launch {
            ready.await()
            options?.let { save(it.copy(notification = granted)) }
        }
    }

    private fun refreshSensor() {
        val needed = sensor != null && options?.shake == true && foreground.isNotEmpty()
        if (needed == listening) return
        if (needed) {
            listening = sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
            if (!listening) notice = "无法监听加速度传感器"
        } else {
            sensors.unregisterListener(this)
            listening = false
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val value = options ?: return
        val activity = foreground.lastOrNull() ?: return
        val v = event.values
        if (value.shake && gate.accept(v[0], v[1], v[2], event.timestamp / 1_000_000, value.threshold, value.cooldown)) {
            if (value.feedback) activity.window.decorView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            DebugKitPanel.open()
        }
    }

    override fun onActivityResumed(activity: Activity) {
        if (activity is QuickEntryActivity || activity is NotificationPermissionActivity) return
        foreground.add(activity)
        refreshSensor()
    }

    override fun onActivityPaused(activity: Activity) {
        foreground.remove(activity)
        refreshSensor()
    }

    override fun onActivityDestroyed(activity: Activity) = onActivityPaused(activity)

    override fun onActivityCreated(
        activity: Activity,
        savedInstanceState: Bundle?,
    ) = Unit

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(
        activity: Activity,
        outState: Bundle,
    ) = Unit

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    @Composable
    fun Settings() {
        val value = options ?: return
        val context = LocalContext.current
        androidx.compose.foundation.layout.Column {
            Action("shake", if (sensor == null) "无加速度传感器" else "摇一摇" + state(value.shake), sensor != null) {
                save(value.copy(shake = !value.shake))
            }
            if (value.shake) {
                Action("threshold", "触发加速度 ${value.threshold}g") { save(value.copy(threshold = 2 + (value.threshold - 1) % 3)) }
                Action("cooldown", "冷却 ${value.cooldown} 秒") { save(value.copy(cooldown = value.cooldown % 5 + 1)) }
                Action("feedback", "振动" + state(value.feedback)) { save(value.copy(feedback = !value.feedback)) }
            }
            val pin =
                Build.VERSION.SDK_INT >= 26 && app.getSystemService(ShortcutManager::class.java)?.isRequestPinShortcutSupported == true
            Action("shortcut", if (pin) "桌面快捷方式" + state(value.shortcut) else "桌面不支持固定快捷方式", pin) {
                save(value.copy(shortcut = !value.shortcut))
            }
            Action("notification", "通知入口" + state(value.notification)) {
                if (!value.notification && Build.VERSION.SDK_INT >= 33 &&
                    app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    context.startActivity(
                        Intent(context, NotificationPermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                } else {
                    save(value.copy(notification = !value.notification))
                }
            }
            if (notice.isNotEmpty()) Text(notice)
        }
    }

    private fun state(enabled: Boolean) = if (enabled) " · 开" else " · 关"

    @Composable
    private fun Action(
        tag: String,
        text: String,
        enabled: Boolean = true,
        onClick: () -> Unit,
    ) {
        Button(onClick, Modifier.testTag("debugkit.entry.$tag"), enabled = enabled) { Text(text) }
    }
}
