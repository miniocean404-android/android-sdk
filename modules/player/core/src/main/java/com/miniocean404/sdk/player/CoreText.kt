package com.miniocean404.sdk.player

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import java.security.MessageDigest

public object CoreText {
    internal fun isTv(context: Context): Boolean {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager?
        return uiModeManager != null &&
            uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }

    public fun md5(input: String?): String? {
        if (input.isNullOrEmpty()) return null
        val digest =
            try {
                MessageDigest.getInstance("MD5")
            } catch (e: Throwable) {
                return null
            }
        val charArray = input.toCharArray()
        val byteArray = ByteArray(charArray.size)
        for (i in charArray.indices) {
            byteArray[i] = charArray[i].code.toByte()
        }
        val md5Bytes = digest.digest(byteArray)
        val hexValue = StringBuilder()
        for (md5Byte in md5Bytes) {
            val value = md5Byte.toInt() and 0xff
            if (value < 16) {
                hexValue.append("0")
            }
            hexValue.append(Integer.toHexString(value))
        }
        return hexValue.toString()
    }
}
