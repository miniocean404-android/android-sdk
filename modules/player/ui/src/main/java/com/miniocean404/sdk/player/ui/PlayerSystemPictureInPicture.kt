package com.miniocean404.sdk.player.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer

internal fun Activity.supportsPlayerPip(): Boolean =
    Build.VERSION.SDK_INT >= 26 &&
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

internal fun Activity.enterPlayerPip() {
    if (Build.VERSION.SDK_INT >= 26 &&
        !enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
    ) {
        Toast.makeText(this, R.string.sdk_player_ui_player_pip_unavailable, Toast.LENGTH_SHORT).show()
    }
}

/** 系统小窗与应用内三击缩窗各有生命周期；此值只跟随 Activity 回调。 */
@Composable
public fun playerInSystemPictureInPicture(): Boolean {
    val activity = LocalContext.current.findActivityOrNull() as? ComponentActivity ?: return false
    var pip by remember(activity) { mutableStateOf(activity.isInPictureInPictureMode) }
    DisposableEffect(activity) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { pip = it.isInPictureInPictureMode }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
    }
    return pip
}
