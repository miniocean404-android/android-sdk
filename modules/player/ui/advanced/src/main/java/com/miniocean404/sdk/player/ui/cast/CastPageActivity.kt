package com.miniocean404.sdk.player.ui.cast

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.miniocean404.sdk.player.ui.state.CastSheetState

/** 媒体和读取授权跟随播放器宿主；进程重建后必须由用户重新选择。 */
internal object CastPageRequests {
    val open = mutableMapOf<String, () -> CastSheetState>()
}

internal const val PICK_CAST_FILE_RESULT = android.app.Activity.RESULT_FIRST_USER
internal const val CAST_FILE_EXTRA = "castFile"

public class CastPageActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(
            com.miniocean404.sdk.player.PlayerEnv
                .contextWrapper(newBase),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requestId = intent.getStringExtra("request")
        if (CastPageRequests.open[requestId] == null) {
            finish()
            return
        }
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.BLACK), SystemBarStyle.dark(android.graphics.Color.BLACK))
        setContent {
            CastPage(
                activity = this,
                request = { CastPageRequests.open[requestId]?.invoke() },
                localFile = intent.getStringExtra(CAST_FILE_EXTRA),
                pickLocalFile = { uri ->
                    setResult(PICK_CAST_FILE_RESULT, Intent().putExtra(CAST_FILE_EXTRA, uri))
                    finish()
                },
                back = ::finish,
            )
        }
    }
}
