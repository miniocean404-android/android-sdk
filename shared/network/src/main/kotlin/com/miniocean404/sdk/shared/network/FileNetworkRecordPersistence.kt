package com.miniocean404.sdk.shared.network

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val RECORD_FILE_NAME = "network-records.json"
private const val SETTINGS_FILE_NAME = "network-record-settings.json"

@Serializable
private data class PersistedRecordFile(
    val records: List<PersistedRecord> = emptyList(),
)

@Serializable
private data class PersistedRecord(
    val id: Long,
    val logicalRequestId: String,
    val method: String,
    val url: String,
    val requestHeaders: List<PersistedHeader>,
    val responseHeaders: List<PersistedHeader>,
    val requestBody: String? = null,
    val responseBody: String? = null,
    val requestBodyTruncated: Boolean = false,
    val responseBodyTruncated: Boolean = false,
    val statusCode: Int? = null,
    val durationMillis: Long,
    val startedAtMillis: Long,
    val redirectChain: List<String> = emptyList(),
    val retryCount: Int = 0,
    val attemptCount: Int = 1,
    val failureStage: String? = null,
    val errorMessage: String? = null,
)

@Serializable
private data class PersistedHeader(
    val name: String,
    val value: String,
)

@Serializable
private data class PersistedSettings(
    val enabled: Boolean = true,
    val bodyLimitBytes: Int = DEFAULT_BODY_LIMIT_BYTES,
)

/**
 * debug 持久化实现。数据只写入应用私有目录，release 不会构造此对象。
 */
@Singleton
public class FileNetworkRecordPersistence
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : NetworkRecordPersistence {
        private val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
        private val recordFile = File(context.filesDir, RECORD_FILE_NAME)
        private val settingsFile = File(context.filesDir, SETTINGS_FILE_NAME)

        override fun load(): List<NetworkRecord> =
            runCatching {
                if (!recordFile.exists()) return emptyList()
                val decoded = json.decodeFromString<PersistedRecordFile>(recordFile.readText())
                decoded.records.map(::toRecord)
            }.getOrDefault(emptyList())

        override fun save(records: List<NetworkRecord>) {
            runCatching {
                val payload = PersistedRecordFile(records.map(::toPersisted))
                recordFile.writeText(json.encodeToString(payload))
            }
        }

        override fun loadEnabled(): Boolean =
            runCatching {
                if (!settingsFile.exists()) {
                    true
                } else {
                    json.decodeFromString<PersistedSettings>(settingsFile.readText()).enabled
                }
            }.getOrDefault(true)

        override fun saveEnabled(enabled: Boolean) {
            saveSettings(readSettings().copy(enabled = enabled))
        }

        override fun loadBodyLimit(): Int =
            runCatching {
                if (!settingsFile.exists()) {
                    DEFAULT_BODY_LIMIT_BYTES
                } else {
                    json.decodeFromString<PersistedSettings>(settingsFile.readText()).bodyLimitBytes
                }
            }.getOrDefault(DEFAULT_BODY_LIMIT_BYTES)

        override fun saveBodyLimit(bytes: Int) {
            saveSettings(readSettings().copy(bodyLimitBytes = bytes))
        }

        private fun readSettings(): PersistedSettings =
            runCatching {
                if (!settingsFile.exists()) {
                    PersistedSettings()
                } else {
                    json.decodeFromString<PersistedSettings>(settingsFile.readText())
                }
            }.getOrDefault(PersistedSettings())

        private fun saveSettings(settings: PersistedSettings) {
            runCatching { settingsFile.writeText(json.encodeToString(settings)) }
        }

        private fun toRecord(persisted: PersistedRecord): NetworkRecord =
            NetworkRecord(
                id = persisted.id,
                logicalRequestId = persisted.logicalRequestId,
                method = persisted.method,
                url = persisted.url,
                requestHeaders = persisted.requestHeaders.map { NetworkHeader(it.name, it.value) },
                responseHeaders = persisted.responseHeaders.map { NetworkHeader(it.name, it.value) },
                requestBody = persisted.requestBody,
                responseBody = persisted.responseBody,
                requestBodyTruncated = persisted.requestBodyTruncated,
                responseBodyTruncated = persisted.responseBodyTruncated,
                statusCode = persisted.statusCode,
                durationMillis = persisted.durationMillis,
                startedAtMillis = persisted.startedAtMillis,
                redirectChain = persisted.redirectChain,
                retryCount = persisted.retryCount,
                attemptCount = persisted.attemptCount,
                failureStage = persisted.failureStage?.let { runCatching { NetworkFailureStage.valueOf(it) }.getOrNull() },
                errorMessage = persisted.errorMessage,
            )

        private fun toPersisted(record: NetworkRecord): PersistedRecord =
            PersistedRecord(
                id = record.id,
                logicalRequestId = record.logicalRequestId,
                method = record.method,
                url = record.url,
                requestHeaders = record.requestHeaders.map { PersistedHeader(it.name, it.value) },
                responseHeaders = record.responseHeaders.map { PersistedHeader(it.name, it.value) },
                requestBody = record.requestBody,
                responseBody = record.responseBody,
                requestBodyTruncated = record.requestBodyTruncated,
                responseBodyTruncated = record.responseBodyTruncated,
                statusCode = record.statusCode,
                durationMillis = record.durationMillis,
                startedAtMillis = record.startedAtMillis,
                redirectChain = record.redirectChain,
                retryCount = record.retryCount,
                attemptCount = record.attemptCount,
                failureStage = record.failureStage?.name,
                errorMessage = record.errorMessage,
            )
    }
