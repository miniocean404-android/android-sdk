package com.miniocean404.sdk.debugkit.environment

import java.security.MessageDigest

/** The host owns the business serial source, format and service allowlist for this process. */
public class SerialPolicy(
    hostSerial: () -> String,
    presets: Map<String, String>,
    allowedServices: Set<String>,
    private val isValid: (String) -> Boolean,
) {
    private val host by lazy(hostSerial)
    private val testDevices = presets.toMap()
    private val services = allowedServices.toSet()

    init {
        require(testDevices.keys.none(String::isBlank)) { "测试设备缺少标识" }
        require(services.none(String::isBlank)) { "业务 SN 授权服务缺少标识" }
    }

    public val presetIds: Set<String> get() = testDevices.keys.toSet()
    public val supportsOverrides: Boolean get() = services.isNotEmpty()

    public fun value(selection: SerialSelection): String {
        require(selection.source == SerialSource.HOST || supportsOverrides) { "宿主尚未授权任何服务使用覆盖的业务 SN" }
        val value =
            when (selection.source) {
                SerialSource.HOST -> host
                SerialSource.PRESET -> requireNotNull(testDevices[selection.value]) { "测试设备已不可用，请重新选择" }
                SerialSource.CUSTOM -> requireNotNull(selection.value)
            }
        require(value.isNotBlank() && isValid(value)) { "业务 SN 不符合宿主格式要求" }
        return value
    }

    public fun identity(selection: SerialSelection): String =
        MessageDigest.getInstance("SHA-256").digest(value(selection).toByteArray(Charsets.UTF_8)).toHexString()

    public fun redactions(selection: SerialSelection): Set<String> =
        buildSet {
            addAll(testDevices.values.filter(String::isNotBlank))
            host.takeIf(String::isNotBlank)?.let(::add)
            if (selection.source == SerialSource.CUSTOM) selection.value?.let(::add)
        }

    public fun allowed(serviceId: String): Boolean = serviceId in services
}
