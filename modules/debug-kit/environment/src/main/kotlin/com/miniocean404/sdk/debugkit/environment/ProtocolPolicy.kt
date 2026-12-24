package com.miniocean404.sdk.debugkit.environment

import android.security.NetworkSecurityPolicy
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress

/** Grants are complete HTTP service base URLs. testSerial means this service accepts the selected test value. */
public class ProtocolPolicy(
    public val httpTargets: Map<String, Set<String>>,
    public val requiresSerial: Set<String>,
) {
    private val grants =
        httpTargets.mapValues { (_, addresses) ->
            addresses.mapTo(mutableSetOf()) { address ->
                ServiceAddress.parse(address).url.also {
                    require(!it.isHttps) { "明文白名单必须使用 HTTP 测试地址" }
                }
            }
        }
    private val serialServices = requiresSerial.toSet()

    public fun validate(
        serviceId: String,
        target: ServiceAddress,
        testSerial: Boolean,
    ) {
        if (target.url.isHttps) return
        require(target.url in grants[serviceId].orEmpty()) { "$serviceId 未授权此 HTTP 测试地址，请使用 HTTPS 或选择已登记的测试地址" }
        require(serviceId !in serialServices || testSerial) { "$serviceId 需要已获准的测试 SN，请先选择测试设备" }
        require(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(target.url.host)) {
            "$serviceId 的 HTTP 地址被 Android 网络安全策略拒绝，请使用 HTTPS 或核对调试构建域名配置"
        }
    }
}
