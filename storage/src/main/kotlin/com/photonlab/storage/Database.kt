package com.photonlab.storage

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "experiments")
internal data class ExperimentRow(
    @PrimaryKey val id: String,
    /** [SceneCodec] JSON. */
    val scene: String,
    val updatedAtMillis: Long,
)

@Entity(tableName = "settings")
internal data class SettingRow(@PrimaryKey val name: String, val value: String)

@Dao
internal interface ExperimentDao {
    @Query("SELECT * FROM experiments WHERE id = :id")
    suspend fun find(id: String): ExperimentRow?

    @Upsert
    suspend fun put(row: ExperimentRow)
}

@Dao
internal interface SettingDao {
    @Query("SELECT * FROM settings")
    fun all(): Flow<List<SettingRow>>

    @Upsert
    suspend fun put(row: SettingRow)
}

@Database(entities = [ExperimentRow::class, SettingRow::class], version = 1)
internal abstract class LabDatabase : RoomDatabase() {
    abstract fun experiments(): ExperimentDao
    abstract fun settings(): SettingDao
}
