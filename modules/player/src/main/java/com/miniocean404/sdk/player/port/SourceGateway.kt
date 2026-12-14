package com.miniocean404.sdk.player.port

import com.miniocean404.sdk.player.model.ParseOption
import com.miniocean404.sdk.player.model.SourceInfo
import org.json.JSONObject

public interface SourceGateway {
    public fun source(key: String): SourceInfo?

    public fun parseOptions(): List<ParseOption>

    public fun saveCurrentSourceKey(key: String)

    public fun clearCurrentSourceKey()

    public fun vipParseFlags(): List<String>?

    public fun noAdByFlag(flag: String?): Boolean

    public fun checkReplaceProxy(url: String): String

    public fun localProxyAddress(loopback: Boolean): String

    public fun newPlayFetcher(): PlayFetcher

    public suspend fun fetchText(
        url: String,
        headers: Map<String, String>,
    ): String

    public fun putM3u8Content(content: String): String

    public fun hostScriptFor(url: String): String

    public fun publishDashData(base64: String)

    public fun defaultParse(): ParseOption?

    public fun jsonExt(
        key: String,
        jxs: LinkedHashMap<String, String>,
        url: String,
    ): JSONObject?

    public fun jsonExtMix(
        flag: String,
        key: String,
        name: String,
        jxs: LinkedHashMap<String, HashMap<String, String>>,
        url: String,
    ): JSONObject?

    public fun superParseBuildTargets(
        jxs: LinkedHashMap<String, HashMap<String, String>>,
        flag: String,
    ): Any?

    public fun superParse(
        jxs: LinkedHashMap<String, HashMap<String, String>>,
        flag: String,
        webUrl: String,
        targets: Any?,
    ): JSONObject

    public fun superParseJsonJx(
        targets: Any?,
        webUrl: String,
    ): JSONObject?

    public fun isVideoForParse(
        source: SourceInfo?,
        webUrl: String,
        url: String,
    ): Boolean

    public fun stopSuperParse()

    public fun isFilterForParse(
        webUrl: String,
        url: String,
    ): Boolean

    public fun isHeaderSendable(
        key: String,
        value: String,
    ): Boolean

    public fun adHostsRegex(): HashMap<String, ArrayList<String>>
}
