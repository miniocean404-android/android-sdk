package com.miniocean404.sdk.infrastructure.storage

import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

@Entity
internal data class Entry(
    @PrimaryKey val value: String,
)

@Dao
internal interface Entries {
    @Insert suspend fun add(entry: Entry)

    @Query("SELECT value FROM Entry ORDER BY value")
    suspend fun all(): List<String>
}

@Database(entities = [Entry::class], version = 1, exportSchema = false)
internal abstract class Records : RoomDatabase() {
    abstract fun entries(): Entries
}

internal class PartitionStorageTest {
    @Test
    fun sameLogicalDatabaseReopensWithOnlyItsOwnRows() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val storage = PartitionStorage(context)
            val device = UUID.randomUUID().toString()
            val snapshots = listOf("production", "staging").map { EnvironmentSnapshot(it, emptyMap(), device) }
            val names = snapshots.map { storage.databaseName(it, "records") }

            fun open(name: String) =
                Room
                    .databaseBuilder(context, Records::class.java, name)
                    .setDriver(BundledSQLiteDriver())
                    .build()
            try {
                names.forEachIndexed { index, name ->
                    val db = open(name)
                    try {
                        db.entries().add(Entry("item-$index"))
                    } finally {
                        db.close()
                    }
                }
                names.forEachIndexed { index, name ->
                    val db = open(name)
                    try {
                        assertEquals(listOf("item-$index"), db.entries().all())
                    } finally {
                        db.close()
                    }
                }
            } finally {
                names.forEach(context::deleteDatabase)
            }
        }
}
