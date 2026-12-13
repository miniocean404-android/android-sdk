package com.miniocean404.sdk.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.KeyEvent

/** 系统发来的媒体键只交给仍存活的播放会话。 */
internal class PlaybackMediaButtonReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_MEDIA_BUTTON) return
        val event =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            } else {
                intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
            }
        if (event != null) PlaybackService.dispatchMediaButton(event)
    }
}
