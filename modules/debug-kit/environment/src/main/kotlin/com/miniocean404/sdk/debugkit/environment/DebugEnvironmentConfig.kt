package com.miniocean404.sdk.debugkit.environment

import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import kotlinx.serialization.Serializable

@Serializable
public enum class ProtocolChoice { FOLLOW, HTTP, HTTPS }

@Serializable
public enum class EnvironmentMode { TEST, PRODUCTION, CUSTOM }

@Serializable
public enum class SerialSource { HOST, PRESET, CUSTOM }

@Serializable
public data class SerialSelection(
    public val source: SerialSource = SerialSource.HOST,
    public val value: String? = null,
) {
    init {
        require(if (source == SerialSource.HOST) value == null else !value.isNullOrBlank()) { "Invalid serial selection" }
    }

    override fun toString(): String = "SerialSelection(source=$source)"
}

@Serializable
public data class EnvironmentDefinition(
    public val displayName: String,
    public val services: Map<String, String>,
) {
    init {
        require(displayName.isNotBlank()) { "Missing environment display name" }
        require(services.keys.none(String::isBlank)) { "Missing service ID" }
        services.values.forEach(ServiceAddress::parse)
    }
}

public data class EnvironmentPresets(
    public val version: Int,
    public val defaultEnvironmentId: String,
    public val environments: Map<String, EnvironmentDefinition>,
) {
    init {
        require(version > 0) { "Invalid host preset version" }
        require(defaultEnvironmentId in environments && environments.keys.none(String::isBlank)) { "Invalid host environment ID" }
    }

    public fun defaults(): DebugEnvironmentConfig = DebugEnvironmentConfig(defaultEnvironmentId, version)
}

@Serializable
public data class DebugEnvironmentConfig(
    public val environmentId: String,
    public val presetVersion: Int,
    public val enabled: Boolean = true,
    public val customEnvironments: Map<String, EnvironmentDefinition> = emptyMap(),
    public val serviceOverrides: Map<String, String> = emptyMap(),
    public val protocol: ProtocolChoice = ProtocolChoice.FOLLOW,
    public val serviceProtocols: Map<String, ProtocolChoice> = emptyMap(),
    public val serial: SerialSelection = SerialSelection(),
    public val mode: EnvironmentMode = EnvironmentMode.CUSTOM,
    public val mockEnabled: Map<String, Boolean> = emptyMap(),
    public val disableMockOnColdStart: Boolean = false,
) {
    init {
        require(environmentId.isNotBlank() && presetVersion > 0) { "Invalid environment ID or preset version" }
        require(customEnvironments.keys.none(String::isBlank)) { "Missing custom environment ID" }
        require(serviceOverrides.keys.none(String::isBlank) && serviceProtocols.keys.none(String::isBlank)) { "Missing service ID" }
        require(mockEnabled.keys.none(String::isBlank)) { "Missing Mock environment ID" }
        serviceOverrides.values.forEach(ServiceAddress::parse)
    }

    public fun migrate(presets: EnvironmentPresets): DebugEnvironmentConfig {
        require(presetVersion <= presets.version) { "Saved configuration requires a newer host preset" }
        selectedDefinition(presets)
        return copy(presetVersion = presets.version)
    }

    public fun resolve(
        presets: EnvironmentPresets,
        deviceIdentityId: String,
        bind: (serviceId: String, target: ServiceAddress) -> ServiceBinding,
    ): EnvironmentSnapshot {
        require(presets.version == presetVersion) { "Migrate the saved configuration before using the new host preset" }
        val selected = selectedDefinition(presets)
        val definition = if (enabled) selected else presets.environments.getValue(presets.defaultEnvironmentId)
        val targetPrefixes = mutableSetOf<String>()
        val services =
            definition.services.mapValues { (id, presetAddress) ->
                val base = ServiceAddress.parse(if (enabled) serviceOverrides[id] ?: presetAddress else presetAddress)
                val perService = serviceProtocols[id]?.takeUnless { it == ProtocolChoice.FOLLOW }
                val scheme = if (enabled) perService ?: protocol else ProtocolChoice.FOLLOW
                val target =
                    when (scheme) {
                        ProtocolChoice.FOLLOW -> base
                        ProtocolChoice.HTTP -> base.withScheme("http")
                        ProtocolChoice.HTTPS -> base.withScheme("https")
                    }
                bind(id, target).also { binding ->
                    require(binding.target.url == target.url && binding.target.explicitPort == target.explicitPort) {
                        "Host service policy returned a different target for $id"
                    }
                    val prefix =
                        binding.target.url
                            .toString()
                            .substringBefore('?')
                            .removeSuffix("/")
                    require(targetPrefixes.add(prefix)) { "多个服务使用了同一个目标地址，请区分主机、端口或路径前缀" }
                }
            }
        return EnvironmentSnapshot(if (enabled) environmentId else presets.defaultEnvironmentId, services, deviceIdentityId)
    }

    private fun selectedDefinition(presets: EnvironmentPresets): EnvironmentDefinition {
        val conflicts = customEnvironments.keys.intersect(presets.environments.keys)
        require(conflicts.isEmpty()) { "Custom environments conflict with host preset IDs: $conflicts" }
        val knownServices =
            presets.environments
                .getValue(presets.defaultEnvironmentId)
                .services.keys
        for ((id, definition) in customEnvironments + presets.environments) {
            require(definition.services.keys == knownServices) { "Service IDs of environment $id differ from the host service catalog" }
        }
        val selected =
            requireNotNull(customEnvironments[environmentId] ?: presets.environments[environmentId]) {
                "Saved environment no longer exists: $environmentId"
            }
        val unknown = (serviceOverrides.keys + serviceProtocols.keys) - selected.services.keys
        require(unknown.isEmpty()) { "Unknown service overrides: $unknown" }
        return selected
    }
}
