package com.miniocean404.sdk.player

import android.text.TextUtils
import org.json.JSONObject

internal object PlayResultHeaders {
    fun extractPlayHeaders(playResult: JSONObject?): HashMap<String, String>? {
        if (playResult == null) return null
        val headers = HashMap<String, String>()
        appendJsonHeaders(headers, playResult.opt("header"))
        appendJsonHeaders(headers, playResult.opt("headers"))
        return if (headers.isEmpty()) null else headers
    }

    fun appendJsonHeaders(
        headers: HashMap<String, String>?,
        rawHeaders: Any?,
    ) {
        if (headers == null || rawHeaders == null || rawHeaders === JSONObject.NULL) return
        try {
            var json: JSONObject? = null
            if (rawHeaders is JSONObject) {
                json = rawHeaders
            } else if (rawHeaders is String) {
                val text = rawHeaders.trim { it <= ' ' }
                if (!TextUtils.isEmpty(text)) {
                    json = JSONObject(text)
                }
            }
            if (json == null) return
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (!TextUtils.isEmpty(key)) {
                    headers[key] = json.optString(key, "")
                }
            }
        } catch (th: Throwable) {
            PlayerLog.e("PlayResultHeaders", "play headers parse failed", th)
        }
    }
}
