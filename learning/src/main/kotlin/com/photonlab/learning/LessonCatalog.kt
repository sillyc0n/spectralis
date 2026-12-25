package com.photonlab.learning

import com.photonlab.optics.Bench
import com.photonlab.optics.OpticalComponent
import com.photonlab.optics.PlaneMirror
import com.photonlab.optics.Receiver
import com.photonlab.optics.TransparentComponent
import com.photonlab.scenes.SceneCodec
import com.photonlab.scenes.UnreadableSceneException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

class InvalidLessonException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Every lesson, in teaching order, with its text in one language. */
class LessonCatalog(val lessons: List<Lesson>, val questions: List<ReviewQuestion>, private val texts: Map<String, String>) {
    operator fun get(id: String): Lesson? = lessons.find { it.id == id }

    /** A round of review, played like any other lesson. */
    fun review(round: List<ReviewQuestion>) = Lesson(REVIEW, REVIEW, REVIEW, emptyList(), emptyList(), round.map { it.step })

    fun chapterTitle(chapter: String) = text("chapter.$chapter")
    fun title(lesson: Lesson) = text("${lesson.id}.title")
    fun about(lesson: Lesson) = text("${lesson.id}.about")
    fun task(lesson: Lesson, step: Step) = text("${lesson.id}.${step.id}.task")
    fun done(lesson: Lesson, step: Step) = text("${lesson.id}.${step.id}.done")
    fun missed(lesson: Lesson, step: Step) = text("${lesson.id}.${step.id}.missed")
    fun hint(lesson: Lesson, step: Step) = text("${lesson.id}.${step.id}.hint")

    /** A stronger hint, for when the first wasn't enough. Questions have none: wrong answers explain themselves. */
    fun more(lesson: Lesson, step: Step) = text("${lesson.id}.${step.id}.more")

    /** Why option [index] isn't right. */
    fun wrong(lesson: Lesson, step: Step, index: Int) = text("${lesson.id}.${step.id}.wrong.$index")
    fun option(lesson: Lesson, step: Step, index: Int) = text("${lesson.id}.${step.id}.option.$index")

    /** Checked by [load], so a missing text can't reach a player. */
    private fun text(key: String) = texts[key] ?: throw InvalidLessonException("No text for $key")

    companion object {
        const val VERSION = 1

        /** Stands in for a lesson id in a round of review. */
        const val REVIEW = "review"
        private const val FALLBACK = "en"
        private val json = Json { classDiscriminator = "type" }

        /** Reads the lessons shipped with the app. [language] is a code such as "en". */
        fun load(language: String): LessonCatalog = load(language) { path ->
            LessonCatalog::class.java.getResourceAsStream("/lessons/$path")?.use { it.reader().readText() }
        }

        /** [read] returns a file's content, or null if there is no such file. */
        fun load(language: String, read: (String) -> String?): LessonCatalog = try {
            fun need(path: String) = read(path) ?: throw InvalidLessonException("Missing file $path")
            val index = json.decodeFromString<IndexDto>(need("index.json"))
            checkVersion("index", index.schemaVersion)
            val lessons = index.lessons.map { id ->
                val dto = json.decodeFromString<LessonDto>(need("$id.json"))
                checkVersion(id, dto.schemaVersion)
                if (dto.id != id) throw InvalidLessonException("$id.json declares the id ${dto.id}")
                dto.toLesson()
            }
            val review = json.decodeFromString<ReviewDto>(need("review.json"))
            checkVersion("review", review.schemaVersion)
            val questions = review.questions.map { ReviewQuestion(it.lesson, it.step.toStep()) }
            val texts = json.decodeFromString<Map<String, String>>(read("text/$language.json") ?: need("text/$FALLBACK.json"))
            LessonCatalog(lessons, questions, texts).also { it.validate() }
        } catch (e: IllegalArgumentException) { // includes SerializationException
            throw InvalidLessonException("Damaged lesson file", e)
        } catch (e: UnreadableSceneException) {
            throw InvalidLessonException("Damaged scene in a lesson", e)
        }

        private fun checkVersion(name: String, version: Int) {
            if (version != VERSION) throw InvalidLessonException("$name has unsupported version $version")
        }
    }
}

