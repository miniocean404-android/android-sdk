package com.miniocean404.sdk.player.ui.cast

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

internal const val CAST_LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

internal fun hasCastLocalNetworkPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 37 ||
        context.applicationInfo.targetSdkVersion < 37 ||
        ContextCompat.checkSelfPermission(context, CAST_LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED
