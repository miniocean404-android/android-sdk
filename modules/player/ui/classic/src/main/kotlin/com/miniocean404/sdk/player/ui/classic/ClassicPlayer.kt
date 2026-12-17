package com.miniocean404.sdk.player.ui.classic

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.miniocean404.sdk.adaptive.AdaptiveWindowSize
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.adaptive.LocalAdaptiveWindow
import com.miniocean404.sdk.adaptive.WindowHeightClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.adaptive.currentAdaptiveWindow
import com.miniocean404.sdk.player.api.PlayerController

/** 占用有界的播放页。宿主持有控制器，未展开时可在画面下方提供详情。 */
@Composable
public fun ClassicPlayer(
    controller: PlayerController,
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onPortrait: (() -> Unit)? = null,
    content: @Composable () -> Unit = {},
) {
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val window = currentAdaptiveWindow()
    val canRotate =
        minOf(window.size.width, window.size.height) in 1.dp..<600.dp &&
            window.hinges.none { it.isOccluding || it.isSeparating }
    if (fullscreen) FullscreenWindow(canRotate)
    val back: (() -> Unit)? = if (fullscreen) ({ fullscreen = false }) else onBack
    BackHandler(enabled = back != null) { back?.invoke() }

    CompositionLocalProvider(LocalAdaptiveWindow provides window) {
        val insets = if (fullscreen) Modifier.background(Color.Black) else Modifier.safeDrawingPadding()
        HingeSafePane(modifier.fillMaxSize().then(insets)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val size = classifyWindowSize(maxWidth, maxHeight)
                Column {
                    ClassicVideo(
                        controller = controller,
                        title = title,
                        fullscreen = fullscreen,
                        onFullscreen = { fullscreen = !fullscreen },
                        onBack = back,
                        onPortrait = onPortrait,
                        modifier = Modifier.fillMaxWidth().height(if (fullscreen) size.height else inlineHeight(size)),
                    )
                    if (!fullscreen) content()
                }
            }
        }
    }
}

internal fun inlineHeight(size: AdaptiveWindowSize) =
    minOf(
        size.width * 9 / 16,
        if (size.heightClass == WindowHeightClass.Compact) size.height * 0.65f else size.height * 0.6f,
    )

@Composable
private fun FullscreenWindow(canRotate: Boolean) {
    val activity = LocalActivity.current ?: return
    val originalOrientation = rememberSaveable { activity.requestedOrientation }
    DisposableEffect(activity, canRotate) {
        val rotate = canRotate && !activity.isInMultiWindowMode
        if (rotate) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            if (rotate && !activity.isChangingConfigurations) activity.requestedOrientation = originalOrientation
        }
    }
    DisposableEffect(activity) {
        val window = activity.window
        val view = window.decorView
        val bars = WindowCompat.getInsetsController(window, view)
        val previous = bars.systemBarsBehavior
        val insets = ViewCompat.getRootWindowInsets(view)
        val status = WindowInsetsCompat.Type.statusBars()
        val navigation = WindowInsetsCompat.Type.navigationBars()
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(status or navigation)
        onDispose {
            bars.systemBarsBehavior = previous
            if (insets?.isVisible(status) != false) bars.show(status)
            if (insets?.isVisible(navigation) != false) bars.show(navigation)
        }
    }
}
