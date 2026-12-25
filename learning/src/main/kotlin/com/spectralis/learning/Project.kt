package com.spectralis.learning

import com.spectralis.optics.Bench
import com.spectralis.optics.HitKind
import com.spectralis.optics.TraceResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Parts a project can hand out. */
@Serializable
enum class ProjectPart {
    @SerialName("mirror") Mirror,
    @SerialName("darkBlock") DarkBlock,
    @SerialName("clearBlock") ClearBlock,
    @SerialName("prism") Prism,
}

/** What a design has to achieve, measured on the light that reaches [receiver]. It never works out any optics. */
@Serializable
sealed interface Requirement {
    val receiver: String

    /** The measured value: watts, or a share from 0 to 1. */
    fun measure(light: TraceResult): Double
    fun isMet(value: Double): Boolean

    /** Power in watts, within limits. */
    @Serializable
    @SerialName("power")
    data class Power(override val receiver: String, val atLeast: Double, val atMost: Double? = null) : Requirement {
        override fun measure(light: TraceResult) = light.received[receiver] ?: 0.0
        override fun isMet(value: Double) = value >= atLeast && (atMost == null || value <= atMost)
    }

    /** The share of the arriving light with a wavelength between two limits; 0 if no light arrives. */
    @Serializable
    @SerialName("purity")
    data class Purity(
        override val receiver: String, val fromNanometres: Double, val toNanometres: Double, val atLeast: Double,
    ) : Requirement {
        override fun measure(light: TraceResult): Double {
            val arriving = light.segments.filter { it.hit?.kind == HitKind.Detected && it.hit?.componentId == receiver }
            val total = arriving.sumOf { it.power }
            if (total <= 0.0) return 0.0
            // Rounding must not exclude a wavelength that lies exactly on a limit.
            return arriving.filter { it.wavelength.nanometres in fromNanometres - 0.01..toNanometres + 0.01 }.sumOf { it.power } / total
        }

        override fun isMet(value: Double) = value >= atLeast
    }
}

/** An engineering task: fixed equipment, a supply of parts, and a specification. There is no single right answer. */
data class Project(
    val id: String,
    /** The equipment, which can't be changed. */
    val scene: Bench,
    val parts: Map<ProjectPart, Int>,
    /** The fraction of light the supplied mirrors reflect. Real ones lose a little. */
    val mirrorReflectance: Double,
    val requirements: List<Requirement>,
) {
    fun isMet(light: TraceResult) = requirements.all { it.isMet(it.measure(light)) }
}
