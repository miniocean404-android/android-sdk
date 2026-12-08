package com.miniocean404.sdk.player.usecase

import android.webkit.WebView
import com.miniocean404.sdk.player.PatternPool
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.model.SourceInfo
import java.io.UnsupportedEncodingException
import java.net.URLEncoder

public class WebParseUseCase {
    public fun getWebPlayUrlIfNeeded(webPlayUrl: String?): String? {
        if (webPlayUrl != null && !webPlayUrl.contains("127.0.0.1:9978") && webPlayUrl.contains(".m3u8")) {
            try {
                val urlEncode = URLEncoder.encode(webPlayUrl, "UTF-8")
                PlayerLog.i("echo-BOM-------")
                return PlayerGateways.source().localProxyAddress(true) + "proxy?go=bom&url=" + urlEncode
            } catch (e: UnsupportedEncodingException) {
                PlayerLog.e("WebParseUseCase", e)
            }
        }
        return webPlayUrl
    }

    public fun evaluateScript(
        sourceBean: SourceInfo?,
        url: String?,
        webView: WebView?,
    ) {
        if (sourceBean == null || url == null) return
        var clickSelector = sourceBean.clickSelector?.trim { it <= ' ' } ?: ""
        clickSelector = if (clickSelector.isEmpty()) PlayerGateways.source().hostScriptFor(url) else clickSelector
        if (clickSelector.isNotEmpty()) {
            val selector: String
            if (clickSelector.contains(";") && !clickSelector.endsWith(";")) {
                val parts = PatternPool.get(";").split(clickSelector, 2)
                if (!url.contains(parts[0])) {
                    return
                }
                selector = parts[1].trim { it <= ' ' }
            } else {
                selector = clickSelector.trim { it <= ' ' }
            }
            val js = selector
            PlayerLog.i("echo-javascript:$js")
            if (webView != null) {
                webView.evaluateJavascript(js, null)
            }
        }
    }
}
