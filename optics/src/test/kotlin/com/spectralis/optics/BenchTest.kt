package com.spectralis.optics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.math.PI

class BenchTest {
    private val mirror = PlaneMirror("mirror-1", Pose(Vec2(0.1, 0.0), PI / 2))
    private val laser = LaserSource("laser-1", Pose(Vec2(-0.2, 0.0)))
    private val bench = Bench(components = listOf(laser, mirror))

    @Test fun `housing lies behind the reference point`() {
        assertEquals("laser-1", bench.componentAt(Vec2(-0.25, 0.0))?.id)
        assertNull(bench.componentAt(Vec2(-0.19, 0.0)))
    }

    @Test fun `selection follows a rotated housing`() {
        // Facing up, so the 75 mm face now runs along x.
        assertEquals("mirror-1", bench.componentAt(Vec2(0.135, -0.004))?.id)
        assertNull(bench.componentAt(Vec2(0.1, 0.03)))
    }

    @Test fun `tolerance picks the nearest component`() {
        assertEquals("laser-1", bench.componentAt(Vec2(-0.19, 0.0), tolerance = 1.0)?.id)
        assertEquals("mirror-1", bench.componentAt(Vec2(0.1, 0.03), tolerance = 1.0)?.id)
    }

    @Test fun `ids are unique and reused only when free`() {
        assertEquals("mirror-2", bench.freeId("mirror"))
        assertEquals("mirror-1", bench.without("mirror-1").freeId("mirror"))
        assertThrows(IllegalArgumentException::class.java) { bench.plus(mirror) }
    }

    @Test fun `positions clamp and snap`() {
        assertEquals(Vec2(0.3, -0.3), bench.clamp(Vec2(9.0, -9.0)))
        val hole = Bench.nearestHole(Vec2(0.036, -0.013))
        assertEquals(0.025, hole.x, 1e-12)
        assertEquals(-0.025, hole.y, 1e-12)
    }

    @Test fun `physical properties are validated`() {
        assertThrows(IllegalArgumentException::class.java) { mirror.copy(length = 0.0) }
        assertThrows(IllegalArgumentException::class.java) { mirror.copy(reflectance = 1.1) }
        assertThrows(IllegalArgumentException::class.java) { laser.copy(power = -1.0) }
        assertThrows(IllegalArgumentException::class.java) { Wavelength(0.0) }
    }

    @Test fun `vacuum wavelength gives frequency`() {
        // Independent reference: 500 nm corresponds to 599.584916 THz.
        assertEquals(599.584916e12, Wavelength.ofNanometres(500.0).frequency, 1e3)
    }
}
