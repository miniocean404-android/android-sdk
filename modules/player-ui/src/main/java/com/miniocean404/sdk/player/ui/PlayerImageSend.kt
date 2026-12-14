package com.miniocean404.sdk.player.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal fun playerImageIntent(
    context: Context,
    bitmap: Bitmap,
    shareAuthority: String?,
): Intent {
    val authority = requirePlayerShareAuthority(shareAuthority)
    val directory = File(context.cacheDir, "player-image-share")
    if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Cannot create image sharing directory")
    val expiry = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
    directory.listFiles()?.filter { it.isFile && it.lastModified() < expiry }?.forEach { it.delete() }
    val image = File.createTempFile("MiniTool-", ".png", directory)
    var complete = false
    try {
        image.outputStream().use { bitmap.writePng(it) }
        complete = true
    } finally {
        if (!complete) image.delete()
    }
    val uri = playerShareUri(context, image, authority)
    return Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(image.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
