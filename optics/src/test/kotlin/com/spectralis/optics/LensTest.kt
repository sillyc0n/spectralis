package com.spectralis.optics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class LensTest {
    private val yellow = Wavelength.ofNanometres(589.0)
    private fun box(width: Double, x: Double = -0.2) = RayBox("box", Pose(Vec2(x, 0.0)), yellow, 1e-3, 5, width)

    /** Where the strong rays that leave to the right cross the axis; negative if they only seem to come from there. */
    private fun crossings(bench: Bench) = trace(bench).segments
        .filter { it.hit == null && it.direction.x > 0 && it.power > 1e-4 && abs(it.direction.y) > 1e-9 }
        .map { it.start.x - it.start.y * it.direction.x / it.direction.y }

    @Test fun `light near the axis meets where the equation of the lensmaker says`() {
        for (material in Material.entries) for (radius in listOf(0.08, 0.15, 0.4, -0.08, -0.15)) {
            val lens = Lens("lens", Pose(Vec2.Zero), material, radius, 0.06)
            val found = crossings(Bench(components = listOf(box(0.0004), lens)))
            assertEquals("$material $radius", 4, found.size)
            for (x in found) assertEquals("$material $radius", lens.focus(yellow), x, 2e-4 * abs(lens.focus(yellow)))
        }
    }

    @Test fun `a real lens bends light far from the axis too much`() {
        val lens = Lens("lens", Pose(Vec2.Zero))
        val rim = crossings(Bench(components = listOf(box(0.06), lens))).min()
        assertTrue("$rim", rim < lens.focus(yellow) * 0.97 && rim > lens.focus(yellow) * 0.7)
    }

    @Test fun `a lens forms an image where the lens equation says`() {
        val lens = Lens("lens", Pose(Vec2.Zero), radius = 0.12, height = 0.06)
        val n = lens.material.refractiveIndex(yellow)
        val t = lens.thickness
        val f = 1 / ((n - 1) * (2 / lens.radius - (n - 1) * t / (n * lens.radius * lens.radius)))
        // Distances in the lens equation count from the principal planes, this far inside the middle.
        val plane = f - lens.focus(yellow)
        for (object_ in listOf(0.18, 0.24, 0.30)) {
            val lamp = PointLamp("lamp", Pose(Vec2(-object_, 0.0)), yellow, spread = 0.004)
            val u = object_ + plane
            val expected = 1 / (1 / f - 1 / u) - plane
            for (x in crossings(Bench(components = listOf(lamp, lens)))) assertEquals("$object_", expected, x, 1e-3 * expected)
        }
    }

    @Test fun `light aimed at the middle of a face's circle meets it head on`() {
        val lens = Lens("lens", Pose(Vec2.Zero), radius = -0.1, height = 0.06)
        val middle = lens.pose.toBench(Vec2(-(lens.thickness / 2 + 0.1), 0.0))
        val lamp = PointLamp("lamp", Pose(middle), yellow, spread = 0.4)
        val first = trace(Bench(components = listOf(lamp, lens))).segments.filter { it.start == middle }.mapNotNull { it.hit }
        assertEquals(7, first.size)
        for (hit in first) assertEquals(0.0, hit.incidenceAngle, 1e-6)
    }

    @Test fun `no light is lost or made up with lenses anywhere`() {
        val random = Random(4)
        repeat(1500) { i ->
            fun pose() = Pose(Vec2(random.nextDouble(-0.25, 0.25), random.nextDouble(-0.25, 0.25)), random.nextDouble(6.28))
            val lenses = List(3) {
                Lens("lens$it", pose(), Material.entries.random(random), random.nextDouble(0.05, 0.4) * if (random.nextBoolean()) 1 else -1, random.nextDouble(0.03, 0.09))
            }
            val light = trace(Bench(components = lenses + RayBox("box", pose()) + PointLamp("lamp", pose()) + Receiver("r", pose()) + PlaneMirror("m", pose())))
            assertEquals("$i", light.emitted, light.received.values.sum() + light.absorbed + light.escaped + light.cutOff, 1e-12)
            for (s in light.segments) s.hit?.let { hit -> assertTrue("$i", hit.point.isFinite && hit.incidenceAngle <= Math.PI / 2 + 1e-9) }
        }
    }

    @Test fun `reversed light retraces its path through a lens`() {
        val lens = Lens("lens", Pose(Vec2.Zero, 0.2), radius = 0.1)
        val there = trace(Bench(components = listOf(LaserSource("laser", Pose(Vec2(-0.2, 0.015)), yellow), lens)))
        val out = there.segments.first { it.hit == null && it.power > 5e-4 }
        val start = out.start + out.direction * 0.2
        val back = trace(Bench(components = listOf(LaserSource("laser", Pose(start, (-out.direction).angle), yellow), lens)))
        val last = back.segments.first { it.hit == null && it.power > 5e-4 }
        assertEquals(0.0, last.direction.y, 1e-9)
        assertEquals(0.015, last.start.y, 1e-9)
    }

    @Test fun `the outline stays close to the true shape`() {
        for (radius in listOf(0.05, -0.05, 0.3)) {
            val lens = Lens("lens", Pose(Vec2.Zero), radius = radius, height = 0.08)
            val random = Random(1)
            var differ = 0
            repeat(20_000) {
                val p = Vec2(random.nextDouble(-0.06, 0.06), random.nextDouble(-0.045, 0.045))
                if (lens.covers(p) != (p in lens.housing)) differ++
            }
            assertTrue("$radius $differ", differ < 60)
        }
    }
}
