package com.spectralis.optics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

/** Scientific correctness at transparent boundaries, against textbook formulas. */
class RefractionTest {
    private val yellow = Wavelength.ofNanometres(589.0)
    private fun rad(degrees: Double) = Angles.toRadians(degrees)
    private fun Material.n() = refractiveIndex(yellow)
    private fun run(vararg parts: OpticalComponent) = trace(Bench(components = parts.toList()))
    private fun assertConserved(t: TraceResult) =
        assertEquals(t.emitted, t.received.values.sum() + t.absorbed + t.escaped + t.cutOff, 1e-12 * maxOf(t.emitted, 1e-3))

    /** A laser aimed at the origin, arriving [theta] radians from the direction [from]. */
    private fun aimedAtOrigin(from: Double, theta: Double, distance: Double = 0.25): LaserSource {
        val start = Vec2.fromAngle(from + theta) * distance
        return LaserSource("laser", Pose(start, (-start).angle), yellow)
    }

    /** A block whose left face passes through the origin, facing left. */
    private fun slab(material: Material, width: Double = 0.1, height: Double = 0.5) =
        GlassBlock("slab", Pose(Vec2(width / 2, 0.0)), material, width, height)

    @Test fun `entering a medium follows Snell's law at every angle`() {
        for (m in Material.entries) for (degrees in listOf(0.0, 1e-4, 10.0, 30.0, 45.0, 60.0, 80.0, 89.0, -30.0, -75.0)) {
            val hit = run(aimedAtOrigin(PI, rad(degrees)), slab(m)).segments.first().hit!!
            assertEquals(HitKind.Refracted, hit.kind)
            assertEquals(abs(rad(degrees)), hit.incidenceAngle, 1e-12)
            assertEquals("$m $degrees", asin(sin(abs(rad(degrees))) / m.n()), hit.refractionAngle!!, 1e-12)
            assertEquals(hit.incidenceAngle, hit.reflectionAngle!!, 1e-12)
            // It crosses the normal to the other side: arriving from above, it goes on downwards.
            assertTrue(hit.refracted!!.x > 0)
            assertTrue(hit.refracted!!.y * -sin(PI + rad(degrees)) >= 0)
        }
    }

    @Test fun `leaving a medium bends light away from the normal up to the critical angle`() {
        for (m in Material.entries) {
            val critical = asin(1 / m.n())
            fun leaving(theta: Double): Hit {
                // The laser sits inside a large block and aims at the middle of its right face.
                val start = Vec2.fromAngle(PI - theta) * 0.1
                val block = GlassBlock("block", Pose(Vec2(-0.25, 0.0)), m, 0.5, 0.55)
                return run(LaserSource("laser", Pose(start, (-start).angle), yellow), block).segments.first().hit!!
            }
            val below = leaving(critical - 1e-6)
            assertEquals("$m", HitKind.Refracted, below.kind)
            assertTrue(below.refractionAngle!! > rad(89.0))
            val beyond = leaving(critical + 1e-6)
            assertEquals("$m", HitKind.TotallyReflected, beyond.kind)
            assertNull(beyond.refracted)
            assertEquals(beyond.incidenceAngle, beyond.reflectionAngle!!, 1e-12)
            assertEquals(asin(m.n() * sin(critical / 2)), leaving(critical / 2).refractionAngle!!, 1e-12)
        }
    }

    @Test fun `known critical angles`() {
        assertEquals(48.6, Angles.toDegrees(asin(1 / Material.Water.n())), 0.05)
        assertEquals(41.2, Angles.toDegrees(asin(1 / Material.Glass.n())), 0.05)
        assertEquals(24.4, Angles.toDegrees(asin(1 / Material.Diamond.n())), 0.05)
    }

    @Test fun `total reflection loses no power`() {
        val t = run(aimedAtOrigin(PI, 0.0), Prism("p", Pose(Vec2(0.03, 0.0), PI), side = 0.1, apexAngle = PI / 2))
        t.segments.filter { it.hit?.kind == HitKind.TotallyReflected }.let { assertTrue(it.isNotEmpty()) }
        t.segments.forEachIndexed { i, s ->
            if (s.hit?.kind == HitKind.TotallyReflected) {
                assertNotNull(t.segments.drop(i + 1).find { it.start == s.end && it.power == s.power })
            }
        }
        assertConserved(t)
    }

