package com.spectralis.learning

import com.spectralis.optics.Bench
import com.spectralis.optics.OpticalComponent
import com.spectralis.optics.TraceResult
import com.spectralis.optics.Vec2
import com.spectralis.optics.trace
import com.spectralis.waves.WaveSetup

/** Where the player is within a step. */
enum class Phase {
    Working,

    /** A prediction was wrong. The light is on now, and the player steers by it. */
    Missed,
    Solved,
}

/** One answered step, recorded as evidence for a [competency]. */
data class Evidence(val lessonId: String, val stepId: String, val competency: Competency, val firstTry: Boolean)

/** One player's way through one lesson. Immutable: every action returns the session that follows it. */
data class LessonSession(
    val lesson: Lesson,
    val stepIndex: Int,
    val bench: Bench,
    /** The wave bench, if that is what this step uses; [bench] is empty then. */
    val waves: WaveSetup?,
    val phase: Phase,
    val wrongOptions: Set<Int>,
    val misses: Int,
    /** 0: none, 1: the hint, 2: the stronger one too. */
    val hintLevel: Int,
    /** The wrong option chosen last, to explain. */
    val lastWrong: Int?,
) {
    val step: Step get() = lesson.steps[stepIndex]
    val isLastStep: Boolean get() = stepIndex == lesson.steps.lastIndex

    /** A prediction is made in the dark. */
    val lightOn: Boolean
        get() = phase != Phase.Working || when (val step = step) {
            is Step.Predict -> false
            is Step.Ask -> !step.dark
            is Step.Do, is Step.Read -> true
        }

    val hintShown: Boolean get() = hintLevel > 0

    /** Whether asking for a hint would show anything new. */
    val hasMoreHints: Boolean get() = hintLevel < if (step is Step.Ask) 1 else 2

    /** Null while the light is off, and on the wave bench. */
    val light: TraceResult? by lazy { if (lightOn && waves == null) trace(bench) else null }

    /** A prediction that has come true stays as it is. */
    private val unlocked: Boolean get() = step !is Step.Predict || phase != Phase.Solved

    fun canTurn(id: String) = unlocked && id in step.turnable
    fun canMove(id: String) = unlocked && (id in step.movable || id in step.slides)

    val canContinue: Boolean get() = phase == Phase.Solved

    /** Set once this step is solved, if it shows a competency. */
    val evidence: Evidence?
        get() = step.shows?.takeIf { phase == Phase.Solved }
            ?.let { Evidence(lesson.id, step.id, it, firstTry = misses == 0 && wrongOptions.isEmpty()) }

    fun turn(id: String, radians: Double): LessonSession {
        val part = bench[id]?.takeIf { canTurn(id) } ?: return this
        return changed(bench.replacing(part.withPose(part.pose.turnedTo(radians))), null)
    }

    fun move(id: String, to: Vec2): LessonSession {
        val part = bench[id]?.takeIf { canMove(id) } ?: return this
        val place = if (id in step.slides) alongRail(part, to.x) else bench.clamp(to)
        return changed(bench.replacing(part.withPose(part.pose.at(place))), null)
    }

    private fun alongRail(part: OpticalComponent, x: Double): Vec2 {
        val here = part.pose.position
        val others = bench.components.filter { it !== part }.map { it.pose.position.x }
        val from = others.filter { it < here.x }.maxOrNull()?.plus(Bench.HOLE_PITCH) ?: (-bench.width / 2)
        val to = others.filter { it > here.x }.minOrNull()?.minus(Bench.HOLE_PITCH) ?: (bench.width / 2)
        return Vec2(x.coerceIn(minOf(from, here.x), maxOf(to, here.x)), here.y)
    }

    /** What the player may change on the wave bench now. */
    val controls: List<WaveControl> get() = if (unlocked && waves != null) step.controls else emptyList()

    /** [to] must be one of the choices of a control the step allows. */
    fun adjust(to: WaveSetup): LessonSession {
        val now = waves ?: return this
        return if (controls.any { to in it.choices(now) }) changed(bench, to) else this
    }

    private fun Objective.isMetBy(bench: Bench, waves: WaveSetup?) = if (waves != null) isMet(waves) else isMet(trace(bench))

    /**
     * A "do" step is solved exactly while its objective holds; turning past the answer undoes it. After a missed
     * prediction, reaching the objective solves the step for good.
     */
    private fun changed(next: Bench, waves: WaveSetup?): LessonSession {
        val step = step
        val result = when {
            step is Step.Do -> if (step.objective.isMetBy(next, waves)) Phase.Solved else Phase.Working
            step is Step.Predict && phase == Phase.Missed && step.objective.isMetBy(next, waves) -> Phase.Solved
            else -> phase
        }
        return copy(bench = next, waves = waves, phase = result)
    }

    fun choose(option: Int): LessonSession {
        val step = step as? Step.Ask ?: return this
        return when {
            phase == Phase.Solved || option in wrongOptions || option !in 0 until step.options -> this
            option == step.correct -> copy(phase = Phase.Solved)
            else -> copy(wrongOptions = wrongOptions + option, lastWrong = option)
        }
    }

    fun switchLightOn(): LessonSession {
        val step = step as? Step.Predict ?: return this
        if (phase != Phase.Working) return this
        return if (step.objective.isMetBy(bench, waves)) copy(phase = Phase.Solved)
        else copy(phase = Phase.Missed, misses = 1).showHint()
    }

    fun showHint(): LessonSession = if (hasMoreHints) copy(hintLevel = hintLevel + 1) else this

    /** The next step, or null if this one isn't solved or was the last. */
    fun next(): LessonSession? = if (canContinue && !isLastStep) at(lesson, stepIndex + 1, this) else null

    companion object {
        fun start(lesson: Lesson): LessonSession = at(lesson, 0, null)

        private fun at(lesson: Lesson, index: Int, before: LessonSession?): LessonSession {
            val step = lesson.steps[index]
            val waves = step.waves ?: before?.waves?.takeIf { step.scene == null }
            val bench = if (waves != null) Bench(components = emptyList()) else step.scene ?: before?.bench ?: throw InvalidLessonException("${lesson.id}.${step.id} has no scene")
            // There is nothing to solve in a step that is only read.
            val phase = if (step is Step.Read) Phase.Solved else Phase.Working
            return LessonSession(lesson, index, bench, waves, phase, emptySet(), 0, hintLevel = 0, lastWrong = null)
        }
    }
}
