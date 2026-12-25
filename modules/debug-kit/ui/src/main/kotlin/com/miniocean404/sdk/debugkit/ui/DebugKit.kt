package com.miniocean404.sdk.debugkit.ui

import android.content.Context
import com.miniocean404.sdk.debugkit.core.DebugPreferenceStore
import com.miniocean404.sdk.debugkit.core.mock.MockRules
import com.miniocean404.sdk.debugkit.environment.CleanupCategory
import com.miniocean404.sdk.debugkit.environment.DebugEnvironmentConfig
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.DebugSessionOwner
import com.miniocean404.sdk.debugkit.environment.EnvironmentPresets
import com.miniocean404.sdk.debugkit.environment.ModePresets
import com.miniocean404.sdk.debugkit.environment.ProtocolPolicy
import com.miniocean404.sdk.debugkit.environment.SerialPolicy
import com.miniocean404.sdk.debugkit.environment.SerialSelection
import com.miniocean404.sdk.debugkit.environment.SerialSource
import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import com.miniocean404.sdk.debugkit.okhttp.MockInterceptor
import com.miniocean404.sdk.debugkit.okhttp.NetworkRedaction
import com.miniocean404.sdk.debugkit.okhttp.PersistentNetworkStore
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import com.miniocean404.sdk.infrastructure.storage.PartitionResource
import com.miniocean404.sdk.infrastructure.storage.PartitionStorage
import com.miniocean404.sdk.infrastructure.storage.ResourceHandler

public interface DebugKitOwner : DebugSessionOwner {
    public val debugKit: DebugKit
    override val debugSession: DebugSession get() = debugKit.session
}

public class DebugKit(
    context: Context,
    private val presets: EnvironmentPresets,
    internal val modes: ModePresets = ModePresets(null),
    public val serial: SerialPolicy? = null,
    private val protocol: ProtocolPolicy = ProtocolPolicy(emptyMap(), emptySet()),
    openResources: suspend (EnvironmentSnapshot, DebugEnvironmentConfig) -> Unit = { _, _ -> },
    stopRequests: suspend () -> Unit = {},
    blockingProcesses: () -> List<String> = { emptyList() },
    storage: PartitionStorage = PartitionStorage(context),
) {
    internal val rules = MockRules(DebugPreferenceStore(context))
    internal val history = PersistentNetworkStore(context)
    internal var sensitiveSerials: Set<String> = emptySet()
        private set

    public val session: DebugSession =
        DebugSession(
            context,
            presets,
            ::resolve,
            openResources = { snapshot, config ->
                sensitiveSerials = serial?.redactions(config.serial).orEmpty()
                NetworkRedaction.replaceSerialNumbers(sensitiveSerials)
                rules.load()
                history.initialize()
                DebugNetwork.bindStore(history)
                val id = snapshot.environmentId
                DebugNetwork.mockInterceptor = MockInterceptor(rules.rules, { id }) { enabled(id, config) }
                registerHistory(storage, snapshot)
                openResources(snapshot, config)
            },
            stopRequests = stopRequests,
            blockingProcesses = blockingProcesses,
            storage = storage,
        )

    private fun enabled(
        id: String,
        initial: DebugEnvironmentConfig,
    ): Boolean = (session.config.value ?: initial).mockEnabled[id] == true

    private fun resolve(config: DebugEnvironmentConfig): EnvironmentSnapshot {
        val selection = config.serial
        val override = selection.source != SerialSource.HOST
        require(!override || serial != null) { "宿主尚未接入业务 SN" }
        val identity = serial?.identity(selection) ?: "host"
        val hostSerial = serial?.value(SerialSelection())
        val effectiveSerial = if (override) serial?.value(selection) else hostSerial
        val test = effectiveSerial != hostSerial
        val production = presets.environments.getValue(presets.defaultEnvironmentId)
        val snapshot =
            config.resolve(presets, identity) { id, target ->
                val source = ServiceAddress.parse(production.services.getValue(id))
                val registered = presets.environments.values.any { ServiceAddress.parse(it.services.getValue(id)).url == target.url }
                val cleartext = !target.url.isHttps
                val allowed = serial?.allowed(id) == true
                protocol.validate(id, target, test && allowed)
                val trusted = registered || cleartext
                ServiceBinding(
                    source,
                    target,
                    credentialScope = id.takeIf { trusted },
                    allowCleartext = cleartext,
                    allowDeviceSerial = trusted && allowed && (!cleartext || test),
                )
            }
        require(!override || snapshot.services.values.any { it.allowDeviceSerial }) {
            "没有允许使用所选业务 SN 的目标服务"
        }
        require(listOfNotNull(hostSerial, effectiveSerial).none { snapshot.environmentId.contains(it, ignoreCase = true) }) {
            "环境 ID 不能包含业务 SN，请使用独立的环境标识"
        }
        return snapshot
    }

    private suspend fun registerHistory(
        storage: PartitionStorage,
        snapshot: EnvironmentSnapshot,
    ) {
        val capture = CleanupCategory.CAPTURE.id
        val mock = CleanupCategory.MOCK.id
        storage.registerHandler(
            capture,
            "requests",
            object : ResourceHandler {
                override fun owns(resource: PartitionResource): Boolean = resource.category == capture && resource.logicalId == "requests"

                override suspend fun bytes(resource: PartitionResource): Long = history.bytes(resource.partitionKey)

                override suspend fun clear(resource: PartitionResource): Unit = history.clearPartition(resource.partitionKey)
            },
        )
        storage.track(snapshot, capture, "requests")
        // Rules belong to an environment, independent of its service address and identity partitions.
        storage.registerHandler(
            mock,
            "rules",
            object : ResourceHandler {
                override fun owns(resource: PartitionResource): Boolean = resource.category == mock && resource.logicalId == "rules"

                override suspend fun bytes(resource: PartitionResource): Long = rules.bytes(resource.environmentId)

                override suspend fun clear(resource: PartitionResource): Unit = rules.clear(resource.environmentId)
            },
        )
        if (storage.resources().none { it.category == mock && it.environmentId == snapshot.environmentId && it.logicalId == "rules" }) {
            storage.track(snapshot, mock, "rules")
        }
    }
}
