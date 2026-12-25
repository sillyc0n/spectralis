package com.photonlab.learning

import com.photonlab.optics.Bench
import com.photonlab.optics.TraceResult
import com.photonlab.optics.Vec2
import com.photonlab.optics.trace

/** Where the player is within a step. */
enum class Phase { Working, Missed, Solved }

/** One answered step, recorded as evidence for a [competency]. */
data class Evidence(val lessonId: String, val stepId: String, val competency: Competency, val firstTry: Boolean)

/** One player's way through one lesson. Immutable: every action returns the session that follows it. */
data class LessonSession(
    val lesson: Lesson,
    val stepIndex: Int,
    val bench: Bench,
    val phase: Phase,
    val wrongOptions: Set<Int>,
    val misses: Int,
    val hintShown: Boolean,
) {
    val step: Step get() = lesson.steps[stepIndex]
    val isLastStep: Boolean get() = stepIndex == lesson.steps.lastIndex

    /** A prediction is made in the dark. */
    val lightOn: Boolean get() = step !is Step.Predict || phase != Phase.Working

    /** Null while the light is off. */
    val light: TraceResult? by lazy { if (lightOn) trace(bench) else null }

    /** Once the light shows how a prediction turned out, nothing moves until the next try. */
    private val unlocked: Boolean get() = step !is Step.Predict || phase == Phase.Working

    fun canTurn(id: String) = unlocked && id in step.turnable
    fun canMove(id: String) = unlocked && id in step.movable

    val canContinue: Boolean get() = phase == Phase.Solved

    /** Set once this step is solved, if it shows a competency. */
    val evidence: Evidence?
        get() = step.shows?.takeIf { phase == Phase.Solved }
            ?.let { Evidence(lesson.id, step.id, it, firstTry = misses == 0 && wrongOptions.isEmpty()) }

    fun turn(id: String, radians: Double): LessonSession {
        val part = bench[id]?.takeIf { canTurn(id) } ?: return this
        return changed(bench.replacing(part.withPose(part.pose.turnedTo(radians))))
    }

    fun move(id: String, to: Vec2): LessonSession {
        val part = bench[id]?.takeIf { canMove(id) } ?: return this
        return changed(bench.replacing(part.withPose(part.pose.at(bench.clamp(to)))))
    }

    /** A "do" step is solved exactly while its objective holds; turning past the answer undoes it. */
    private fun changed(next: Bench): LessonSession {
        val step = step
        return copy(
            bench = next,
            phase = if (step is Step.Do) (if (step.objective.isMet(trace(next))) Phase.Solved else Phase.Working) else phase,
        )
    }

    fun choose(option: Int): LessonSession {
        val step = step as? Step.Ask ?: return this
        return when {
            phase == Phase.Solved || option in wrongOptions || option !in 0 until step.options -> this
            option == step.correct -> copy(phase = Phase.Solved)
            else -> copy(wrongOptions = wrongOptions + option, hintShown = true)
        }
    }

    fun switchLightOn(): LessonSession {
        val step = step as? Step.Predict ?: return this
        if (phase != Phase.Working) return this
        return if (step.objective.isMet(trace(bench))) copy(phase = Phase.Solved)
        else copy(phase = Phase.Missed, misses = misses + 1)
    }

    /** Back into the dark, with everything where the player left it and the hint now showing. */
    fun tryAgain(): LessonSession = if (phase == Phase.Missed) copy(phase = Phase.Working, hintShown = true) else this

    fun showHint(): LessonSession = copy(hintShown = true)

    /** The next step, or null if this one isn't solved or was the last. */
    fun next(): LessonSession? = if (canContinue && !isLastStep) at(lesson, stepIndex + 1, bench) else null

    companion object {
        fun start(lesson: Lesson): LessonSession = at(lesson, 0, null)

        private fun at(lesson: Lesson, index: Int, before: Bench?): LessonSession {
            val step = lesson.steps[index]
            val bench = step.scene ?: before ?: throw InvalidLessonException("${lesson.id}.${step.id} has no scene")
            // There is nothing to solve in a step that is only read.
            val phase = if (step is Step.Read) Phase.Solved else Phase.Working
            return LessonSession(lesson, index, bench, phase, emptySet(), 0, hintShown = false)
        }
    }
}
