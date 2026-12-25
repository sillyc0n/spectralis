package com.spectralis.learning

import com.spectralis.optics.Angles
import com.spectralis.optics.Bench
import com.spectralis.optics.HitKind
import com.spectralis.optics.TraceResult
import com.spectralis.waves.WaveSetup
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs

/** Three separate things a player can show. Solving a "do" step shows none of them. */
@Serializable
enum class Competency {
    /** Say what happened. */
    @SerialName("observation") Observation,

    /** Say why it happened. */
    @SerialName("explanation") Explanation,

    /** Say what will happen, before seeing it. */
    @SerialName("prediction") Prediction,
}

/** How much help is drawn on the bench at each reflection. */
@Serializable
enum class Overlay {
    @SerialName("none") None,
    @SerialName("normal") Normal,
    @SerialName("angles") Angles,

    /** Where parallel light meets, on both sides of each lens. */
    @SerialName("focus") Focus,
}

/** A condition on what the simulation found. It reads results and never works out any optics itself. */
@Serializable
sealed interface Objective {
    /** For the ray bench. */
    fun isMet(light: TraceResult): Boolean = false

    /** For the wave bench. */
    fun isMet(waves: WaveSetup): Boolean = false

    /** Neighbouring bright lines are this far apart on the screen. */
    @Serializable
    @SerialName("lineSpacing")
    data class LineSpacing(val fromMillimetres: Double, val toMillimetres: Double) : Objective {
        override fun isMet(waves: WaveSetup) = waves.lineSpacing.isBetween(fromMillimetres, toMillimetres)
    }

    /** The bright lines are sharp: darkness begins no further than this from the middle of a line. */
    @Serializable
    @SerialName("sharpLines")
    data class SharpLines(val atMostMillimetres: Double) : Objective {
        override fun isMet(waves: WaveSetup) = waves.lineHalfWidth.isBetween(0.0, atMostMillimetres)
    }

    /** The middle band of a single slit is this wide on the screen. */
    @Serializable
    @SerialName("bandWidth")
    data class BandWidth(val fromMillimetres: Double, val toMillimetres: Double) : Objective {
        override fun isMet(waves: WaveSetup) = waves.bandWidth.isBetween(fromMillimetres, toMillimetres)
    }

    /** [receiver] collects at least [atLeast] watts. */
    @Serializable
    @SerialName("receives")
    data class Receives(val receiver: String, val atLeast: Double) : Objective {
        override fun isMet(light: TraceResult) = (light.received[receiver] ?: 0.0) >= atLeast
    }

    /** Light first meets [component], a mirror or a transparent part, with this angle of incidence. */
    @Serializable
    @SerialName("incidence")
    data class Incidence(val component: String, val degrees: Double, val tolerance: Double) : Objective {
        override fun isMet(light: TraceResult): Boolean {
            val hit = light.segments.firstNotNullOfOrNull { s ->
                s.hit?.takeIf { it.componentId == component && it.kind != HitKind.Absorbed }
            } ?: return false
            return abs(Angles.toDegrees(hit.incidenceAngle) - degrees) <= tolerance
        }
    }

    /**
     * [receiver] collects at least [atLeast] watts, and nearly all of it, [PURITY], has a wavelength
     * between [fromNanometres] and [toNanometres].
     */
    @Serializable
    @SerialName("receivesColour")
    data class ReceivesColour(
        val receiver: String, val atLeast: Double, val fromNanometres: Double, val toNanometres: Double,
    ) : Objective {
        override fun isMet(light: TraceResult): Boolean {
            val arriving = light.segments.filter { it.hit?.kind == HitKind.Detected && it.hit?.componentId == receiver }
            val total = arriving.sumOf { it.power }
            // Rounding must not exclude a wavelength that lies exactly on a limit.
            val wanted = arriving.filter { it.wavelength.nanometres in fromNanometres - 0.01..toNanometres + 0.01 }.sumOf { it.power }
            return total >= atLeast && wanted >= total * PURITY
        }

        private companion object {
            const val PURITY = 0.95
        }
    }

    /** Most of the light is totally reflected inside [component], no further than [atMost] degrees from the normal. */
    @Serializable
    @SerialName("totalReflection")
    data class TotalReflection(val component: String, val atMost: Double) : Objective {
        override fun isMet(light: TraceResult) = light.segments.any { s ->
            val hit = s.hit
            hit != null && hit.componentId == component && hit.kind == HitKind.TotallyReflected &&
                s.power > light.emitted / 2 && Angles.toDegrees(hit.incidenceAngle) <= atMost
        }
    }
}

private fun Double?.isBetween(from: Double, to: Double) = this != null && this * 1000 in from..to

sealed interface Step {
    val id: String

    /** The bench this step starts from; null keeps the one from the step before. */
    val scene: Bench?

    /** Starts the step on the wave bench instead. Null keeps the bench from the step before, of either kind. */
    val waves: WaveSetup?
    val overlay: Overlay
    val turnable: List<String>
    val movable: List<String>

    /** Parts on a rail: they move left and right only, and not past their neighbours. */
    val slides: List<String>

    /** What may be changed on the wave bench. */
    val controls: List<WaveControl>

    data class Read(
        override val id: String, override val scene: Bench?, override val overlay: Overlay,
        override val turnable: List<String>, override val movable: List<String>,
        override val waves: WaveSetup? = null, override val controls: List<WaveControl> = emptyList(),
        override val slides: List<String> = emptyList(),
    ) : Step

    /** Reach [objective] with the light on. */
    data class Do(
        override val id: String, override val scene: Bench?, override val overlay: Overlay,
        override val turnable: List<String>, override val movable: List<String>,
        val objective: Objective,
        override val waves: WaveSetup? = null, override val controls: List<WaveControl> = emptyList(),
        override val slides: List<String> = emptyList(),
    ) : Step

    data class Ask(
        override val id: String, override val scene: Bench?, override val overlay: Overlay,
        override val turnable: List<String>, override val movable: List<String>,
        val competency: Competency, val options: Int, val correct: Int,
        /** The light stays off until the right answer, so the bench confirms it instead of giving it away. */
        val dark: Boolean,
        override val waves: WaveSetup? = null, override val controls: List<WaveControl> = emptyList(),
        override val slides: List<String> = emptyList(),
    ) : Step

    /**
     * Set the bench up in the dark, then switch on the light to see whether [objective] is met. Only this first
     * guess is a prediction; if it misses, the light stays on and the player steers to the objective.
     */
    data class Predict(
        override val id: String, override val scene: Bench?, override val overlay: Overlay,
        override val turnable: List<String>, override val movable: List<String>,
        val competency: Competency, val objective: Objective,
        override val waves: WaveSetup? = null, override val controls: List<WaveControl> = emptyList(),
        override val slides: List<String> = emptyList(),
    ) : Step
}

/** What answering this step correctly shows, if anything. */
val Step.shows: Competency?
    get() = when (this) {
        is Step.Ask -> competency
        is Step.Predict -> competency
        is Step.Do, is Step.Read -> null
    }

data class Lesson(
    val id: String,
    val chapter: String,
    val concept: String,
    val mathematics: List<String>,
    val prerequisites: List<String>,
    val steps: List<Step>,
)
