package com.miniocean404.sdk.debugkit.environment

public class ModePresets(
    public val testEnvironmentId: String?,
    public val testSerialId: String? = null,
    public val testProtocols: Map<String, ProtocolChoice> = emptyMap(),
) {
    public fun select(
        presets: EnvironmentPresets,
        config: DebugEnvironmentConfig,
        mode: EnvironmentMode,
    ): DebugEnvironmentConfig {
        require(mode != EnvironmentMode.CUSTOM) { "自定义模式由手动配置决定" }
        val test = mode == EnvironmentMode.TEST
        val id = if (test) requireNotNull(testEnvironmentId) { "宿主尚未指定测试环境预设" } else presets.defaultEnvironmentId
        val definition = requireNotNull(presets.environments[id]) { "宿主未注册目标环境预设：$id" }
        val protocols = if (test) testProtocols else emptyMap()
        val unknown = protocols.keys - definition.services.keys
        require(unknown.isEmpty()) { "测试协议预设包含未知服务：" + unknown.joinToString() }
        val serial =
            if (test && testSerialId != null) {
                require(testSerialId.isNotBlank()) { "宿主测试 SN 预设 ID 为空" }
                SerialSelection(SerialSource.PRESET, testSerialId)
            } else {
                SerialSelection()
            }
        val mock = test && !config.disableMockOnColdStart && config.mockEnabled[id] == true
        return config.copy(
            enabled = true,
            environmentId = id,
            serviceOverrides = emptyMap(),
            protocol = ProtocolChoice.HTTPS,
            serviceProtocols = protocols,
            serial = serial,
            mode = mode,
            mockEnabled = config.mockEnabled + (id to mock),
        )
    }

    public fun actual(
        presets: EnvironmentPresets,
        config: DebugEnvironmentConfig,
    ): EnvironmentMode {
        if (config.mode == EnvironmentMode.CUSTOM) return EnvironmentMode.CUSTOM
        val expected =
            try {
                select(presets, config, config.mode)
            } catch (_: IllegalArgumentException) {
                // A previously selected test profile may no longer exist in this host version.
                return EnvironmentMode.CUSTOM
            }
        val id = expected.environmentId
        val matches =
            config.enabled && config.environmentId == id && config.serial == expected.serial &&
                config.serviceOverrides.isEmpty() && config.protocol == expected.protocol &&
                config.serviceProtocols == expected.serviceProtocols &&
                (config.mockEnabled[id] == true) == (expected.mockEnabled[id] == true)
        return if (matches) config.mode else EnvironmentMode.CUSTOM
    }
}
