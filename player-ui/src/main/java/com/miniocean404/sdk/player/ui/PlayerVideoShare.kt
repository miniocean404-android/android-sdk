package com.miniocean404.sdk.player.ui

import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.system.ErrnoException
import android.system.Os
import android.webkit.MimeTypeMap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

internal suspend fun playerShareIntent(
    context: Context,
    uri: Uri,
    title: String,
    shareAuthority: String?,
): Intent {
    val stream =
        when (uri.scheme) {
            ContentResolver.SCHEME_CONTENT -> {
                uri
            }

            ContentResolver.SCHEME_FILE -> {
                shareFile(context, File(uri.path ?: throw IOException("Missing video file path")), shareAuthority)
            }

            null -> {
                val file = File(uri.toString())
                if (!file.isAbsolute) throw IOException("Missing video URI")
                shareFile(context, file, shareAuthority)
            }

            "http", "https", "rtsp", "rtmp", "rtmps", "udp", "rtp" -> {
                null
            }

            else -> {
                throw IOException("Unsupported video URI scheme: ${uri.scheme}")
            }
        }
    return Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TITLE, title)
        if (stream == null) {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, uri.toString())
        } else {
            val extension = stream.lastPathSegment?.substringAfterLast('.')?.lowercase(Locale.ROOT)
            type = context.contentResolver.getType(stream)?.takeUnless { it == "application/octet-stream" }
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                ?: "video/*"
            putExtra(Intent.EXTRA_STREAM, stream)
            clipData = ClipData.newRawUri(title, stream)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

private suspend fun shareFile(
    context: Context,
    file: File,
    shareAuthority: String?,
): Uri {
    val authority = requirePlayerShareAuthority(shareAuthority)
    val source = file.canonicalFile
    if (!source.isFile) throw FileNotFoundException("The video file is no longer available")
    val exports = File(context.cacheDir, "player-video-share")
    val version = "${source.path}\u0000${source.length()}\u0000${source.lastModified()}"
    val directory = File(exports, UUID.nameUUIDFromBytes(version.toByteArray(Charsets.UTF_8)).toString())
    if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Could not create the video sharing directory")
    val shared = File(directory, source.name)
    if (!shared.isFile) {
        try {
            Os.link(source.absolutePath, shared.absolutePath)
        } catch (linkError: ErrnoException) {
            // External storage can be on another filesystem or disallow hard links.
            if (!shared.isFile) {
                val pending = File.createTempFile("video-", ".part", directory)
                try {
                    val jobContext = currentCoroutineContext()
                    source.inputStream().use { input ->
                        pending.outputStream().use { output ->
                            val buffer = ByteArray(128 * 1024)
                            while (true) {
                                jobContext.ensureActive()
                                val count = input.read(buffer)
                                if (count == -1) break
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    if (!pending.renameTo(shared)) throw IOException("Could not publish the shared video", linkError)
                } finally {
                    pending.delete()
                }
            }
        }
    }
    val now = System.currentTimeMillis()
    directory.setLastModified(now)
    val expiry = now - TimeUnit.DAYS.toMillis(1)
    exports.listFiles()?.filter { it != directory && it.lastModified() < expiry }?.forEach { it.deleteRecursively() }
    return playerShareUri(context, shared, authority)
}
