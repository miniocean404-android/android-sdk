package com.miniocean404.sdkdemo.playerui

import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.content.FileProvider
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerSdk
import com.miniocean404.sdk.player.SharedPreferencesPlayerKv
import com.miniocean404.sdk.player.ui.env.DefaultPlayerAppEnv
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import okhttp3.OkHttpClient
import java.io.File

class PlayerUiDemoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val application = this
        val openPlayer =
            Intent(this, PlayerUiDemoActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        PlayerSdk.initializePlayback(
            application,
            PlayerSdk.PlaybackConfig(
                preferences = SharedPreferencesPlayerKv(getSharedPreferences("player_demo", MODE_PRIVATE)),
                cacheDirectory = { File(cacheDir, "playback") },
                openApp = PendingIntent.getActivity(this, 0, openPlayer, PendingIntent.FLAG_IMMUTABLE),
                notification =
                    PlayerSdk.PlaybackNotification(
                        channelId = "player_demo_playback",
                        channelName = getString(R.string.player_ui_demo_notification_channel),
                        channelDescription = getString(R.string.player_ui_demo_notification_description),
                        channelImportance = NotificationManager.IMPORTANCE_LOW,
                        id = 10404,
                        smallIcon = R.drawable.player_ui_demo_notification,
                    ),
            ),
        )
    }

    internal fun bindLocalLibrary() {
        val application = this
        if (PlayerAppEnvHolder.impl != null) return
        val client = OkHttpClient()
        PlayerSdk.initialize(application, PlayerSdk.Config(httpClient = client))
        val environment =
            DefaultPlayerAppEnv(
                application,
                client,
                castMediaPublisher = null,
                shareAuthority = "${application.packageName}.demo.exports",
            )
        PlayerGateways.source = DemoSource
        PlayerGateways.progress = DemoProgress
        PlayerGateways.danmaku = environment
        PlayerAppEnvHolder.impl = environment
    }
}

class PlayerDemoFileProvider : FileProvider()
