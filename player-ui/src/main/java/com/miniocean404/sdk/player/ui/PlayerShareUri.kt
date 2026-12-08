package com.miniocean404.sdk.player.ui

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

internal fun requirePlayerShareAuthority(shareAuthority: String?): String {
    if (shareAuthority.isNullOrBlank()) throw IOException("The host has not configured a player share authority")
    return shareAuthority
}

internal fun playerShareUri(
    context: Context,
    file: File,
    shareAuthority: String,
): Uri {
    return try {
        FileProvider.getUriForFile(context, shareAuthority, file)
    } catch (error: IllegalArgumentException) {
        throw IOException("The host FileProvider '$shareAuthority' cannot map the player export file: ${error.message}", error)
    }
}
