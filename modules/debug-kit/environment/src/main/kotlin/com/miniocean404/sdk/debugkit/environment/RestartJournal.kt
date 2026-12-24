package com.miniocean404.sdk.debugkit.environment

import android.content.Context
import com.miniocean404.sdk.debugkit.core.DebugHandoffStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal enum class RestartPhase { PREPARED, QUIESCING, PENDING, APPLYING, APPLIED, FAILED }

@Serializable
internal data class RestartRecord(
    val operationId: String,
    val oldVersion: Long,
    val targetVersion: Long,
    val phase: RestartPhase,
    val diagnostic: String? = null,
    val cleanup: Boolean = false,
) {
    init {
        require(operationId.isNotBlank() && oldVersion > 0 && targetVersion > 0)
    }

    val activeVersion: Long get() = if (phase == RestartPhase.APPLIED) targetVersion else oldVersion

    fun advance(
        id: String,
        next: RestartPhase,
    ): RestartRecord {
        check(operationId == id) { "过期的重启操作" }
        val expected =
            when (phase) {
                RestartPhase.PREPARED -> RestartPhase.QUIESCING
                RestartPhase.QUIESCING -> RestartPhase.PENDING
                RestartPhase.PENDING -> RestartPhase.APPLYING
                RestartPhase.APPLYING -> RestartPhase.APPLIED
                else -> error("重启操作已结束")
            }
        check(next == expected) { "重启阶段已变化，请检查交接状态" }
        return copy(phase = next)
    }

    fun cancel(id: String): RestartRecord {
        check(id == operationId && phase == RestartPhase.PREPARED) { "准备记录已失效" }
        return copy(targetVersion = oldVersion, phase = RestartPhase.APPLIED, diagnostic = "重启交接中断，保留原配置", cleanup = false)
    }
}

internal class RestartJournal(
    private val context: Context,
) {
    private val store = DebugHandoffStore(context)

    suspend fun read(): RestartRecord? = store.read()?.let { Json.decodeFromString<RestartRecord>(it) }

    suspend fun checkpoint(): Unit = store.checkpoint()

    suspend fun restoreVerified(validate: suspend (Long) -> Unit): RestartRecord {
        val text = store.recoveryRecord()
        val previous = Json.decodeFromString<RestartRecord>(text)
        check(previous.phase == RestartPhase.APPLIED) { "备份未完成生效确认" }
        validate(previous.activeVersion)
        store.restore(text) { raw ->
            try {
                Json.decodeFromString<RestartRecord>(raw)
                true
            } catch (_: IllegalArgumentException) {
                false
            }
        }
        return previous
    }

    suspend fun commit(change: (RestartRecord?) -> RestartRecord): RestartRecord {
        val text =
            store.update { previous ->
                val current = previous?.let { Json.decodeFromString<RestartRecord>(it) }
                Json.encodeToString(change(current))
            }
        val saved = Json.decodeFromString<RestartRecord>(text)
        RestartRelay.notifyChanged(context, saved.operationId)
        return saved
    }

    suspend fun advance(
        id: String,
        next: RestartPhase,
    ): RestartRecord = commit { checkNotNull(it).advance(id, next) }
}
