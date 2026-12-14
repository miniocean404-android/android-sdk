package com.miniocean404.sdk.shared.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 最近使用条目。
 *
 * @param toolId 工具稳定标识
 * @param usedAtMillis 最近一次使用时间，用于跨重启排序
 */
@Serializable
public data class RecentTool(
    val toolId: String,
    val usedAtMillis: Long,
)

/**
 * 最近使用持久化。只保留最近 [MAX_RECENT] 个不同工具。
 */
@Singleton
public class RecentToolsRepository
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) {
        private val json = Json { ignoreUnknownKeys = true }

        public val recentTools: Flow<List<String>> =
            dataStore.data
                .catch { error ->
                    if (error is IOException) {
                        emit(
                            androidx.datastore.preferences.core
                                .emptyPreferences(),
                        )
                    } else {
                        throw error
                    }
                }.map { preferences ->
                    parseEntries(preferences[RECENT_TOOLS_KEY]).map(RecentTool::toolId)
                }

        /**
         * 记录一次工具使用。
         *
         * @param toolId 工具的稳定标识
         * @param usedAtMillis 调用方提供的时间戳，便于测试与排序
         */
        public suspend fun recordUse(
            toolId: String,
            usedAtMillis: Long,
        ) {
            dataStore.edit { preferences ->
                val existing =
                    parseEntries(preferences[RECENT_TOOLS_KEY])
                        .filterNot { it.toolId == toolId }
                val updated =
                    (listOf(RecentTool(toolId, usedAtMillis)) + existing)
                        .take(MAX_RECENT)
                preferences[RECENT_TOOLS_KEY] = json.encodeToString(updated)
            }
        }

        private fun parseEntries(raw: String?): List<RecentTool> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching { json.decodeFromString<List<RecentTool>>(raw) }.getOrDefault(emptyList())
        }

        public companion object {
            public const val MAX_RECENT: Int = 6
            private val RECENT_TOOLS_KEY = stringPreferencesKey("recent_tools")
        }
    }
