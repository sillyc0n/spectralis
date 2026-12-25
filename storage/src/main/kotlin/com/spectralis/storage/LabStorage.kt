package com.spectralis.storage

import android.content.Context
import androidx.room.Room
import com.spectralis.optics.Bench
import com.spectralis.scenes.SceneCodec
import com.spectralis.scenes.UnreadableSceneException
import com.spectralis.scenes.WaveCodec
import com.spectralis.waves.WaveSetup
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

/** Setups of the wave bench. */
interface WaveRepository {
    /** Null if nothing readable is saved. A setup is four choices, so a damaged one isn't worth keeping aside. */
    suspend fun load(id: String): WaveSetup?
    suspend fun save(id: String, waves: WaveSetup)
}

interface SettingsRepository {
    val settings: Flow<LabSettings>
    suspend fun setSnapToHoles(on: Boolean)
}

data class Answer(val lessonId: String, val stepId: String, val firstTry: Boolean)

/** How well a review question is remembered: right answers in a row, and when to ask again. */
data class QuestionMemory(val questionId: String, val streak: Int, val dueAtMillis: Long)

data class Progress(
    /** Lessons, with when each was last finished. */
    val finishedLessons: Map<String, Long> = emptyMap(),
    val answers: List<Answer> = emptyList(),
    val memories: List<QuestionMemory> = emptyList(),
)

interface ProgressRepository {
    val progress: Flow<Progress>
    suspend fun recordAnswer(answer: Answer)
    suspend fun finishLesson(lessonId: String, atMillis: Long = System.currentTimeMillis())
    suspend fun remember(memory: QuestionMemory)
}

/** Everything the app keeps on the device. Create one per process. */
class LabStorage internal constructor(private val db: LabDatabase) {
    constructor(context: Context) : this(
        Room.databaseBuilder(context.applicationContext, LabDatabase::class.java, "spectralis.db").build(),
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

    val waves: WaveRepository = object : WaveRepository {
        private fun key(id: String) = "waves/$id"

        override suspend fun load(id: String): WaveSetup? = try {
            db.experiments().find(key(id))?.let { WaveCodec.decode(it.scene) }
        } catch (_: UnreadableSceneException) {
            null
        }

        override suspend fun save(id: String, waves: WaveSetup) =
            db.experiments().put(ExperimentRow(key(id), WaveCodec.encode(waves), System.currentTimeMillis()))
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
            combine(db.progress().finished(), db.progress().answers(), db.progress().memories()) { finished, answers, memories ->
                Progress(
                    finished.associate { it.lessonId to it.finishedAtMillis },
                    answers.map { Answer(it.lessonId, it.stepId, it.firstTry) },
                    memories.map { QuestionMemory(it.questionId, it.streak, it.dueAtMillis) },
                )
            }.distinctUntilChanged()

        override suspend fun recordAnswer(answer: Answer) = db.progress().improve(
            AnswerRow(answer.lessonId, answer.stepId, answer.firstTry, System.currentTimeMillis()),
        )

        override suspend fun finishLesson(lessonId: String, atMillis: Long) =
            db.progress().put(FinishedLessonRow(lessonId, atMillis))

        override suspend fun remember(memory: QuestionMemory) =
            db.progress().put(MemoryRow(memory.questionId, memory.streak, memory.dueAtMillis))
    }

    fun close() = db.close()

    private companion object {
        const val SNAP = "snapToHoles"
    }
}