    @Test fun `a slab shifts light sideways without turning it`() {
        val width = 0.1
        for (degrees in listOf(15.0, 40.0, 65.0)) {
            val theta = rad(degrees)
            val inside = asin(sin(theta) / Material.Glass.n())
            val t = run(aimedAtOrigin(PI, theta), slab(Material.Glass, width))
            val first = t.segments.first()
            val out = t.segments.first { it.hit == null && it.direction.x > 0 }
            assertEquals(0.0, out.direction.distanceTo(first.direction), 1e-12)
            val shift = abs((out.start - first.start) cross first.direction)
            assertEquals(width * sin(theta - inside) / cos(inside), shift, 1e-12)
        }
    }

    @Test fun `reflectance at normal incidence matches the textbook value`() {
        for (m in Material.entries) {
            val n = m.n()
            val expected = ((n - 1) / (n + 1)) * ((n - 1) / (n + 1))
            assertEquals(expected, fresnelReflectance(1.0, n, 0.0, 0.0), 1e-15)
            assertEquals(expected, fresnelReflectance(n, 1.0, 0.0, 0.0), 1e-15)
        }
        assertEquals("glass reflects about 4 %", 0.042, fresnelReflectance(1.0, Material.Glass.n(), 0.0, 0.0), 0.0005)
    }

    @Test fun `at Brewster's angle only one polarisation reflects`() {
        val n = Material.Glass.n()
        val angle = atan(n)
        val out = asin(sin(angle) / n)
        assertEquals("the rays are perpendicular", PI / 2, angle + out, 1e-12)
        // With no p-polarised reflection, the mean is half of the s-polarised value.
        val s = (cos(angle) - n * cos(out)) / (cos(angle) + n * cos(out))
        assertEquals(s * s / 2, fresnelReflectance(1.0, n, angle, out), 1e-15)
    }

    @Test fun `reflectance approaches one at grazing incidence and at the critical angle`() {
        val n = Material.Glass.n()
        assertTrue(fresnelReflectance(1.0, n, rad(89.99), asin(sin(rad(89.99)) / n)) > 0.99)
        val inside = asin(1 / n) - 1e-9
        assertTrue(fresnelReflectance(n, 1.0, inside, asin(n * sin(inside))) > 0.99)
    }

    /** Summing every bounce inside a slab gives (1 − R) / (1 + R) of the light on the far side. */
    @Test fun `all the internal reflections of a slab add up`() {
        for (m in Material.entries) {
            val r = fresnelReflectance(1.0, m.n(), 0.0, 0.0)
            val t = run(
                aimedAtOrigin(PI, 0.0), slab(m),
                Receiver("r", Pose(Vec2(0.25, 0.0), PI)),
            )
            assertEquals("$m", 1e-3 * (1 - r) / (1 + r), t.received["r"]!!, 1e-3 * 2e-6)
            assertConserved(t)
        }
    }

    @Test fun `light through a prism retraces its path when reversed`() {
        val prism = Prism("p", Pose(Vec2(0.0, 0.0), rad(90.0)), side = 0.12)
        val start = Vec2(-0.25, -0.12)
        val there = run(LaserSource("laser", Pose(start, (Vec2(-0.03, 0.0) - start).angle), yellow), prism)
        val out = there.segments.filter { it.hit == null }.maxBy { it.power }
        val back = run(LaserSource("back", Pose(out.start + out.direction * 0.1, (-out.direction).angle), yellow), prism)
        val home = back.segments.filter { it.hit == null }.maxBy { it.power }
        assertEquals(0.0, (start - home.start) cross home.direction, 1e-12)
        assertEquals(0.0, home.direction.distanceTo(-there.segments.first().direction), 1e-12)
    }

    /** At minimum deviation D, n = sin((A + D) / 2) / sin(A / 2). It is how indices are measured. */
    @Test fun `minimum deviation of a prism gives back its index`() {
        val apex = rad(60.0)
        for (m in listOf(Material.Water, Material.Acrylic, Material.Glass)) {
            var least = Double.MAX_VALUE
            var degrees = 30.0
            while (degrees < 80.0) {
                val inside = asin(sin(rad(degrees)) / m.n())
                // Aim at the middle of the left-hand face; the prism's apex points up.
                val prism = Prism("p", Pose(Vec2.Zero, PI / 2), m, side = 0.2, apexAngle = apex)
                val corners = prism.housing.vertices.map(prism.pose::toBench)
                val face = corners.filter { it.x < 0.0 + 1e-9 }.let { (a, b) -> (a + b) * 0.5 }
                val from = face + Vec2.fromAngle(PI - apex / 2 + rad(degrees)) * 0.1
                val t = run(LaserSource("laser", Pose(from, (face - from).angle), yellow), prism)
                val entry = t.segments.first()
                assertEquals(inside, entry.hit!!.refractionAngle!!, 1e-12)
                t.segments.filter { it.hit == null && it.start.x > 0 }.maxByOrNull { it.power }?.let {
                    least = minOf(least, angleBetween(entry.direction, it.direction))
                }
                degrees += 0.05
            }
            assertEquals("$m", m.n(), sin((apex + least) / 2) / sin(apex / 2), 1e-5)
        }
    }

