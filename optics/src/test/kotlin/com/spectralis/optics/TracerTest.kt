package com.spectralis.optics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.tan
import kotlin.random.Random

/** Scientific correctness. Expected values come from geometry, never from earlier output. */
class TracerTest {
    private fun rad(degrees: Double) = Angles.toRadians(degrees)
    private fun laser(x: Double, y: Double, degrees: Double, power: Double = 1e-3) =
        LaserSource("laser", Pose(Vec2(x, y), rad(degrees)), power = power)
    private fun mirror(x: Double, y: Double, degrees: Double, length: Double = 0.075, r: Double = 1.0, id: String = "mirror") =
        PlaneMirror(id, Pose(Vec2(x, y), rad(degrees)), length, r)
    private fun run(vararg parts: OpticalComponent, limits: TraceLimits = TraceLimits()) =
        trace(Bench(components = parts.toList()), limits)

    private fun assertConserved(t: TraceResult) =
        assertEquals(t.emitted, t.received.values.sum() + t.absorbed + t.escaped + t.cutOff, 1e-12 * maxOf(t.emitted, 1e-3))

    @Test fun `light travels straight until something is in the way`() {
        val free = run(laser(-0.1, 0.05, 30.0)).segments.single()
        assertNull(free.hit)
        assertEquals(0.0, (free.end - free.start) cross Vec2.fromAngle(rad(30.0)), 1e-15)

        val blocked = run(laser(-0.1, 0.0, 0.0), Obstacle("block", Pose(Vec2(0.1, 0.0)), 0.05, 0.05)).segments.single()
        assertEquals(HitKind.Absorbed, blocked.hit?.kind)
        assertEquals(0.075, blocked.end.x, 1e-15)
    }

    @Test fun `angle of reflection equals angle of incidence from normal to grazing`() {
        val angles = (-89..89).map { it.toDouble() } + listOf(-89.999, 89.999, 1e-6, -1e-6)
        for (mirrorTurn in listOf(0.0, 37.0, 90.0, 211.3)) for (theta in angles) {
            val normal = rad(mirrorTurn)
            val from = Vec2.fromAngle(normal + rad(theta)) * 0.2
            val source = LaserSource("laser", Pose(from, (-from).angle))
            val hit = run(source, mirror(0.0, 0.0, mirrorTurn)).segments.first().hit!!
            assertEquals("$theta", HitKind.Reflected, hit.kind)
            assertEquals("$theta", abs(rad(theta)), hit.incidenceAngle, 1e-12)
            assertEquals("$theta", hit.incidenceAngle, hit.reflectionAngle!!, 1e-12)
            // Equal angles alone would also allow retro-reflection: the ray must leave on the other side.
            val expected = Vec2.fromAngle(normal - rad(theta))
            assertEquals(0.0, hit.outgoing!!.distanceTo(expected), 1e-12)
        }
    }

    @Test fun `normal incidence returns along the same path`() {
        val t = run(laser(-0.1, 0.0, 0.0), mirror(0.1, 0.0, 180.0))
        assertEquals(2, t.segments.size)
        assertEquals(0.0, t.segments[1].direction.distanceTo(Vec2(-1.0, 0.0)), 1e-15)
        // It then lands on the laser's own front face.
        assertEquals("laser", t.segments[1].hit?.componentId)
    }

    @Test fun `turning a mirror by delta turns the reflected ray by twice delta`() {
        fun outgoing(turn: Double) = run(laser(-0.2, 0.0, 0.0), mirror(0.0, 0.0, turn)).segments[0].hit!!.outgoing!!.angle
        for (delta in listOf(0.1, 1.0, 5.0, 20.0)) {
            assertEquals(rad(2 * delta), abs(outgoing(135.0 + delta) - outgoing(135.0)), 1e-12)
        }
    }

    @Test fun `perpendicular mirrors send light back parallel to itself`() {
        for (tilt in listOf(20.0, 45.0, 63.0)) {
            // Aim at the horizontal mirror 40 mm from the corner; the ray then climbs to the vertical one.
            val target = Vec2(0.16, -0.2)
            val direction = Vec2.fromAngle(rad(-tilt))
            val source = LaserSource("laser", Pose(target - direction * 0.15, direction.angle))
            val t = run(
                source,
                mirror(0.1, -0.2, 90.0, 0.2, id = "floor"),
                mirror(0.2, -0.1, 180.0, 0.2, id = "wall"),
            )
            assertEquals(listOf("floor", "wall"), t.segments.take(2).map { it.hit?.componentId })
            assertEquals(0.0, t.segments[2].direction.distanceTo(-direction), 1e-12)
        }
    }

