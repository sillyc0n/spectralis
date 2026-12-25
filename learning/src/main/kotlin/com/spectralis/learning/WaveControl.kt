package com.spectralis.learning

import com.spectralis.optics.Wavelength
import com.spectralis.waves.WaveSetup
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs

/** What the player can change on the wave bench. */
@Serializable
enum class WaveControl {
    @SerialName("colour") Colour,
    @SerialName("slits") Slits,
    @SerialName("width") Width,
    @SerialName("spacing") Spacing;

    /**
     * Every setting of this control that is possible with the others as they are. The controls on the screen offer
     * exactly these, so a test that tries them all tries what a finger can do.
     */
    fun choices(now: WaveSetup): List<WaveSetup> = when (this) {
        Colour -> (400..700 step 10).map { now.copy(wavelength = Wavelength.ofNanometres(it.toDouble())) }
        // The slits move apart or together if they must.
        Slits -> (1..WaveSetup.MAX_SLITS).mapNotNull { count ->
            if (count == 1) now.copy(count = 1)
            else halfMicrometres(3..24).mapNotNull { now.orNull(count = count, spacing = it) }.minByOrNull { abs(it.spacing - now.spacing) }
        }
        Width -> halfMicrometres(2..12).mapNotNull { now.orNull(width = it) }
        Spacing -> if (now.count == 1) listOf(now) else halfMicrometres(3..24).mapNotNull { now.orNull(spacing = it) }
    }

    /** Whether two setups agree in what this control sets. The distance between slits means nothing for a single one. */
    fun isSame(a: WaveSetup, b: WaveSetup): Boolean = when (this) {
        Colour -> abs(a.wavelength.metres - b.wavelength.metres) < TINY
        Slits -> a.count == b.count
        Width -> abs(a.width - b.width) < TINY
        Spacing -> a.count == 1 || b.count == 1 || abs(a.spacing - b.spacing) < TINY
    }

    /** The place of the present setting among [choices]. */
    fun current(now: WaveSetup, choices: List<WaveSetup>): Int = choices.indices.minBy {
        val other = choices[it]
        when (this) {
            Colour -> abs(other.wavelength.metres - now.wavelength.metres)
            Slits -> abs(other.count - now.count).toDouble()
            Width -> abs(other.width - now.width)
            Spacing -> abs(other.spacing - now.spacing)
        }
    }
}

private const val TINY = 1e-12

private fun halfMicrometres(steps: IntRange) = steps.map { it * 0.5e-6 }

private fun WaveSetup.orNull(count: Int = this.count, width: Double = this.width, spacing: Double = this.spacing): WaveSetup? =
    try {
        copy(count = count, width = width, spacing = spacing)
    } catch (_: IllegalArgumentException) {
        null
    }
