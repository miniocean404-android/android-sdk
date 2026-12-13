package com.miniocean404.sdk.player.model

import android.util.Base64

public data class ParseOption(
    val name: String?,
    val type: Int,
    val ext: String?,
    val url: String?,
    val isDefault: Boolean = false,
) {
    internal fun mixUrl(): String? {
        val urlValue = url
        val extValue = ext
        if (!extValue.isNullOrEmpty() && urlValue != null) {
            val idx = urlValue.indexOf("?")
            if (idx > 0) {
                return urlValue.substring(0, idx + 1) + "cat_ext=" +
                    Base64.encodeToString(extValue.toByteArray(), Base64.DEFAULT or Base64.URL_SAFE or Base64.NO_WRAP) +
                    "&" + urlValue.substring(idx + 1)
            }
        }
        return urlValue
    }
}
