package com.miniocean404.sdk.player.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.io.OutputStream

internal fun savePlayerFrame(
    context: Context,
    frame: Bitmap,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        saveLegacyPlayerFrame(context, frame)
        return
    }
    val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val resolver = context.contentResolver
    val entry =
        ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "MiniTool-${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MiniTool")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    val uri = resolver.insert(images, entry) ?: throw IOException("Could not create a gallery image")
    var published = false
    try {
        val stream = resolver.openOutputStream(uri) ?: throw IOException("Could not open the gallery image")
        stream.use { frame.writePng(it) }
        val publish = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        published = resolver.update(uri, publish, null, null) == 1
        if (!published) throw IOException("Could not publish the gallery image")
    } finally {
        if (!published) resolver.delete(uri, null, null)
    }
}

@Suppress("DEPRECATION")
private fun saveLegacyPlayerFrame(
    context: Context,
    frame: Bitmap,
) {
    val volume = context.externalMediaDirs.firstOrNull { it != null } ?: throw IOException("Media storage is unavailable")
    val album = File(volume, "MiniTool")
    if (!album.mkdirs() && !album.isDirectory) throw IOException("Could not create the frame album")
    val file = File.createTempFile("MiniTool-", ".png", album)
    var complete = false
    try {
        file.outputStream().use { frame.writePng(it) }
        complete = true
    } finally {
        if (!complete) file.delete()
    }
    MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
}

internal fun Bitmap.writePng(stream: OutputStream) {
    if (!compress(Bitmap.CompressFormat.PNG, 100, stream)) throw IOException("Could not encode the video frame as PNG")
}
