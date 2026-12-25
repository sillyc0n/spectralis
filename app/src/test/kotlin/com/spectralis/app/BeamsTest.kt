package com.spectralis.app

import com.spectralis.app.lab.Beams
import com.spectralis.app.ui.mixedColour
import com.spectralis.app.ui.spectralColour
import com.spectralis.optics.Bench
import com.spectralis.optics.Material
import com.spectralis.optics.Pose
import com.spectralis.optics.Prism
import com.spectralis.optics.Receiver
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import com.spectralis.optics.WhiteLamp
import com.spectralis.optics.trace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BeamsTest {
    private val lamp = WhiteLamp("lamp", Pose(Vec2(-0.2, 0.2)))

    @Test fun `all wavelengths together look white and one looks like itself`() {
        val white = mixedColour(WhiteLamp.WAVELENGTHS.associateWith { 1.0 })
        for (channel in listOf(white.red, white.green, white.blue)) assertEquals(1f, channel, 0.005f)
        val green = Wavelength.ofNanometres(540.0)
        assertEquals(spectralColour(green), mixedColour(mapOf(green to 0.3)))
    }

    @Test fun `white light is one beam until glass separates it`() {
        val straight = Beams(trace(Bench(components = listOf(lamp, Receiver("r", Pose(Vec2(0.2, 0.2), Math.PI))))))
        val beam = straight.all.single()
        assertTrue(beam.isMixed && !beam.inSpectrum)
        assertEquals(1.0, beam.fraction, 1e-12)
        assertEquals(1f, straight.arriving.getValue("r").second, 1e-6f)

        val prism = Prism("p", Pose(Vec2(0.0, 0.18), Math.toRadians(57.0)), Material.Flint, side = 0.1)
        val split = Beams(trace(Bench(components = listOf(lamp, prism))))
        assertFalse(split.all.first().inSpectrum)
        assertEquals(WhiteLamp.SAMPLES, split.all.count { it.inSpectrum && it.hit == null && it.direction.y < -0.5 && it.fraction > 0.3 })
    }
}
