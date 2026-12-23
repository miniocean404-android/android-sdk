package com.miniocean404.sdk.infrastructure.environment

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.URI
import java.net.URISyntaxException
import java.security.MessageDigest
import java.util.Collections

public class ServiceAddress private constructor(
    public val url: HttpUrl,
    public val explicitPort: Int?,
) {
    public fun withScheme(scheme: String): ServiceAddress {
        require(scheme == "http" || scheme == "https") { "Unsupported service protocol" }
        return ServiceAddress(
            url
                .newBuilder()
                .scheme(scheme)
                .port(explicitPort ?: HttpUrl.defaultPort(scheme))
                .build(),
            explicitPort,
        )
    }

    public companion object {
        public fun parse(value: String): ServiceAddress {
            val uri =
                try {
                    URI(value)
                } catch (_: URISyntaxException) {
                    throw IllegalArgumentException("Invalid service address syntax")
                }
            val authority = requireNotNull(uri.rawAuthority) { "Missing service authority" }
            require('@' !in authority && uri.rawFragment == null) { "Service addresses cannot include credentials or fragments" }
            val portField = authority.substringAfterLast(']').substringAfterLast(':', "")
            require(!authority.endsWith(':')) { "Empty service port" }
            val explicitPort =
                portField.takeIf { it.isNotEmpty() }?.let {
                    requireNotNull(it.toIntOrNull()?.takeIf { port -> port in 1..65535 }) { "Invalid service port" }
                }
            val url = requireNotNull(value.toHttpUrlOrNull()) { "Invalid HTTP(S) service address" }
            return ServiceAddress(url, explicitPort)
        }
    }
}

public class ServiceBinding(
    public val source: ServiceAddress,
    public val target: ServiceAddress,
    public val credentialScope: String? = null,
    public val allowCleartext: Boolean = false,
    public val allowDeviceSerial: Boolean = false,
    allowedRedirectServiceIds: Set<String> = emptySet(),
) {
    public val allowedRedirectServiceIds: Set<String> = Collections.unmodifiableSet(allowedRedirectServiceIds.toSortedSet())

    init {
        require(credentialScope == null || credentialScope.isNotBlank()) { "Empty credential scope" }
        require(target.url.isHttps || allowCleartext) { "Cleartext target is outside the allowed service policy" }
    }
}

public class EnvironmentSnapshot(
    public val environmentId: String,
    services: Map<String, ServiceBinding>,
    public val deviceIdentityId: String,
) {
    public val services: Map<String, ServiceBinding> = Collections.unmodifiableMap(services.toSortedMap())

    init {
        require(environmentId.isNotBlank() && deviceIdentityId.isNotBlank()) { "Missing environment or device identity" }
        require(this.services.keys.none(String::isBlank)) { "Missing service ID" }
        require(this.services.values.all { this.services.keys.containsAll(it.allowedRedirectServiceIds) }) { "Unknown redirect service ID" }
    }

    public val partitionKey: String = buildPartitionKey()

    public fun service(id: String): ServiceBinding = requireNotNull(services[id]) { "Unknown service ID: $id" }

    private fun buildPartitionKey(): String {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            fun field(value: String) {
                val encoded = value.toByteArray(Charsets.UTF_8)
                output.writeInt(encoded.size)
                output.write(encoded)
            }
            field(environmentId)
            field(deviceIdentityId)
            output.writeInt(services.size)
            for ((id, service) in services) {
                field(id)
                field(service.source.url.toString())
                field(service.target.url.toString())
                field(service.credentialScope.orEmpty())
                output.writeBoolean(service.allowCleartext)
                output.writeBoolean(service.allowDeviceSerial)
                output.writeInt(service.allowedRedirectServiceIds.size)
                service.allowedRedirectServiceIds.forEach(::field)
            }
        }
        return MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()).toHexString()
    }
}
