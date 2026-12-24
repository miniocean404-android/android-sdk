package com.miniocean404.sdkdemo.debugkit

import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase

@Entity
internal data class OpenedPartition(
    @PrimaryKey val id: Int = 1,
    val partitionKey: String,
)

@Dao
internal interface Partitions {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun remember(row: OpenedPartition)

    @Query("SELECT partitionKey FROM OpenedPartition WHERE id = 1")
    suspend fun key(): String
}

@Database(entities = [OpenedPartition::class], version = 1, exportSchema = false)
internal abstract class SampleDatabase : RoomDatabase() {
    abstract fun partition(): Partitions
}
