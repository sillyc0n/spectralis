package com.spectralis.waves

import com.spectralis.optics.Wavelength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class WaveTest {
    private fun setup(nm: Double, count: Int, width: Double, spacing: Double) =
        WaveSetup(Wavelength.ofNanometres(nm), count, width * 1e-6, spacing * 1e-6)

    private val pair = setup(600.0, 2, 1.0, 4.0)

    /** The sum over all openings, straight from the definition and with [parts] fine steps for each. */
    private fun direct(s: WaveSetup, x: Double, y: Double, parts: Int): Pair<Double, Double> {
        var re = 0.0
        var im = 0.0
        val step = s.width / parts
        for (slit in s.slits) for (p in 0 until parts) {
            kernel(2 * PI / s.wavelength.metres, x, slit - s.width / 2 + (p + 0.5) * step - y) { a, b -> re += a * step; im += b * step }
        }
        return re to im
    }

    /** With no plate at all the arriving wave must simply go on. This fixes size and phase together. */
    @Test fun `an endless opening changes nothing`() {
        val k = 2 * PI / 600e-9
        for (x in listOf(2e-6, 5.1e-6, 17.3e-6)) {
            var re = 0.0
            var im = 0.0
            val step = 20e-9
            // Fading the far ends out slowly avoids waves from an edge that isn't there.
            for (i in -40_000..40_000) {
                val t = i * step
                val fade = cos(PI / 2 * i / 40_000).let { it * it }
                kernel(k, x, t) { a, b -> re += a * step * fade; im += b * step * fade }
            }
            assertEquals("$x", cos(k * x), re, 0.01)
            assertEquals("$x", sin(k * x), im, 0.01)
        }
    }

    @Test fun `the quick sums agree with adding up every wave`() {
        val simulator = WaveSimulator()
        for (s in listOf(pair, setup(400.0, 1, 6.0, 7.0), setup(700.0, 5, 1.5, 4.0), setup(400.0, 2, 1.0, 12.0))) {
            val field = simulator.field(s)
            var worst = 0.0
            for (column in WaveField.PLATE_COLUMN + WaveField.HIDDEN until WaveField.SIZE step 13) for (row in 0 until WaveField.SIZE step 7) {
                val (re, im) = direct(s, WaveField.x(column), WaveField.y(row), 400)
                val at = row * WaveField.SIZE + column
                worst = maxOf(worst, hypot(re - field.re[at], im - field.im[at]))
            }
            assertTrue("$s is off by $worst", worst < 0.03)
        }
    }

    /** The picture and the screen use different formulas, so they check each other. */
    @Test fun `the pattern on the screen is what the waves add up to there`() {
        for (s in listOf(pair, setup(450.0, 1, 3.0, 4.0), setup(650.0, 4, 1.0, 3.0), setup(400.0, 2, 1.0, 12.0))) {
            fun power(y: Double) = direct(s, WaveSetup.SCREEN_DISTANCE, y, 200).let { (a, b) -> a * a + b * b }
            val middle = power(0.0)
            for (mm in -550..550 step 11) {
                assertEquals("$s at $mm mm", power(mm / 1000.0) / middle, s.brightness(mm / 1000.0), 0.002)
            }
        }
    }

    /** What leaves the openings must cross every surface behind them. */
    @Test fun `no light is lost between the plate and the screen`() {
        for (s in listOf(setup(600.0, 1, 5.0, 6.0), setup(500.0, 3, 2.0, 5.0))) {
            val step = 1e-3
            val middle = direct(s, 1.0, 0.0, 200).let { (a, b) -> a * a + b * b }
            // brightness() holds one cosine for the slant already.
            val arrives = (-20_000..20_000).sumOf { s.brightness(it * step) * middle * step }
            assertEquals(1.0, arrives / (s.count * s.width), 0.05)
        }
    }

    @Test fun `bright lines stand where whole wavelengths fit`() {
        assertEquals(0.1517, pair.lineSpacing!!, 1e-4) // tan(asin(0.6 / 4))
        // The pattern itself peaks there, but for the slight slope of the slits' own spread.
        val peak = (100..200).maxBy { pair.brightness(it / 1000.0) }
        assertEquals(152.0, peak.toDouble(), 5.0)
        assertTrue(pair.brightness(pair.lineHalfWidth!!) < 1e-12)
        val many = setup(600.0, 5, 1.0, 4.0)
        assertEquals("more slits don't move the lines", pair.lineSpacing!!, many.lineSpacing!!, 0.0)
        assertTrue("but sharpen them", many.lineHalfWidth!! < pair.lineHalfWidth!! / 2)
        assertTrue(many.brightness(many.lineHalfWidth!!) < 1e-12)
        assertNull(pair.bandWidth)
    }

    @Test fun `a second slit makes places darker`() {
        val one = direct(pair.copy(count = 1), 1.0, pair.lineHalfWidth!!, 200)
        val two = direct(pair, 1.0, pair.lineHalfWidth!!, 200)
        assertTrue(hypot(two.first, two.second) < 1e-3 * hypot(one.first, one.second))
        // And four times as bright in the middle, not twice.
        val a = direct(pair.copy(count = 1), 1.0, 0.0, 200)
        val b = direct(pair, 1.0, 0.0, 200)
        assertEquals(4.0, (b.first * b.first + b.second * b.second) / (a.first * a.first + a.second * a.second), 0.01)
    }

    @Test fun `a narrower slit spreads light wider`() {
        val wide = setup(600.0, 1, 4.0, 5.0)
        val narrow = setup(600.0, 1, 2.0, 5.0)
        assertTrue(narrow.bandWidth!! > 2 * wide.bandWidth!!)
        assertTrue(abs(wide.brightness(wide.bandWidth!! / 2)) < 1e-12)
        assertNull(wide.lineSpacing)
    }

    @Test fun `impossible plates are refused`() {
        for (bad in listOf<() -> Unit>({ setup(600.0, 0, 1.0, 4.0) }, { setup(600.0, 2, 3.0, 3.0) }, { setup(600.0, 5, 1.0, 5.0) }, { setup(600.0, 1, 0.4, 4.0) })) {
            assertThrows(IllegalArgumentException::class.java) { bad() }
        }
        assertEquals(listOf(-4e-6, 0.0, 4e-6), setup(600.0, 3, 1.0, 4.0).slits)
    }
}