private fun LessonCatalog.validate() {
    fun check(ok: Boolean, message: () -> String) { if (!ok) throw InvalidLessonException(message()) }
    check(lessons.distinctBy { it.id }.size == lessons.size) { "Two lessons share an id" }
    for (q in questions) {
        check(this[q.lessonId] != null) { "Question ${q.step.id} belongs to no lesson" }
        check(q.step.shows != null && q.step.scene != null) { "Question ${q.step.id} needs a scene and something to assess" }
    }
    val seen = mutableSetOf<String>()
    for (lesson in lessons + listOfNotNull(review(questions).takeIf { questions.isNotEmpty() })) {
        check(seen.containsAll(lesson.prerequisites)) { "${lesson.id} comes before one of its prerequisites" }
        seen += lesson.id
        check(lesson.steps.isNotEmpty()) { "${lesson.id} has no steps" }
        check(lesson.steps.distinctBy { it.id }.size == lesson.steps.size) { "${lesson.id} repeats a step id" }
        title(lesson)
        if (lesson.id != LessonCatalog.REVIEW) { about(lesson); chapterTitle(lesson.chapter) }
        var bench: Bench? = null
        for (step in lesson.steps) {
            val where = "${lesson.id}.${step.id}"
            bench = step.scene ?: bench
            val scene = bench ?: throw InvalidLessonException("$where has no scene")
            fun part(id: String): OpticalComponent = scene[id] ?: throw InvalidLessonException("$where names a missing part, $id")
            (step.turnable + step.movable).forEach { part(it) }
            task(lesson, step)
            if (step !is Step.Read) { done(lesson, step); hint(lesson, step) }
            val objective = when (step) {
                is Step.Do -> step.objective
                is Step.Predict -> { missed(lesson, step); step.objective }
                is Step.Ask -> {
                    check(step.options >= 2 && step.correct in 0 until step.options) { "$where has impossible options" }
                    repeat(step.options) { option(lesson, step, it); if (it != step.correct) wrong(lesson, step, it) }
                    null
                }
                is Step.Read -> null
            } ?: continue
            more(lesson, step)
            check(step.turnable.isNotEmpty() || step.movable.isNotEmpty()) { "$where gives nothing to change" }
            when (objective) {
                is Objective.Receives -> check(part(objective.receiver) is Receiver) { "$where: not a receiver" }
                is Objective.ReceivesColour -> check(part(objective.receiver) is Receiver) { "$where: not a receiver" }
                is Objective.Incidence -> check(part(objective.component).let { it is PlaneMirror || it is TransparentComponent }) {
                    "$where: not a mirror or a transparent part"
                }
                is Objective.TotalReflection -> check(part(objective.component) is TransparentComponent) {
                    "$where: not a transparent part"
                }
            }
        }
    }
}

@Serializable
private data class IndexDto(val schemaVersion: Int, val lessons: List<String>)

@Serializable
private data class ReviewDto(val schemaVersion: Int, val questions: List<QuestionDto>)

@Serializable
private data class QuestionDto(val lesson: String, val step: StepDto)

@Serializable
private data class LessonDto(
    val schemaVersion: Int,
    val chapter: String,
    val id: String,
    val concept: String,
    val mathematics: List<String> = emptyList(),
    val prerequisites: List<String> = emptyList(),
    val steps: List<StepDto>,
) {
    fun toLesson() = Lesson(id, chapter, concept, mathematics, prerequisites, steps.map { it.toStep() })
}

@Serializable
private sealed interface StepDto {
    fun toStep(): Step
}

private fun JsonElement?.toBench(): Bench? = this?.let(SceneCodec::decode)

@Serializable
@SerialName("read")
private data class ReadDto(
    val id: String, val scene: JsonElement? = null, val overlay: Overlay = Overlay.None,
    val turnable: List<String> = emptyList(), val movable: List<String> = emptyList(),
) : StepDto {
    override fun toStep() = Step.Read(id, scene.toBench(), overlay, turnable, movable)
}

@Serializable
@SerialName("do")
private data class DoDto(
    val id: String, val scene: JsonElement? = null, val overlay: Overlay = Overlay.None,
    val turnable: List<String> = emptyList(), val movable: List<String> = emptyList(),
    val objective: Objective,
) : StepDto {
    override fun toStep() = Step.Do(id, scene.toBench(), overlay, turnable, movable, objective)
}

@Serializable
@SerialName("ask")
private data class AskDto(
    val id: String, val scene: JsonElement? = null, val overlay: Overlay = Overlay.None,
    val turnable: List<String> = emptyList(), val movable: List<String> = emptyList(),
    val competency: Competency, val options: Int, val correct: Int, val dark: Boolean = false,
) : StepDto {
    override fun toStep() = Step.Ask(id, scene.toBench(), overlay, turnable, movable, competency, options, correct, dark)
}

@Serializable
@SerialName("predict")
private data class PredictDto(
    val id: String, val scene: JsonElement? = null, val overlay: Overlay = Overlay.None,
    val turnable: List<String> = emptyList(), val movable: List<String> = emptyList(),
    val competency: Competency, val objective: Objective,
) : StepDto {
    override fun toStep() = Step.Predict(id, scene.toBench(), overlay, turnable, movable, competency, objective)
}
