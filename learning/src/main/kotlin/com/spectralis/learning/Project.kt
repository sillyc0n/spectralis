package com.spectralis.learning

import com.spectralis.optics.Angles
import com.spectralis.optics.Bench
import com.spectralis.optics.HitKind
import com.spectralis.optics.RaySegment
import com.spectralis.optics.TraceResult
import com.spectralis.optics.Wavelength
import com.spectralis.waves.WaveSetup
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.atan2

/** Parts a project can hand out. */
@Serializable
enum class ProjectPart {
    @SerialName("mirror") Mirror,
    @SerialName("darkBlock") DarkBlock,
    @SerialName("clearBlock") ClearBlock,
    @SerialName("prism") Prism,
    @SerialName("lens") Lens,
    @SerialName("divergingLens") DivergingLens,
}

/** What is measured, and so how it is shown: watts, a share from 0 to 1, metres, or radians. */
enum class Quantity { Power, Share, Length, Angle }

/** What a design has to achieve. It reads what the simulation found and never works out any optics. */
sealed interface Requirement {
    val quantity: Quantity

    /** In the unit of [quantity]. Null if there is no limit on that side. */
    val least: Double?
    val most: Double?

    fun isMet(value: Double) = value >= (least ?: value) && value <= (most ?: value)
}

/** Measured on the light that reaches [receiver]. */
@Serializable
sealed interface RayRequirement : Requirement {
    val receiver: String

    /** Null if there is nothing to measure, such as the width of a beam that doesn't arrive. */
    fun measure(light: TraceResult): Double?

    @Serializable
    @SerialName("power")
    data class Power(override val receiver: String, val atLeast: Double, val atMost: Double? = null) : RayRequirement {
        override val quantity get() = Quantity.Power
        override val least get() = atLeast
        override val most get() = atMost
        override fun measure(light: TraceResult) = light.received[receiver] ?: 0.0
    }

    /** The share of the arriving light with a wavelength between two limits; 0 if no light arrives. */
    @Serializable
    @SerialName("purity")
    data class Purity(
        override val receiver: String, val fromNanometres: Double, val toNanometres: Double, val atLeast: Double,
    ) : RayRequirement {
        override val quantity get() = Quantity.Share
        override val least get() = atLeast
        override val most get() = null
        override fun measure(light: TraceResult): Double {
            val arriving = light.segments.filter { it.hit?.kind == HitKind.Detected && it.hit?.componentId == receiver }
            val total = arriving.sumOf { it.power }
            if (total <= 0.0) return 0.0
            // Rounding must not exclude a wavelength that lies exactly on a limit.
            return arriving.filter { it.wavelength.nanometres in fromNanometres - 0.01..toNanometres + 0.01 }.sumOf { it.power } / total
        }
    }

    /** From the first to the last ray, along the opening. */
    @Serializable
    @SerialName("beamWidth")
    data class BeamWidth(
        override val receiver: String, val atLeastMillimetres: Double? = null, val atMostMillimetres: Double? = null,
    ) : RayRequirement {
        override val quantity get() = Quantity.Length
        override val least get() = atLeastMillimetres?.div(1000)
        override val most get() = atMostMillimetres?.div(1000)
        override fun measure(light: TraceResult): Double? {
            val points = light.mainRays(receiver).mapNotNull { it.hit?.point }
            return points.maxOfOrNull { a -> points.maxOf(a::distanceTo) }
        }
    }

    /** The largest angle between two rays: 0 if all are parallel. */
    @Serializable
    @SerialName("divergence")
    data class Divergence(override val receiver: String, val atMostDegrees: Double) : RayRequirement {
        override val quantity get() = Quantity.Angle
        override val least get() = null
        override val most get() = Angles.toRadians(atMostDegrees)
        override fun measure(light: TraceResult): Double? {
            val rays = light.mainRays(receiver).map { it.direction }
            return rays.maxOfOrNull { a -> rays.maxOf { b -> abs(atan2(a cross b, a dot b)) } }
        }
    }
}

/** The rays that [receiver] gets, without the faint ones that were reflected on the way. */
private fun TraceResult.mainRays(receiver: String): List<RaySegment> {
    val arriving = segments.filter { it.hit?.kind == HitKind.Detected && it.hit?.componentId == receiver }
    val strongest = arriving.maxOfOrNull { it.power } ?: return emptyList()
    return arriving.filter { it.power > strongest / 5 }
}