    @Test fun `bounces between parallel mirrors are evenly spaced by gap times tan theta`() {
        val gap = 0.1
        val theta = rad(10.0)
        val source = LaserSource("laser", Pose(Vec2(-0.25, 0.0), PI / 2 - theta))
        val t = run(source, mirror(0.0, 0.05, 270.0, 0.5, id = "top"), mirror(0.0, -0.05, 90.0, 0.5, id = "bottom"))
        val hits = t.segments.mapNotNull { it.hit }.filter { it.kind == HitKind.Reflected }
        val step = gap * tan(theta)
        val first = -0.25 + 0.05 * tan(theta)
        assertEquals(((0.25 - first) / step).toInt() + 1, hits.size)
        hits.forEachIndexed { i, hit -> assertEquals(first + i * step, hit.point.x, 1e-12) }
        assertConserved(t)
    }

    @Test fun `receiver counts only light through its aperture`() {
        fun power(y: Double) = run(laser(-0.1, y, 0.0), Receiver("r", Pose(Vec2(0.1, 0.0), PI), 0.02)).received["r"]!!
        assertEquals(1e-3, power(0.0), 0.0)
        assertEquals(1e-3, power(0.0099), 0.0)
        assertEquals(0.0, power(0.0101), 0.0) // rim
        assertEquals(0.0, power(0.05), 0.0) // miss
        val fromBehind = run(laser(-0.1, 0.0, 0.0), Receiver("r", Pose(Vec2(0.1, 0.0), 0.0), 0.02))
        assertEquals(0.0, fromBehind.received["r"]!!, 0.0)
        assertEquals(1e-3, fromBehind.absorbed, 0.0)
    }

    @Test fun `powers from several lasers add at one receiver`() {
        val t = run(
            LaserSource("a", Pose(Vec2(-0.2, 0.0)), power = 1e-3),
            LaserSource("b", Pose(Vec2(0.0, 0.2), rad(-90.0)), power = 2e-3),
            mirror(0.0, 0.0, 45.0),
            Receiver("r", Pose(Vec2(0.2, 0.0), PI)),
        )
        // The mirror's back stops a; its front turns b towards the receiver.
        assertEquals(2e-3, t.received["r"]!!, 1e-18)
        val both = run(
            LaserSource("a", Pose(Vec2(-0.2, 0.004)), power = 1e-3),
            LaserSource("b", Pose(Vec2(-0.05, -0.004), rad(2.0)), power = 2e-3),
            Receiver("r", Pose(Vec2(0.2, 0.0), PI)),
        )
        assertEquals("a is blocked by b's housing", 2e-3, both.received["r"]!!, 1e-18)
        val clear = run(
            LaserSource("a", Pose(Vec2(-0.2, 0.0)), power = 1e-3),
            LaserSource("b", Pose(Vec2(0.0, 0.2), -PI / 4), power = 2e-3),
            Receiver("r", Pose(Vec2(0.2, 0.0), rad(150.0))),
        )
        assertEquals(3e-3, clear.received["r"]!!, 1e-18)
    }

    @Test fun `the back and edges of a mirror block light`() {
        assertEquals(HitKind.Absorbed, run(laser(-0.1, 0.0, 0.0), mirror(0.1, 0.0, 0.0)).segments.single().hit?.kind)
        // Edge-on, 4 mm behind the face: the ray meets the short side.
        val edge = run(laser(-0.1, -0.004, 0.0), mirror(0.1, 0.0, 90.0)).segments.single()
        assertEquals(HitKind.Absorbed, edge.hit?.kind)
        assertEquals(0.0625, edge.end.x, 1e-12)
        // Skimming exactly parallel to the face touches the corner, which counts as housing.
        assertEquals(HitKind.Absorbed, run(laser(-0.1, 0.0, 0.0), mirror(0.1, 0.0, 90.0)).segments.single().hit?.kind)
        // Just above the face it passes by.
        assertNull(run(laser(-0.1, 1e-6, 0.0), mirror(0.1, 0.0, 90.0)).segments.single().hit)
    }

    @Test fun `an exact corner hit is absorbed, not dropped or doubled`() {
        // Aimed at the corner where the face meets the short side, so both surfaces are struck at once.
        val corner = Vec2(0.1, 0.05)
        val t = run(laser(0.0, 0.15, -45.0), mirror(corner.x, 0.0, 180.0, length = 0.1))
        assertEquals(1, t.segments.size)
        assertEquals(0.0, t.segments[0].end.distanceTo(corner), 1e-12)
        assertEquals(HitKind.Absorbed, t.segments[0].hit?.kind)
        assertConserved(t)
    }

