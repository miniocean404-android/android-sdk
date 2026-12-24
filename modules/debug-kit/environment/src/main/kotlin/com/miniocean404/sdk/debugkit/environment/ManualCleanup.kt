package com.miniocean404.sdk.debugkit.environment

import android.app.Activity
import android.content.Context
import com.miniocean404.sdk.debugkit.core.DebugPreferenceStore
import com.miniocean404.sdk.infrastructure.storage.PartitionResource
import com.miniocean404.sdk.infrastructure.storage.PartitionStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Use [id] for both PartitionStorage.track and registerHandler. Register active writers before use. */
public enum class CleanupCategory(
    public val id: String,
) {
    SESSION("session"),
    COOKIE("cookie"),
    USER_DATA("user-data"),
    DATABASE("database"),
    HTTP_CACHE("http-cache"),
    BUSINESS_CACHE("cache"),
    MOCK("mock"),
    CAPTURE("capture"),
}

public class CleanupItem internal constructor(
    public val resource: PartitionResource,
    public val bytes: Long?,
    public val measurementFailure: String? = null,
) {
    public fun affects(
        environmentId: String?,
        partitionKey: String?,
    ): Boolean =
        resource.partitionKey == partitionKey ||
            (resource.category == CleanupCategory.MOCK.id && resource.environmentId == environmentId)
}

public enum class CleanupStatus { NOT_STARTED, UNCONFIRMED, CLEARED, FAILED, UNMANAGED }

public class CleanupResult internal constructor(
    public val resource: PartitionResource,
    public val status: CleanupStatus,
    public val failure: String? = null,
)

public class ManualCleanup(
    context: Context,
    private val storage: PartitionStorage,
) {
    private val preferences = DebugPreferenceStore(context)

    public suspend fun inventory(): List<CleanupItem> =
        withContext(Dispatchers.IO) {
            val order = compareBy<PartitionResource>({ it.environmentId }, { it.partitionKey }, { it.category }, { it.logicalId })
            storage.resources().sortedWith(order).map { resource ->
                try {
                    val recognized = CleanupCategory.entries.any { it.id == resource.category }
                    CleanupItem(resource, if (recognized) storage.bytes(resource) else null)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    CleanupItem(resource, null, e.javaClass.simpleName)
                }
            }
        }

    public suspend fun confirm(
        session: DebugSession,
        activity: Activity?,
        expected: DebugEnvironmentConfig,
        items: List<CleanupItem>,
        retry: Boolean = false,
    ) {
        require(storage === session.storage)
        val selection = items.toList()
        require(selection.isNotEmpty())
        val current = session.environmentStartup.requireReady()
        if (selection.any { it.affects(current.environmentId, current.partitionKey) }) {
            session.apply(checkNotNull(activity) { "请从前台应用打开清理工具" }, expected, expected) {
                execute(selection, retry)
            }
        } else {
            session.cleanInactive {
                check(session.config.value == expected) { "配置已变化，请重新预览" }
                check(session.environmentStartup.requireReady() === current)
                // Closing the panel must not interrupt an already confirmed batch.
                withContext(NonCancellable) { execute(selection, retry) }
            }
        }
    }

    public suspend fun report(): List<CleanupResult> =
        withContext(Dispatchers.IO) {
            val raw = preferences.read(REPORT_KEY) ?: return@withContext emptyList()
            val rows = JSONArray(raw)
            List(rows.length()) { index ->
                val row = rows.getJSONArray(index)
                CleanupResult(
                    PartitionResource(row.getString(0), row.getString(1), row.getString(2), row.getString(3)),
                    CleanupStatus.valueOf(row.getString(4)),
                    if (row.isNull(5)) null else row.getString(5),
                )
            }
        }

    internal suspend fun execute(
        items: List<CleanupItem>,
        retry: Boolean = false,
    ): Unit =
        withContext(Dispatchers.IO) {
            val rows = if (retry) report().associateByTo(linkedMapOf()) { it.resource } else linkedMapOf()
            if (retry) check(items.all { rows[it.resource]?.status in retryableStatuses }) { "报告已变化，请重新预览" }
            items.forEach { rows[it.resource] = CleanupResult(it.resource, CleanupStatus.NOT_STARTED) }
            save(rows.values)
            for (item in items) {
                val resource = item.resource
                rows[resource] = CleanupResult(resource, CleanupStatus.UNCONFIRMED)
                save(rows.values)
                rows[resource] =
                    when {
                        item.measurementFailure != null -> {
                            CleanupResult(resource, CleanupStatus.FAILED, "统计失败（${item.measurementFailure}）")
                        }

                        item.bytes == null -> {
                            CleanupResult(resource, CleanupStatus.UNMANAGED)
                        }

                        else -> {
                            try {
                                // clear rechecks ownership and closes all registered writers under the storage lock.
                                val cleared = storage.clear(resource)
                                CleanupResult(resource, if (cleared) CleanupStatus.CLEARED else CleanupStatus.UNMANAGED)
                            } catch (e: Exception) {
                                if (e is CancellationException) throw e
                                CleanupResult(resource, CleanupStatus.FAILED, "停写或清理失败（${e.javaClass.simpleName}）")
                            }
                        }
                    }
                save(rows.values)
            }
        }

    private suspend fun save(results: Collection<CleanupResult>) {
        val rows = JSONArray()
        for (result in results) {
            val resource = result.resource
            rows.put(
                JSONArray(
                    listOf(
                        resource.environmentId,
                        resource.partitionKey,
                        resource.category,
                        resource.logicalId,
                        result.status.name,
                        result.failure,
                    ),
                ),
            )
        }
        preferences.write(REPORT_KEY, rows.toString())
    }

    private companion object {
        const val REPORT_KEY = "cleanup.report.v1"
        val retryableStatuses = setOf(CleanupStatus.FAILED, CleanupStatus.NOT_STARTED, CleanupStatus.UNCONFIRMED)
    }
}