/** Measured on the far screen. Null where the setup has nothing of the kind, such as lines with a single slit. */
@Serializable
sealed interface WaveRequirement : Requirement {
    fun measure(waves: WaveSetup): Double?

    /** At one place, compared with the middle. */
    @Serializable
    @SerialName("brightness")
    data class Brightness(val atMillimetres: Double, val atLeast: Double? = null, val atMost: Double? = null) : WaveRequirement {
        override val quantity get() = Quantity.Share
        override val least get() = atLeast
        override val most get() = atMost
        override fun measure(waves: WaveSetup) = waves.brightness(atMillimetres / 1000)
    }

    /** Of the bright line number [order], counted from the middle, which is 0. */
    @Serializable
    @SerialName("lineBrightness")
    data class LineBrightness(val order: Int, val atLeast: Double? = null, val atMost: Double? = null) : WaveRequirement {
        override val quantity get() = Quantity.Share
        override val least get() = atLeast
        override val most get() = atMost
        override fun measure(waves: WaveSetup) = waves.line(order)?.let(waves::brightness)
    }

    @Serializable
    @SerialName("firstLine")
    data class FirstLine(val fromMillimetres: Double, val toMillimetres: Double) : WaveRequirement {
        override val quantity get() = Quantity.Length
        override val least get() = fromMillimetres / 1000
        override val most get() = toMillimetres / 1000
        override fun measure(waves: WaveSetup) = waves.line(1)
    }

    /** Between the first bright lines of two colours. */
    @Serializable
    @SerialName("colourGap")
    data class ColourGap(val shortNanometres: Double, val longNanometres: Double, val atLeastMillimetres: Double) : WaveRequirement {
        override val quantity get() = Quantity.Length
        override val least get() = atLeastMillimetres / 1000
        override val most get() = null
        override fun measure(waves: WaveSetup): Double? {
            val (short, long) = listOf(shortNanometres, longNanometres).map { waves.copy(wavelength = Wavelength.ofNanometres(it)).line(1) }
            return if (short == null || long == null) null else long - short
        }
    }

    /** From the middle of a bright line of this colour to the dark beside it. */
    @Serializable
    @SerialName("lineHalfWidth")
    data class LineHalfWidth(val nanometres: Double, val atMostMillimetres: Double) : WaveRequirement {
        override val quantity get() = Quantity.Length
        override val least get() = null
        override val most get() = atMostMillimetres / 1000
        override fun measure(waves: WaveSetup) = waves.copy(wavelength = Wavelength.ofNanometres(nanometres)).lineHalfWidth
    }
}

/** An engineering task: fixed equipment, some freedom, and a specification. There is no single right answer. */
sealed interface Project {
    val id: String
    val requirements: List<Requirement>
}

data class RayProject(
    override val id: String,
    /** The equipment, which can't be changed. */
    val scene: Bench,
    val parts: Map<ProjectPart, Int>,
    /** The fraction of light the supplied mirrors reflect. Real ones lose a little. */
    val mirrorReflectance: Double,
    /** How a supplied prism is turned when it is added, in degrees. */
    val prismDegrees: Double,
    override val requirements: List<RayRequirement>,
) : Project {
    fun measure(light: TraceResult): List<Double?> = requirements.map { it.measure(light) }
    fun isMet(light: TraceResult) = isMetWith(measure(light))
}

data class WaveProject(
    override val id: String,
    val start: WaveSetup,
    val controls: List<WaveControl>,
    override val requirements: List<WaveRequirement>,
) : Project {
    fun measure(waves: WaveSetup): List<Double?> = requirements.map { it.measure(waves) }
    fun isMet(waves: WaveSetup) = isMetWith(measure(waves))

    /** False for a saved design that differs in something this project keeps fixed, as after an update of the app. */
    fun accepts(saved: WaveSetup) = WaveControl.entries.all { it in controls || it.isSame(saved, start) }
}

/** [values] in the order of the requirements. */
fun Project.isMetWith(values: List<Double?>): Boolean =
    requirements.zip(values).all { (requirement, value) -> value != null && requirement.isMet(value) }
