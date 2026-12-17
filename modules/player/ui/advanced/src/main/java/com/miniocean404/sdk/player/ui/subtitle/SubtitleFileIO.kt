package com.miniocean404.sdk.player.ui.subtitle

import com.miniocean404.sdk.player.PlayerLog
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

internal object SubtitleFileIO {
    fun hasExtension(path: String): Boolean {
        val lastDotIndex = path.lastIndexOf(".")
        val lastSlashIndex = Math.max(path.lastIndexOf("/"), path.lastIndexOf("\\"))
        return lastDotIndex > lastSlashIndex && lastDotIndex < path.length - 1
    }

    fun writeSimple(
        data: ByteArray,
        dst: File,
    ): Boolean {
        try {
            if (dst.exists()) dst.delete()
            val bos = BufferedOutputStream(FileOutputStream(dst))
            bos.write(data)
            bos.close()
            return true
        } catch (e: java.io.IOException) {
            PlayerLog.e("SubtitleFileIO", e)
        }
        return false
    }

    fun readSimple(src: File): ByteArray? {
        try {
            val bis = BufferedInputStream(FileInputStream(src))
            val len = bis.available()
            val data = ByteArray(len)
            bis.read(data)
            bis.close()
            return data
        } catch (e: java.io.IOException) {
            PlayerLog.e("SubtitleFileIO", e)
        }
        return null
    }
}