    @Test fun `overlapping parts stay well defined`() {
        val inside = run(laser(0.0, 0.0, 0.0), Obstacle("block", Pose(Vec2.Zero)))
        assertTrue(inside.segments.isEmpty())
        assertEquals(1e-3, inside.absorbed, 0.0)
        // Two mirrors in exactly the same place behave as one.
        val twins = run(laser(-0.1, 0.0, 10.0), mirror(0.1, 0.0, 180.0, 0.2), mirror(0.1, 0.0, 180.0, 0.2, id = "twin"))
        assertEquals(2, twins.segments.size)
        assertConserved(twins)
    }

    @Test fun `imperfect mirrors lose a fixed fraction at each bounce`() {
        val t = run(laser(-0.25, 0.0, 80.0), mirror(0.0, 0.05, 270.0, 0.5, 0.9, "top"), mirror(0.0, -0.05, 90.0, 0.5, 0.9, "bottom"))
        var expected = 1e-3
        for (s in t.segments) {
            assertEquals(expected, s.power, 1e-15)
            expected *= 0.9
        }
        assertConserved(t)
    }

    @Test fun `endless paths stop at a limit and report what was dropped`() {
        fun trapped(r: Double, limits: TraceLimits) = run(
            laser(-0.05, 0.0, 0.0),
            mirror(0.1, 0.0, 180.0, 0.2, r),
            limits = limits,
        )
        val t = trapped(1.0, TraceLimits(maxBounces = 0))
        assertEquals(1, t.segments.size)
        assertEquals(1e-3, t.cutOff, 0.0)
        assertConserved(t)

        // A narrow corridor, lit from outside its end so the laser's housing isn't in the way.
        val gallery = arrayOf(
            laser(-0.305, 0.0, 60.0),
            mirror(0.0, 0.01, 270.0, 0.6, id = "top"),
            mirror(0.0, -0.01, 90.0, 0.6, id = "bottom"),
        )
        val capped = run(*gallery, limits = TraceLimits(maxBounces = 40))
        assertEquals(41, capped.segments.size)
        assertConserved(capped)
        assertEquals(10, run(*gallery, limits = TraceLimits(maxSegments = 10)).segments.size)

        val dim = trapped(1e-9, TraceLimits())
        assertEquals(1e-12, dim.cutOff, 1e-20)
        assertConserved(dim)
    }

    @Test fun `power is conserved and results stay finite on random benches`() {
        val random = Random(20261225)
        repeat(3_000) { round ->
            fun pose() = Pose(Vec2(random.nextDouble(-0.3, 0.3), random.nextDouble(-0.3, 0.3)), random.nextDouble(0.0, 2 * PI))
            val parts = List(random.nextInt(2, 14)) { i ->
                when (random.nextInt(4)) {
                    0 -> LaserSource("p$i", pose(), power = random.nextDouble(0.0, 5e-3))
                    1 -> Receiver("p$i", pose())
                    2 -> Obstacle("p$i", pose(), 0.03, 0.03)
                    else -> PlaneMirror("p$i", pose(), random.nextDouble(0.02, 0.4), random.nextDouble(0.5, 1.0))
                }
            }
            val t = run(*parts.toTypedArray())
            assertConserved(t)
            for (s in t.segments) {
                assertTrue("round $round", s.start.isFinite && s.end.isFinite)
                assertEquals(1.0, s.direction.length, 1e-12)
                s.hit?.reflectionAngle?.let { assertEquals(s.hit.incidenceAngle, it, 1e-9) }
            }
        }
    }

    @Test fun `light retraces its path when reversed`() {
        val forward = run(laser(-0.2, -0.1, 7.0), mirror(0.1, -0.05, 140.0, 0.2), mirror(-0.05, 0.2, 300.0, 0.3, id = "second"))
        assertEquals(3, forward.segments.size)
        val last = forward.segments.last()
        val back = LaserSource("back", Pose(last.start + last.direction * 0.05, (-last.direction).angle))
        val reverse = run(back, mirror(0.1, -0.05, 140.0, 0.2), mirror(-0.05, 0.2, 300.0, 0.3, id = "second"))
        val origin = forward.segments.first().start
        val final = reverse.segments[2]
        assertNotNull(final)
        assertEquals("passes through the original source", 0.0, (origin - final.start) cross final.direction, 1e-12)
    }
}
