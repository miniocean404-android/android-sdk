package com.miniocean404.sdk.debugkit.environment

import android.app.Activity
import android.content.Context
import android.os.Process
import com.miniocean404.sdk.debugkit.core.DebugHandoffStore
import com.miniocean404.sdk.infrastructure.environment.EnvironmentOwner
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.EnvironmentStartup
import com.miniocean404.sdk.infrastructure.storage.PartitionStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/** Provide a single instance from the diagnostic Application, before any provider or factory starts. */
public interface DebugSessionOwner : EnvironmentOwner {
    public val debugSession: DebugSession
    override val environmentStartup: EnvironmentStartup get() = debugSession.environmentStartup
}

public class DebugSession(
    context: Context,
    public val presets: EnvironmentPresets,
    private val resolve: (DebugEnvironmentConfig) -> EnvironmentSnapshot,
    private val openResources: suspend (EnvironmentSnapshot, DebugEnvironmentConfig) -> Unit,
    private val stopRequests: suspend () -> Unit,
    private val blockingProcesses: () -> List<String> = { emptyList() },
    public val storage: PartitionStorage = PartitionStorage(context),
) : EnvironmentOwner {
    private val store = EnvironmentConfigStore(context)
    private val journal = RestartJournal(context)
    private val lock = Mutex()
    private val process = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val current = MutableStateFlow<DebugEnvironmentConfig?>(null)
    private val problem = MutableStateFlow<String?>(null)
    private val notice = MutableStateFlow<String?>(null)
    private var version = 0L
    private var unreadableJournal = false
    public var initialSavePending: Boolean = false
        private set

    public val config: StateFlow<DebugEnvironmentConfig?> = current
    public val recovery: StateFlow<String?> = problem
    public val message: StateFlow<String?> = notice
    public var showCleanupReport: Boolean = false
        private set
    public override val environmentStartup: EnvironmentStartup = EnvironmentStartup { lock.withLock { launchBusiness() } }

    public fun preview(candidate: DebugEnvironmentConfig): EnvironmentSnapshot = resolve(candidate.migrate(presets))

    private suspend fun launchBusiness(): EnvironmentSnapshot {
        var stage = "读取交接记录"
        try {
            unreadableJournal = true
            val previous = journal.read()
            unreadableJournal = false
            val record =
                when (previous?.phase) {
                    null -> {
                        stage = "保存初始环境配置"
                        initializeDefaults()
                    }

                    RestartPhase.PREPARED -> {
                        journal.commit { checkNotNull(it).cancel(previous.operationId) }
                    }

                    RestartPhase.PENDING -> {
                        journal.advance(previous.operationId, RestartPhase.APPLYING)
                    }

                    RestartPhase.APPLIED -> {
                        previous
                    }

                    else -> {
                        stage = previous.phase.name + if (previous.cleanup) "，清理结果未确认，请核对报告" else ""
                        error("上次操作未完成")
                    }
                }
            stage = "校验配置"
            val original = store.read(record.targetVersion)
            val migrated = original.migrate(presets)
            val selected = if (migrated.enabled) migrated.environmentId else presets.defaultEnvironmentId
            val candidate =
                if (migrated.disableMockOnColdStart && migrated.mockEnabled[selected] == true) {
                    migrated.copy(mockEnabled = migrated.mockEnabled + (selected to false))
                } else {
                    migrated
                }
            val snapshot = preview(candidate)
            val target = if (candidate == original) record.targetVersion else save(candidate)
            stage = "打开目标分区"
            openResources(snapshot, candidate)
            stage = "提交生效版本"
            if (record.phase == RestartPhase.APPLYING || target != record.targetVersion || record.diagnostic != null) {
                journal.commit {
                    check(it == record)
                    val applied =
                        if (record.phase == RestartPhase.APPLYING) {
                            record.advance(record.operationId, RestartPhase.APPLIED)
                        } else {
                            record
                        }
                    applied.copy(targetVersion = target, diagnostic = null)
                }
            }
            stage = "校验生效记录"
            showCleanupReport = record.cleanup && record.phase == RestartPhase.APPLYING
            notice.value = checkpointNotice(if (showCleanupReport) "清理已结束，请查看逐项报告" else record.diagnostic)
            version = target
            current.value = candidate
            return snapshot
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            problem.value = "$stage 失败（${e.javaClass.simpleName}），业务尚未启动"
            throw e
        }
    }

    private suspend fun checkpointNotice(success: String?): String? {
        unreadableJournal = true
        val result =
            try {
                journal.checkpoint()
                success
            } catch (error: DebugHandoffStore.BackupFailure) {
                val reason = error.cause?.javaClass?.simpleName
                (success ?: "配置已生效") + "。交接备份失败（$reason），请检查存储后重启应用。"
            }
        unreadableJournal = false
        return result
    }

    private suspend fun initializeDefaults(): RestartRecord {
        initialSavePending = true
        val initial = presets.defaults()
        preview(initial)
        val first = save(initial)
        return journal
            .commit {
                check(it == null)
                RestartRecord(newId(), first, first, RestartPhase.APPLIED)
            }.also { initialSavePending = false }
    }

    private suspend fun save(candidate: DebugEnvironmentConfig): Long {
        val next =
            UUID
                .randomUUID()
                .mostSignificantBits
                .and(Long.MAX_VALUE)
                .coerceAtLeast(1)
        store.save(next, candidate)
        return next
    }

    /** Keep the transaction alive when the relay pauses and detaches the host window. */
    public fun apply(
        activity: Activity,
        expected: DebugEnvironmentConfig,
        candidate: DebugEnvironmentConfig,
        cleanup: (suspend () -> Unit)? = null,
    ) {
        submit {
            check(problem.value == null && current.value == expected) { "配置已变化，请重新预览" }
            val target = preview(candidate)
            val active = environmentStartup.requireReady()
            val next = if (candidate == expected) version else save(candidate)
            if (target.partitionKey == active.partitionKey && cleanup == null) {
                val success = "配置已生效，无需重启"
                if (next != version) {
                    journal.commit { old ->
                        check(old?.phase == RestartPhase.APPLIED && old.activeVersion == version)
                        RestartRecord(newId(), version, next, RestartPhase.APPLIED)
                    }
                    val feedback = checkpointNotice(success)
                    version = next
                    current.value = candidate
                    notice.value = feedback
                } else {
                    notice.value = success
                }
            } else {
                restart(activity, version, next, cleanup)
            }
        }
    }

    public fun recover(
        activity: Activity,
        usePrevious: Boolean,
    ) {
        submit {
            check(problem.value != null)
            val restore = unreadableJournal && usePrevious
            val state =
                if (restore) {
                    journal.restoreVerified { preview(store.read(it)) }.also { unreadableJournal = false }
                } else {
                    journal.read() ?: if (initialSavePending && !usePrevious) {
                        initializeDefaults()
                    } else {
                        error("交接记录不可用，请检查存储")
                    }
                }
            val target = if (usePrevious && !restore) state.oldVersion else state.targetVersion
            preview(store.read(target))
            restart(activity, state.activeVersion, target, null, state)
        }
    }

    public suspend fun cleanInactive(action: suspend () -> Unit) {
        check(lock.tryLock()) { "切换或清理正在进行" }
        try {
            check(problem.value == null && current.value != null)
            checkProcesses()
            withContext(Dispatchers.IO) { action() }
        } finally {
            lock.unlock()
        }
    }

    public fun dismissMessage() {
        notice.value = null
    }

    private fun submit(action: suspend () -> Unit) {
        if (!lock.tryLock()) {
            notice.value = "正在切换或清理，请稍后重试"
            return
        }
        process.launch {
            try {
                notice.value = null
                action()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (unreadableJournal && problem.value == null) {
                    problem.value = "校验生效记录失败（${e.javaClass.simpleName}），请检查存储或恢复上个版本"
                }
                notice.value =
                    when (e) {
                        is IllegalStateException -> e.message
                        else -> "提交失败（${e.javaClass.simpleName}），请检查配置和存储"
                    }
            } finally {
                lock.unlock()
            }
        }
    }

    private fun checkProcesses() {
        val blocked = blockingProcesses()
        check(blocked.isEmpty()) { "以下进程尚未停用：${blocked.joinToString()}" }
    }

    private suspend fun restart(
        activity: Activity,
        old: Long,
        next: Long,
        cleanup: (suspend () -> Unit)?,
        recoveryFrom: RestartRecord? = null,
    ) {
        checkProcesses()
        RestartRelay.validate(activity)
        val id = newId()
        journal.commit {
            if (recoveryFrom == null) {
                check(it?.phase == RestartPhase.APPLIED && it.activeVersion == old)
            } else {
                check(it == recoveryFrom)
            }
            RestartRecord(id, old, next, RestartPhase.PREPARED, cleanup = cleanup != null)
        }
        try {
            RestartRelay.awaitReady(activity, id)
            checkProcesses()
        } catch (e: Exception) {
            withContext(NonCancellable) {
                journal.commit {
                    val cancelled = checkNotNull(it).cancel(id)
                    recoveryFrom ?: cancelled
                }
            }
            throw e
        }
        journal.advance(id, RestartPhase.QUIESCING)
        try {
            if (current.value != null) {
                stopRequests()
                storage.stopAll(environmentStartup.requireReady().partitionKey)
            }
            cleanup?.invoke()
            journal.advance(id, RestartPhase.PENDING)
        } catch (e: Exception) {
            val reason = "停止写入或保存清理进度失败（${e.javaClass.simpleName}）"
            problem.value = reason
            journal.commit {
                check(it?.operationId == id && it.phase == RestartPhase.QUIESCING)
                it.copy(phase = RestartPhase.FAILED, diagnostic = reason)
            }
            throw e
        }
        Process.killProcess(Process.myPid())
    }

    private fun newId(): String = UUID.randomUUID().toString()
}
