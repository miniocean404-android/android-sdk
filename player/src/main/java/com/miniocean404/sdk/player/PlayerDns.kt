package com.miniocean404.sdk.player

import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

/** 每次解析读取当前 DoH 选择；引导客户端使用系统 DNS，避免递归解析 DoH 自身。 */
public class PlayerDns(
    private val bootstrapClient: OkHttpClient,
    private val servers: List<String>,
) : Dns {
    private val resolvers = ConcurrentHashMap<Int, DnsOverHttps>()

    override fun lookup(hostname: String): List<InetAddress> {
        val index = PlayerKv.get(PlayerKvKeys.DOH_URL, 0)
        if (index == 0) return Dns.SYSTEM.lookup(hostname)
        val url =
            servers.getOrNull(index - 1)
                ?: throw UnknownHostException("DoH 选项 $index 无效，无法解析 $hostname；请重新选择 DNS 服务")
        val resolver =
            resolvers.computeIfAbsent(index) {
                DnsOverHttps
                    .Builder()
                    .client(bootstrapClient)
                    .url(url.toHttpUrl())
                    .build()
            }
        return resolver.lookup(hostname)
    }
}
