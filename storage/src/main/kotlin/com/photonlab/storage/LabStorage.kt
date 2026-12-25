package com.photonlab.storage

import android.content.Context
import androidx.room.Room
import com.photonlab.optics.Bench
import com.photonlab.scenes.SceneCodec
import com.photonlab.scenes.UnreadableSceneException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

data class LabSettings(val snapToHoles: Boolean = true)

sealed interface LoadedExperiment {
    data object None : LoadedExperiment
    data class Found(val bench: Bench) : LoadedExperiment

    /** Saved data exists but can't be read. The original has been copied aside, not discarded. */
    data object Unreadable : LoadedExperiment
}

interface ExperimentRepository {
    suspend fun load(id: String): LoadedExperiment
    suspend fun save(id: String, bench: Bench)
}

interface SettingsRepository {
    val settings: Flow<LabSettings>
    suspend fun setSnapToHoles(on: Boolean)
}

data class Answer(val lessonId: String, val stepId: String, val firstTry: Boolean)

data class Progress(val finishedLessons: Set<String> = emptySet(), val answers: List<Answer> = emptyList())

interface ProgressRepository {
    val progress: Flow<Progress>
    suspend fun recordAnswer(answer: Answer)
    suspend fun finishLesson(lessonId: String)
}

/** Everything the app keeps on the device. Create one per process. */
class LabStorage internal constructor(private val db: LabDatabase) {
    constructor(context: Context) : this(
        Room.databaseBuilder(context.applicationContext, LabDatabase::class.java, "photon-lab.db").build(),
    )

    val experiments: ExperimentRepository = object : ExperimentRepository {
        override suspend fun load(id: String): LoadedExperiment {
            val row = db.experiments().find(id) ?: return LoadedExperiment.None
            return try {
                LoadedExperiment.Found(SceneCodec.decode(row.scene))
            } catch (_: UnreadableSceneException) {
                db.experiments().put(row.copy(id = "$id.unreadable.${row.updatedAtMillis}"))
                LoadedExperiment.Unreadable
            }
        }

        override suspend fun save(id: String, bench: Bench) =
            db.experiments().put(ExperimentRow(id, SceneCodec.encode(bench), System.currentTimeMillis()))
    }

    val settings: SettingsRepository = object : SettingsRepository {
        override val settings: Flow<LabSettings> = db.settings().all().map { rows ->
            val values = rows.associate { it.name to it.value }
            LabSettings(snapToHoles = values[SNAP]?.toBooleanStrictOrNull() ?: LabSettings().snapToHoles)
        }.distinctUntilChanged()

        override suspend fun setSnapToHoles(on: Boolean) = db.settings().put(SettingRow(SNAP, on.toString()))
    }

    val progress: ProgressRepository = object : ProgressRepository {
        override val progress: Flow<Progress> =
            combine(db.progress().finished(), db.progress().answers()) { finished, answers ->
                Progress(finished.toSet(), answers.map { Answer(it.lessonId, it.stepId, it.firstTry) })
            }.distinctUntilChanged()

        override suspend fun recordAnswer(answer: Answer) = db.progress().improve(
            AnswerRow(answer.lessonId, answer.stepId, answer.firstTry, System.currentTimeMillis()),
        )

        override suspend fun finishLesson(lessonId: String) =
            db.progress().put(FinishedLessonRow(lessonId, System.currentTimeMillis()))
    }

    fun close() = db.close()

    private companion object {
        const val SNAP = "snapToHoles"
    }
}
