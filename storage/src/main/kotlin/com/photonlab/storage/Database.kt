package com.photonlab.storage

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "experiments")
internal data class ExperimentRow(
    @PrimaryKey val id: String,
    /** Scene JSON, as written by SceneCodec. */
    val scene: String,
    val updatedAtMillis: Long,
)

@Entity(tableName = "settings")
internal data class SettingRow(@PrimaryKey val name: String, val value: String)

/** A lesson the player has reached the end of. */
@Entity(tableName = "finished_lessons")
internal data class FinishedLessonRow(@PrimaryKey val lessonId: String, val finishedAtMillis: Long)

/** The best answer so far to one step that assesses something. */
@Entity(tableName = "answers", primaryKeys = ["lessonId", "stepId"])
internal data class AnswerRow(
    val lessonId: String,
    val stepId: String,
    val firstTry: Boolean,
    val answeredAtMillis: Long,
)

@Dao
internal interface ProgressDao {
    @Query("SELECT lessonId FROM finished_lessons")
    fun finished(): Flow<List<String>>

    @Query("SELECT * FROM answers")
    fun answers(): Flow<List<AnswerRow>>

    @Upsert
    suspend fun put(row: FinishedLessonRow)

    @Upsert
    suspend fun put(row: AnswerRow)

    @Query("SELECT firstTry FROM answers WHERE lessonId = :lessonId AND stepId = :stepId")
    suspend fun wasFirstTry(lessonId: String, stepId: String): Boolean?

    /** Repeating a lesson can improve an answer but never make it worse. */
    @Transaction
    suspend fun improve(row: AnswerRow) =
        put(row.copy(firstTry = row.firstTry || wasFirstTry(row.lessonId, row.stepId) == true))
}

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

@Database(
    entities = [ExperimentRow::class, SettingRow::class, FinishedLessonRow::class, AnswerRow::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
internal abstract class LabDatabase : RoomDatabase() {
    abstract fun experiments(): ExperimentDao
    abstract fun settings(): SettingDao
    abstract fun progress(): ProgressDao
}
