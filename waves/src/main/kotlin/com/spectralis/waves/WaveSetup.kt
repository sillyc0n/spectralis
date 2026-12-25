package com.spectralis.waves

import com.spectralis.optics.Wavelength
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Plane waves of one wavelength meet a thin dark plate head on. It has [count] equal slits, very long in the
 * direction across the picture. A screen stands [SCREEN_DISTANCE] behind it. Lengths are in metres.
 */
public data class WaveSetup(
    val wavelength: Wavelength,
    val count: Int,
    /** Of each slit. */
    val width: Double,
    /** From the middle of one slit to the middle of the next. Means nothing for a single slit. */
    val spacing: Double,
) {
    init {
        require(count in 1..MAX_SLITS) { "Between 1 and $MAX_SLITS slits" }
        require(width >= MIN_WIDTH - TINY) { "Slits this narrow need more than this model" }
        if (count > 1) {
            require(spacing >= width + MIN_BAR - TINY) { "The slits run into each other" }
            require((count - 1) * spacing + width <= PLATE + TINY) { "The slits don't fit on the plate" }
        }
    }

    /** The middle of each slit, measured from the middle of the plate. */
    public val slits: List<Double> get() = List(count) { (it - (count - 1) / 2.0) * spacing }

    /**
     * Brightness on the screen, [y] metres from its middle, compared with the middle.
     * Far from the plate (Fraunhofer): the slits' own spread times what their waves do together. The last factor is
     * for a flat screen, whose edges are further away and lit at a slant.
     */
    public fun brightness(y: Double): Double {
        val sine = y / sqrt(SCREEN_DISTANCE * SCREEN_DISTANCE + y * y)
        val cosine = sqrt(1 - sine * sine)
        val one = PI * width * sine / wavelength.metres
        val spread = if (abs(one) < 1e-9) 1.0 else sin(one) / one
        val step = PI * spacing * sine / wavelength.metres
        val together = if (count == 1 || abs(sin(step)) < 1e-9) 1.0 else sin(count * step) / (count * sin(step))
        return spread * spread * together * together * cosine * cosine * cosine
    }

    /** The place of bright line number [order], counted from 0 in the middle; null with one slit or if there is none. */
    public fun line(order: Int): Double? = if (count == 1) null else onScreen(order * wavelength.metres / spacing)

    /** From the middle of the pattern to the next bright line. */
    public val lineSpacing: Double? get() = line(1)

    /** From the middle of a bright line to the darkness beside it; null with one slit. */
    public val lineHalfWidth: Double? get() = if (count == 1) null else onScreen(wavelength.metres / (count * spacing))

    /** The whole width of the middle band of one slit, from dark to dark; null if there is more than one. */
    public val bandWidth: Double? get() = if (count > 1) null else onScreen(wavelength.metres / width)?.let { 2 * it }

    private fun onScreen(sine: Double): Double? = if (sine >= 1) null else SCREEN_DISTANCE * tan(asin(sine))

    public companion object {
        public const val SCREEN_DISTANCE: Double = 1.0
        public const val MAX_SLITS: Int = 5

        /** Narrower openings than about a wavelength would need the plate's material and the light's polarisation. */
        public const val MIN_WIDTH: Double = 1e-6

        /** Of the dark part between two slits. */
        public const val MIN_BAR: Double = 0.5e-6

        /** The part of the plate that can have slits. */
        public const val PLATE: Double = 19e-6
        private const val TINY = 1e-12
    }
}
