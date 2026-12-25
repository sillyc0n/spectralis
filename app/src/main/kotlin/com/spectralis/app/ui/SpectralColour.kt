package com.spectralis.app.ui

import androidx.compose.ui.graphics.Color
import com.spectralis.optics.Wavelength
import com.spectralis.optics.WhiteLamp
import kotlin.math.exp
import kotlin.math.pow

/**
 * An on-screen colour for monochromatic light. Display only: no physics may depend on it.
 *
 * Uses the multi-lobe fit to the CIE 1931 observer by Wyman, Sloan and Shirley (JCGT, 2013).
 * Pure spectral colours lie outside what a screen can show, so out-of-range channels are clipped
 * and the result is scaled to full brightness. It conveys hue, not relative intensity.
 * (Adding white to fit instead would turn deep red pink.)
 */
fun spectralColour(wavelength: Wavelength): Color = shown(linear(wavelength))

/**
 * An on-screen colour for wavelengths seen together, each with its power. Added up as light adds up, and
 * balanced so that equal power at every wavelength of a [WhiteLamp] looks white, as it does to an adapted eye.
 */
fun mixedColour(powers: Map<Wavelength, Double>): Color {
    val single = powers.keys.singleOrNull()
    if (single != null) return spectralColour(single)
    val sum = DoubleArray(3)
    for ((wavelength, power) in powers) linear(wavelength).forEachIndexed { i, v -> sum[i] += v * power }
    return shown(DoubleArray(3) { sum[it] / WHITE[it] })
}

private val WHITE = DoubleArray(3).also { sum ->
    for (w in WhiteLamp.WAVELENGTHS) linear(w).forEachIndexed { i, v -> sum[i] += v }
}

/** Linear red, green and blue, which may be negative. */
private fun linear(wavelength: Wavelength): DoubleArray {
    val nm = wavelength.nanometres
    val x = 1.056 * lobe(nm, 599.8, 37.9, 31.0) + 0.362 * lobe(nm, 442.0, 16.0, 26.7) -
        0.065 * lobe(nm, 501.1, 20.4, 26.2)
    val y = 0.821 * lobe(nm, 568.8, 46.9, 40.5) + 0.286 * lobe(nm, 530.9, 16.3, 31.1)
    val z = 1.217 * lobe(nm, 437.0, 11.8, 36.0) + 0.681 * lobe(nm, 459.0, 26.0, 13.8)

    val r = 3.2406 * x - 1.5372 * y - 0.4986 * z
    val g = -0.9689 * x + 1.8758 * y + 0.0415 * z
    val b = 0.0557 * x - 0.2040 * y + 1.0570 * z

    return doubleArrayOf(r, g, b)
}

private fun shown(linear: DoubleArray): Color {
    val (r, g, b) = linear
    val peak = maxOf(r, g, b)
    if (peak <= 0.0) return Color.Black
    fun channel(v: Double) = gamma((v / peak).coerceAtLeast(0.0)).toFloat().coerceIn(0f, 1f)
    return Color(channel(r), channel(g), channel(b))
}

private fun lobe(nm: Double, centre: Double, below: Double, above: Double): Double {
    val t = (nm - centre) / if (nm < centre) below else above
    return exp(-0.5 * t * t)
}

private fun gamma(v: Double) = if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1 / 2.4) - 0.055
