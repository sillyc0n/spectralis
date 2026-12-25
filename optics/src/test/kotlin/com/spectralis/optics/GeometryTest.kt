package com.spectralis.optics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class GeometryTest {
    private val eps = 1e-12

    private fun assertVec(expected: Vec2, actual: Vec2) {
        assertEquals(expected.x, actual.x, eps)
        assertEquals(expected.y, actual.y, eps)
    }

    @Test fun `positive rotation is counter-clockwise`() =
        assertVec(Vec2(0.0, 1.0), Vec2(1.0, 0.0).rotated(PI / 2))

    @Test fun `cross product is positive counter-clockwise`() =
        assertEquals(1.0, Vec2(1.0, 0.0) cross Vec2(0.0, 1.0), eps)

    @Test fun `angles normalise into one turn`() {
        assertEquals(1.5 * PI, Angles.normalize(-PI / 2), eps)
        assertEquals(0.0, Angles.normalize(2 * PI), eps)
        assertEquals(0.0, Angles.normalize(-1e-20), 0.0)
    }

    @Test fun `pose maps local x onto its facing direction`() {
        val pose = Pose(Vec2(0.1, 0.2), PI / 2)
        assertVec(Vec2(0.1, 0.5), pose.toBench(Vec2(0.3, 0.0)))
        assertVec(Vec2(0.0, 1.0), pose.forward)
    }

    @Test fun `pose transforms are inverse at every angle`() {
        val p = Vec2(0.123, -0.456)
        for (degrees in 0 until 360 step 7) {
            val pose = Pose(Vec2(-0.2, 0.05), Angles.toRadians(degrees.toDouble()))
            assertVec(p, pose.toLocal(pose.toBench(p)))
        }
    }

    @Test fun `non-finite poses are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { Pose(Vec2(Double.NaN, 0.0)) }
        assertThrows(IllegalArgumentException::class.java) { Pose(Vec2.Zero, Double.POSITIVE_INFINITY) }
    }

    @Test fun `polygon distance is zero inside and Euclidean outside`() {
        val box = Polygon.rectangle(-1.0, 1.0, 1.0)
        assertTrue(Vec2(0.5, -0.5) in box)
        assertFalse(Vec2(1.5, 0.0) in box)
        assertEquals(0.0, box.distanceTo(Vec2.Zero), 0.0)
        assertEquals(0.5, box.distanceTo(Vec2(1.5, 0.0)), eps)
        assertEquals(5.0, box.distanceTo(Vec2(4.0, 5.0)), eps)
    }

    @Test fun `distance to a zero-length segment is the distance to its point`() =
        assertEquals(5.0, distanceToSegment(Vec2(3.0, 4.0), Vec2.Zero, Vec2.Zero), eps)
}
