package com.spectralis.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.spectralis.app.lab.Projection
import com.spectralis.app.lab.Viewport
import com.spectralis.app.ui.spectralColour
import com.spectralis.optics.Bench
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewportTest {
    private val screen = Size(1000f, 1600f)
    private val bench = Bench()

    @Test fun `the whole bench fits at zoom 1, y pointing up`() {
        val p = Projection(Viewport(), screen, bench)
        val topRight = p.toScreen(Vec2(0.3, 0.3))
        assertTrue(topRight.x in 500f..1000f)
        assertTrue(topRight.y in 0f..800f)
        assertEquals(Offset(500f, 800f), p.toScreen(Vec2.Zero))
    }

    @Test fun `screen and bench conversions are inverse`() {
        val p = Projection(Viewport(Vec2(0.1, -0.05), 3.0), screen, bench)
        val back = p.toBench(p.toScreen(Vec2(0.123, 0.045)))
        assertEquals(0.123, back.x, 1e-6)
        assertEquals(0.045, back.y, 1e-6)
    }

    @Test fun `pinching keeps the point under the fingers`() {
        val before = Projection(Viewport(), screen, bench)
        val focus = Offset(620f, 700f)
        val pan = Offset(15f, -20f)
        val after = Projection(before.transformed(focus, pan, 1.7f), screen, bench)
        val expected = before.toBench(focus)
        val actual = after.toBench(focus + pan)
        assertEquals(expected.x, actual.x, 1e-6)
        assertEquals(expected.y, actual.y, 1e-6)
    }

    @Test fun `zoom and centre stay in range`() {
        val p = Projection(Viewport(), screen, bench)
        assertEquals(Viewport.MAX_ZOOM, p.transformed(Offset.Zero, Offset.Zero, 1e6f).zoom, 0.0)
        val far = p.transformed(Offset.Zero, Offset(1e6f, 0f), 1f)
        assertEquals(-0.3, far.centre.x, 1e-9)
    }

    @Test fun `display colours have the right hue`() {
        val red = spectralColour(Wavelength.ofNanometres(650.0))
        val green = spectralColour(Wavelength.ofNanometres(532.0))
        val blue = spectralColour(Wavelength.ofNanometres(460.0))
        assertTrue(red.red == 1f && red.green < 0.1f && red.blue < 0.1f)
        assertTrue(green.green > green.red && green.green > green.blue)
        assertTrue(blue.blue > blue.red && blue.blue > blue.green)
    }
}
