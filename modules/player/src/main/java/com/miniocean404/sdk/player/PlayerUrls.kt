package com.miniocean404.sdk.player

import org.json.JSONArray
import org.json.JSONException

public object PlayerUrls {
    public fun encodeUrl(url: String?): String =
        try {
            java.net.URLEncoder.encode(url, "UTF-8")
        } catch (e: Exception) {
            url ?: ""
        }

    public fun firstUrlByArray(url: String?): String {
        var out = url ?: ""
        try {
            val urlArray = JSONArray(out)
            for (i in 0 until urlArray.length()) {
                val item = urlArray.getString(i)
                if (item.contains("http")) {
                    out = item
                    break
                }
            }
        } catch (e: JSONException) {
            PlayerLog.d("PlayerUrls", "url is not a json array, keep raw")
        }
        return out
    }
}
