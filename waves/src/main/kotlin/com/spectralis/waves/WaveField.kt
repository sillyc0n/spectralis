package com.spectralis.waves

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The wave on a grid of [SIZE] × [SIZE] points around the plate, seen from the side. Row 0 is at the top.
 * At time t it is `re·cos ωt + im·sin ωt`, so moving pictures need no new calculation. The arriving wave has
 * amplitude 1.
 */
public class WaveField internal constructor(
    public val setup: WaveSetup,
    public val re: FloatArray,
    public val im: FloatArray,
) {
    public companion object {
        public const val SIZE: Int = 320

        /** Between neighbouring points: at least six to a wavelength of visible light. */
        public const val PITCH: Double = 0.0625e-6

        /** The first column behind the plate. */
        public const val PLATE_COLUMN: Int = 32

        /** Directly behind the plate the far form of the waves isn't good enough, so the plate is drawn over it. */
        public const val HIDDEN: Int = 4

        /** Metres behind the plate. */
        public fun x(column: Int): Double = (column - PLATE_COLUMN + 0.5) * PITCH

        /** Metres above the middle. */
        public fun y(row: Int): Double = (SIZE / 2 - row - 0.5) * PITCH
    }
}

/**
 * Finds the field by adding up waves from every point of every opening (Huygens and Fresnel, in the exact form of
 * Rayleigh and Sommerfeld for two dimensions).
 *
 * The sum over an opening is a difference of two running sums, which depend on the wavelength alone. They are kept,
 * so changing the slits costs a few lookups for each point.
 */
public class WaveSimulator {
    private class Sums(val wavelength: Double, val re: FloatArray, val im: FloatArray)

    @Volatile private var kept: Sums? = null

    public fun field(setup: WaveSetup): WaveField {
        val wavelength = setup.wavelength.metres
        val sums = kept?.takeIf { it.wavelength == wavelength } ?: sums(wavelength).also { kept = it }
        val n = WaveField.SIZE
        val re = FloatArray(n * n)
        val im = FloatArray(n * n)
        val k = 2 * PI / wavelength
        val slits = setup.slits
        for (column in 0 until n) {
            val x = WaveField.x(column)
            val near = column < WaveField.PLATE_COLUMN + WaveField.HIDDEN
            val behind = column - WaveField.PLATE_COLUMN - WaveField.HIDDEN
            for (row in 0 until n) {
                val at = row * n + column
                val y = WaveField.y(row)
                if (near) {
                    // The arriving wave, which also fills the openings.
                    if (x < 0 || slits.any { y >= it - setup.width / 2 && y <= it + setup.width / 2 }) {
                        re[at] = cos(k * x).toFloat()
                        im[at] = sin(k * x).toFloat()
                    }
                    continue
                }
                var r = 0f
                var i = 0f
                for (slit in slits) {
                    val top = slit + setup.width / 2 - y
                    val bottom = slit - setup.width / 2 - y
                    r += lookUp(sums.re, behind, top) - lookUp(sums.re, behind, bottom)
                    i += lookUp(sums.im, behind, top) - lookUp(sums.im, behind, bottom)
                }
                re[at] = r
                im[at] = i
            }
        }
        return WaveField(setup, re, im)
    }

    /** The sum from 0 to [t]. It is odd in [t]. */
    private fun lookUp(sums: FloatArray, behind: Int, t: Double): Float {
        val place = kotlin.math.abs(t) / STEP
        val low = place.toInt()
        val part = (place - low).toFloat()
        val base = behind * STEPS + low
        val value = sums[base] + (sums[base + 1] - sums[base]) * part
        return if (t < 0) -value else value
    }

    private fun sums(wavelength: Double): Sums {
        val k = 2 * PI / wavelength
        val columns = WaveField.SIZE - WaveField.PLATE_COLUMN - WaveField.HIDDEN
        val re = FloatArray(columns * STEPS)
        val im = FloatArray(columns * STEPS)
        for (c in 0 until columns) {
            val x = WaveField.x(c + WaveField.PLATE_COLUMN + WaveField.HIDDEN)
            var r = 0.0
            var i = 0.0
            for (s in 1 until STEPS) {
                kernel(k, x, (s - 0.5) * STEP) { a, b -> r += a * STEP; i += b * STEP }
                re[c * STEPS + s] = r.toFloat()
                im[c * STEPS + s] = i.toFloat()
            }
        }
        return Sums(wavelength, re, im)
    }

    private companion object {
        const val STEP = WaveField.PITCH / 2

        /** Enough to reach from any opening to any point of the grid. */
        const val STEPS = 640
    }
}

/**
 * The wave at distance [x] behind and [t] beside a point of an opening, for each metre of opening:
 * (ikx/2r)·H₁⁽¹⁾(kr), with the Hankel function's first two terms for large kr.
 */
internal inline fun kernel(k: Double, x: Double, t: Double, use: (re: Double, im: Double) -> Unit) {
    val r = sqrt(x * x + t * t)
    val z = k * r
    val size = k * x / (2 * r) * sqrt(2 / (PI * z))
    // i·e^(i(z − 3π/4)) = e^(i(z − π/4))
    val c = size * cos(z - PI / 4)
    val s = size * sin(z - PI / 4)
    val more = 3 / (8 * z)
    use(c - more * s, s + more * c)
}
