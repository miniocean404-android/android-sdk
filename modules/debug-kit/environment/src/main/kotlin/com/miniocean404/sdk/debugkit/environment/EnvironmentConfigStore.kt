package com.miniocean404.sdk.debugkit.environment

import android.content.Context
import com.miniocean404.sdk.debugkit.core.DebugConfigVersions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

public class EnvironmentConfigStore(
    context: Context,
) {
    private val versions = DebugConfigVersions(context)

    public suspend fun save(
        version: Long,
        config: DebugEnvironmentConfig,
    ): Unit =
        withContext(Dispatchers.IO) {
            val value = json.encodeToString(StoredConfig(schema = 1, version = version, config = config))
            val checked = decode(version, value)
            require(checked == config) { "Incomplete environment configuration" }
            versions.save(version, value)
            if (read(version) != checked) throw IOException("Stored environment configuration failed verification")
        }

    public suspend fun read(version: Long): DebugEnvironmentConfig =
        withContext(Dispatchers.IO) {
            decode(version, versions.read(version))
        }

    private fun decode(
        version: Long,
        value: String,
    ): DebugEnvironmentConfig {
        val record =
            try {
                json.decodeFromString<StoredConfig>(value)
            } catch (error: IllegalArgumentException) {
                // Serialization errors may include the input snippet, which can contain a device serial.
                throw IOException("Invalid environment configuration at version $version; recovery is required", error)
            }
        if (record.schema != 1 || record.version != version) throw IOException("Unsupported or mismatched configuration version $version")
        return record.config
    }

    @Serializable
    private data class StoredConfig(
        val schema: Int,
        val version: Long,
        val config: DebugEnvironmentConfig,
    )

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