    @Test fun `touching blocks of one material act as a single block`() {
        val laser = aimedAtOrigin(PI, rad(35.0))
        fun exit(vararg parts: OpticalComponent) = run(laser, *parts).segments.filter { it.hit == null && it.direction.x > 0 }.maxBy { it.power }
        val whole = exit(slab(Material.Glass, 0.1))
        val halves = exit(
            GlassBlock("a", Pose(Vec2(0.025, 0.0)), width = 0.05, height = 0.5),
            GlassBlock("b", Pose(Vec2(0.075, 0.0)), width = 0.05, height = 0.5),
        )
        assertEquals(0.0, (whole.start - halves.start) cross whole.direction, 1e-9)
        assertEquals(whole.power, halves.power, 1e-9)
    }

    @Test fun `touching blocks of different materials share one boundary`() {
        val theta = rad(50.0)
        val t = run(
            aimedAtOrigin(PI, theta),
            GlassBlock("water", Pose(Vec2(0.025, 0.0)), Material.Water, 0.05, 0.5),
            GlassBlock("glass", Pose(Vec2(0.075, 0.0)), Material.Glass, 0.05, 0.5),
        )
        val between = t.segments.first { it.hit != null && abs(it.end.x - 0.05) < 1e-9 }.hit!!
        // n sin θ is the same in every parallel layer.
        assertEquals(sin(theta), Material.Water.n() * sin(between.incidenceAngle), 1e-12)
        assertEquals(sin(theta), Material.Glass.n() * sin(between.refractionAngle!!), 1e-12)
        assertConserved(t)
    }

    @Test fun `light slows and shortens but keeps its frequency`() {
        for (m in Material.entries) {
            assertEquals(m.n(), SPEED_OF_LIGHT / m.speedOfLight(yellow), 1e-12)
            assertEquals(yellow.frequency, m.speedOfLight(yellow) / m.wavelengthInside(yellow), 1e3)
        }
        assertEquals(1.24e8, Material.Diamond.speedOfLight(yellow), 1e6)
    }

    @Test fun `beam depth and angle inside a block agree`() {
        val theta = rad(30.0)
        val entry = run(aimedAtOrigin(PI, theta), slab(Material.Water)).segments.first().hit!!
        val inside = run(aimedAtOrigin(PI, theta), slab(Material.Water)).segments[1]
        assertEquals(0.1 * tan(entry.refractionAngle!!), abs(inside.end.y - inside.start.y), 1e-12)
    }

    @Test fun `power is conserved with transparent parts on random benches`() {
        val random = Random(4)
        repeat(1_500) { round ->
            fun pose() = Pose(Vec2(random.nextDouble(-0.3, 0.3), random.nextDouble(-0.3, 0.3)), random.nextDouble(0.0, 2 * PI))
            val parts = List(random.nextInt(3, 10)) { i ->
                val material = Material.entries.random(random)
                when (random.nextInt(6)) {
                    0, 1 -> LaserSource("p$i", pose(), yellow)
                    2 -> PlaneMirror("p$i", pose(), random.nextDouble(0.02, 0.3), random.nextDouble(0.8, 1.0))
                    3 -> Receiver("p$i", pose())
                    4 -> GlassBlock("p$i", pose(), material, random.nextDouble(0.02, 0.2), random.nextDouble(0.02, 0.2))
                    else -> Prism("p$i", pose(), material, random.nextDouble(0.03, 0.2), random.nextDouble(0.3, 2.5))
                }
            }
            val t = run(*parts.toTypedArray())
            assertConserved(t)
            for (s in t.segments) {
                assertTrue("round $round", s.end.isFinite && s.power > 0)
                assertEquals(1.0, s.direction.length, 1e-12)
            }
        }
    }
}
