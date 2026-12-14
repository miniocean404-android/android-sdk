package com.miniocean404.sdk.player.ui

import android.content.res.Configuration
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** 横屏分享沿用播放器的沉浸画布。窗口随弹层或方向变化销毁，宿主的系统栏设置独立。 */
@Composable
internal fun PlayerImageShareDialog(
    close: () -> Unit,
    content: @Composable () -> Unit,
) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    key(landscape) {
        Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            val view = LocalView.current
            if (landscape) {
                DisposableEffect(view) {
                    val window = (view.parent as DialogWindowProvider).window
                    if (Build.VERSION.SDK_INT >= 28) {
                        window.attributes =
                            window.attributes.apply {
                                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                            }
                    }
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                    onDispose { }
                }
            }
            content()
        }
    }
}
