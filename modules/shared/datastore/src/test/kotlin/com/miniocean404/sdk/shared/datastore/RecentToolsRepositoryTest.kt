package com.miniocean404.sdk.shared.datastore

import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecentToolsRepositoryTest {
    @get:Rule
    val directory = TemporaryFolder()

    @Test
    fun `旧记录按稳定标识恢复并在再次使用后去重置顶`() =
        runBlocking {
            val key = stringPreferencesKey("recent_tools")
            val job = Job()
            try {
                // Windows 的 File.renameTo 无法覆盖旧文件，改用 Okio 的原子替换。
                val file = directory.root.resolve("recent.preferences_pb").toOkioPath()
                val store =
                    PreferenceDataStoreFactory.create(
                        storage = OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) { file },
                        scope = CoroutineScope(Dispatchers.IO + job),
                    )
                store.edit {
                    it[key] =
                        """
                        [
                          {"toolId":"TvBox","usedAtMillis":3},
                          {"toolId":"Player","usedAtMillis":2},
                          {"toolId":"QrCode","usedAtMillis":1}
                        ]
                        """.trimIndent()
                }
                val repository = RecentToolsRepository(store)
                assertEquals(listOf("TvBox", "Player", "QrCode"), repository.recentTools.first())

                repository.recordUse("QrCode", 4)
                assertEquals(listOf("QrCode", "TvBox", "Player"), RecentToolsRepository(store).recentTools.first())
            } finally {
                job.cancelAndJoin()
            }
        }
}
