package com.miniocean404.sdk.debugkit.okhttp

import android.util.AtomicFile
import android.util.JsonReader
import android.util.JsonToken
import com.miniocean404.sdk.debugkit.core.network.NetworkRecord
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.DigestInputStream
import java.security.MessageDigest

internal class NetworkHistoryException(
    message: String,
) : IOException(message)

internal class NetworkHistoryFile(
    private val directory: File,
    private val legacy: File,
) {
    private val file = AtomicFile(File(directory, "network-history.v1"))
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    private var migrated: String? = null
    var importingLegacy = false
        private set

    fun restore(options: CaptureOptions): List<NetworkRecord> {
        importingLegacy = false
        val existing = read()
        if (!legacy.exists()) return saveIfNeeded(existing, options)
        importingLegacy = true
        val digest = digestLegacy()
        if (digest == migrated) {
            val retained = saveIfNeeded(existing, options)
            removeLegacy(digest)
            return retained
        }
        val hasher = MessageDigest.getInstance("SHA-256")
        val imported =
            DigestInputStream(legacy.inputStream(), hasher).bufferedReader().use { input ->
                val reader = JsonReader(input)
                reader.beginObject()
                var records: List<NetworkRecord>? = null
                while (reader.hasNext()) {
                    if (reader.nextName() != "records") {
                        reader.skipValue()
                        continue
                    }
                    require(records == null)
                    reader.beginArray()
                    records =
                        buildList {
                            while (reader.hasNext()) {
                                val record = legacyRecord(reader.element(0).jsonObject, options.bodyBytes)
                                if (options.enabled) add(record)
                            }
                        }
                    reader.endArray()
                }
                reader.endObject()
                require(reader.peek() == JsonToken.END_DOCUMENT)
                requireNotNull(records)
            }
        if (hasher.digest().hex() != digest) throw NetworkHistoryException("旧记录在迁移期间改变，请重试")
        val combined = (existing + imported).distinct()
        val records = write(combined, options, digest)
        migrated = digest
        removeLegacy(digest)
        return records
    }

    private fun removeLegacy(expected: String) {
        if (digestLegacy() != expected || !legacy.delete()) throw NetworkHistoryException("旧记录清理失败，请重试")
        importingLegacy = false
    }

    private fun digestLegacy(): String {
        val hash = MessageDigest.getInstance("SHA-256")
        legacy.inputStream().use { input ->
            val buffer = ByteArray(16384)
            while (true) {
                val length = input.read(buffer)
                if (length < 0) break
                hash.update(buffer, 0, length)
            }
        }
        return hash.digest().hex()
    }

    private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }

    private fun legacyRecord(
        raw: JsonObject,
        limit: Int,
    ): NetworkRecord {
        val fields = (legacyDefaults + raw).toMutableMap()
        val stage = fields["failureStage"]
        if (stage != null && stage != JsonNull &&
            com.miniocean404.sdk.debugkit.core.network.NetworkFailureStage.entries
                .none { it.name == stage.jsonPrimitive.content }
        ) {
            fields["failureStage"] = JsonPrimitive("Unknown")
        }
        val old = json.decodeFromJsonElement(NetworkRecord.serializer(), JsonObject(fields))

        fun body(
            value: String?,
            truncated: Boolean,
            contentType: String?,
        ): String? = if (value != null && truncated) "[旧正文已截断，无法安全脱敏]" else NetworkRedaction.body(value, contentType, limit)
        return old.copy(
            logicalRequestId = "legacy-${old.startedAtMillis}-${old.id}",
            method = old.method.takeIf { it in standardMethods } ?: "OTHER",
            url = NetworkRedaction.url(old.url),
            requestHeaders = NetworkRedaction.headers(old.requestHeaders),
            responseHeaders = NetworkRedaction.headers(old.responseHeaders),
            requestBody =
                body(
                    old.requestBody,
                    old.requestBodyTruncated,
                    old.requestHeaders
                        .firstOrNull {
                            it.name.equals("Content-Type", true)
                        }?.value,
                ),
            responseBody =
                body(
                    old.responseBody,
                    old.responseBodyTruncated,
                    old.responseHeaders
                        .firstOrNull {
                            it.name.equals("Content-Type", true)
                        }?.value,
                ),
            redirectChain = old.redirectChain.map(NetworkRedaction::url),
            errorMessage = old.errorMessage?.let { "旧记录未保留原始异常消息" },
            environmentId = null,
            partitionKey = null,
            mockRuleName = null,
        )
    }

    private fun JsonReader.element(depth: Int): JsonElement {
        require(depth < 16)
        return when (peek()) {
            JsonToken.BEGIN_OBJECT -> {
                buildJsonObject {
                    beginObject()
                    while (hasNext()) {
                        val key = nextName()
                        if ((depth == 0 && key !in legacyFields) || (depth > 0 && key != "name" && key != "value")) {
                            skipValue()
                        } else {
                            put(key, element(depth + 1))
                        }
                    }
                    endObject()
                }
            }

            JsonToken.BEGIN_ARRAY -> {
                buildJsonArray {
                    beginArray()
                    while (this@element.hasNext()) add(element(depth + 1))
                    endArray()
                }
            }

            JsonToken.NULL -> {
                nextNull()
                JsonNull
            }

            JsonToken.BOOLEAN -> {
                JsonPrimitive(nextBoolean())
            }

            JsonToken.NUMBER -> {
                JsonPrimitive(nextLong())
            }

            JsonToken.STRING -> {
                JsonPrimitive(nextString())
            }

            else -> {
                throw NetworkHistoryException("旧记录格式无效")
            }
        }
    }

    private fun read(): List<NetworkRecord> {
        val input =
            try {
                file.openRead()
            } catch (failure: FileNotFoundException) {
                if (file.baseFile.exists()) throw failure
                return emptyList()
            }
        return input.bufferedReader().use { reader ->
            val header = requireNotNull(reader.readLine())
            require(header.startsWith(PREFIX))
            migrated = header.removePrefix(PREFIX).takeUnless { it == "-" }?.also { require(it.matches(Regex("[0-9a-f]{64}"))) }
            reader.lineSequence().map { json.decodeFromString(NetworkRecord.serializer(), it) }.toList()
        }
    }

    private fun saveIfNeeded(
        records: List<NetworkRecord>,
        options: CaptureOptions,
    ): List<NetworkRecord> {
        if (records.isEmpty()) return records
        if (options.enabled && records.size <= options.count && file.baseFile.length() <= options.diskBytes) return records
        return write(records, options)
    }

    fun bytes(
        records: List<NetworkRecord>,
        key: String,
    ): Long =
        records.filter { it.partitionKey == key }.sumOf {
            json
                .encodeToString(NetworkRecord.serializer(), it)
                .toByteArray()
                .size
                .toLong() + 1
        }

    fun write(
        records: List<NetworkRecord>,
        options: CaptureOptions,
        source: String? = migrated,
    ): List<NetworkRecord> {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) throw NetworkHistoryException("无法创建历史记录目录")
        val stream = file.startWrite()
        val retained = mutableListOf<NetworkRecord>()
        val checksum = MessageDigest.getInstance("SHA-256")
        try {
            val output = java.security.DigestOutputStream(stream, checksum).buffered()
            val header = (PREFIX + (source ?: "-") + "\n").toByteArray()
            output.write(header)
            var used = header.size.toLong()
            if (options.enabled) {
                for (record in records.sortedByDescending { it.startedAtMillis }) {
                    val line = json.encodeToString(NetworkRecord.serializer(), record).toByteArray()
                    val bytes = line.size + 1L
                    if (bytes > options.diskBytes - header.size) continue
                    if (bytes > options.diskBytes - used) break
                    used += bytes
                    output.write(line)
                    output.write(10)
                    retained += record
                    if (retained.size == options.count) break
                }
            }
            output.flush()
            stream.fd.sync()
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
        val actual = MessageDigest.getInstance("SHA-256")
        DigestInputStream(file.openRead(), actual).use { input ->
            val buffer = ByteArray(16384)
            while (input.read(buffer) != -1) Unit
        }
        if (!actual.digest().contentEquals(checksum.digest())) throw NetworkHistoryException("历史记录落盘校验失败")
        return retained
    }

    private companion object {
        const val PREFIX = "debugkit-network-v1:"
        val standardMethods = setOf("GET", "HEAD", "PUT", "POST", "DELETE", "PATCH", "OPTIONS", "TRACE", "CONNECT")
        val legacyDefaults =
            Json
                .parseToJsonElement(
                    """{"requestBody":null,"responseBody":null,"requestBodyTruncated":false,"responseBodyTruncated":false,
                        "statusCode":null,"redirectChain":[],"retryCount":0,"attemptCount":1,"failureStage":null,"errorMessage":null}""",
                ).jsonObject
        val legacyFields =
            legacyDefaults.keys +
                setOf("id", "logicalRequestId", "method", "url", "requestHeaders", "responseHeaders", "durationMillis", "startedAtMillis")
    }
}
