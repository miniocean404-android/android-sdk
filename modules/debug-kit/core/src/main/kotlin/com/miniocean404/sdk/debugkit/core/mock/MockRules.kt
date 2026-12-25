package com.miniocean404.sdk.debugkit.core.mock

import com.miniocean404.sdk.debugkit.core.DebugPreferenceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import java.security.MessageDigest

public class MockRules(
    private val preferences: DebugPreferenceStore,
) {
    private val lock = Mutex()
    private val state = MutableStateFlow<List<MockRule>>(emptyList())
    public val rules: StateFlow<List<MockRule>> = state
    private val detected = MutableStateFlow<Corruption?>(null)
    public val corruption: StateFlow<Corruption?> = detected.asStateFlow()

    /** Identifies the exact invalid rules observed during load without exposing their contents. */
    public class Corruption internal constructor(
        private val original: String,
    ) {
        internal fun verify(current: String?): String {
            if (current != original) throw IOException("Mock 规则已变化，请重新读取后确认隔离")
            return original
        }
    }

    private class InvalidMockRules(
        val corruption: Corruption,
        cause: IllegalArgumentException,
    ) : IOException("Mock 规则数据无效，请检查调试存储", cause)

    public suspend fun load(): Unit =
        withContext(Dispatchers.IO) {
            lock.withLock {
                detected.value = null
                try {
                    state.value = decode(preferences.read(KEY))
                } catch (error: InvalidMockRules) {
                    detected.value = error.corruption
                    throw error
                }
            }
        }

    public suspend fun isolateCorruptRules(expected: Corruption): Unit =
        withContext(Dispatchers.IO + NonCancellable) {
            lock.withLock {
                if (detected.value !== expected) throw IOException("Mock 规则的隔离确认已失效，请重新读取")
                val original = expected.verify(preferences.read(KEY))
                val digest = MessageDigest.getInstance("SHA-256").digest(original.toByteArray()).toHexString()
                preferences.update("$KEY.quarantine.$digest") { previous ->
                    if (previous != null && previous != original) throw IOException("保留的 Mock 规则原件不符，无法隔离")
                    original
                }
                // update syncs and reads back the backup before the active value can change.
                preferences.update(KEY) { current ->
                    expected.verify(current)
                    "[]"
                }
                state.value = emptyList()
                detected.value = null
            }
        }

    public suspend fun save(rule: MockRule): Unit =
        update { existing ->
            rule.validate()
            if (existing.any { it.id == rule.id }) existing.map { if (it.id == rule.id) rule else it } else existing + rule
        }

    public suspend fun remove(id: String): Unit = update { rules -> rules.filterNot { it.id == id } }

    public suspend fun move(
        id: String,
        offset: Int,
    ): Unit =
        update { rules ->
            val from = rules.indexOfFirst { it.id == id }
            require(from >= 0 && offset in setOf(-1, 1)) { "规则或排序方向无效" }
            val to = (from + offset).coerceIn(rules.indices)
            rules.toMutableList().apply { add(to, removeAt(from)) }
        }

    public suspend fun clear(environmentId: String): Unit = update { rules -> rules.filterNot { it.environmentId == environmentId } }

    public fun count(environmentId: String): Int = state.value.count { it.environmentId == environmentId }

    /** UTF-8 bytes of this environment's rule records, excluding shared MMKV and array overhead. */
    public fun bytes(environmentId: String): Long =
        state.value
            .asSequence()
            .filter { it.environmentId == environmentId }
            .sumOf {
                json
                    .encodeToString(it)
                    .toByteArray()
                    .size
                    .toLong()
            }

    public fun activeCount(
        environmentId: String,
        enabled: Boolean,
    ): Int = if (enabled) state.value.count { it.enabled && (it.environmentId == environmentId || it.serviceId != null) } else 0

    private suspend fun update(transform: (List<MockRule>) -> List<MockRule>): Unit =
        withContext(Dispatchers.IO + NonCancellable) {
            lock.withLock {
                val saved = preferences.update(KEY) { json.encodeToString(transform(decode(it))) }
                state.value = decode(saved)
            }
        }

    private fun decode(value: String?): List<MockRule> {
        if (value == null) return emptyList()
        try {
            val rules = json.decodeFromString<List<MockRule>>(value)
            rules.forEach(MockRule::validate)
            require(rules.map { it.id }.distinct().size == rules.size)
            return rules
        } catch (error: IllegalArgumentException) {
            throw InvalidMockRules(Corruption(value), error)
        }
    }

    private companion object {
        const val KEY = "mock.rules.v1"
        val json = Json { ignoreUnknownKeys = true }
    }
}
