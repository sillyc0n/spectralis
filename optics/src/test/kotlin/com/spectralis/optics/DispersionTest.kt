package com.spectralis.optics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.random.Random

/** Colour-dependent refraction, against catalogue and handbook values. */
class DispersionTest {
    private fun Material.n(nm: Double) = refractiveIndex(Wavelength.ofNanometres(nm))
    private val blueF = 486.13
    private val yellowD = 587.56
    private val redC = 656.27

    @Test fun `glass indices match the manufacturer's catalogue`() {
        assertEquals(1.52238, Material.Glass.n(blueF), 1e-5)
        assertEquals(1.51680, Material.Glass.n(yellowD), 1e-5)
        assertEquals(1.51432, Material.Glass.n(redC), 1e-5)
        assertEquals(1.78472, Material.Flint.n(yellowD), 1e-5)
    }

    @Test fun `other indices match handbook values`() {
        assertEquals(1.333, Material.Water.n(589.3), 5e-4)
        assertEquals(1.491, Material.Acrylic.n(589.3), 1e-3)
        assertEquals(2.417, Material.Diamond.n(589.3), 1e-3)
    }

    /** V = (n_d − 1) / (n_F − n_C): the usual measure of how little a glass spreads colours. */
    @Test fun `Abbe numbers match the catalogue`() {
        fun abbe(m: Material) = (m.n(yellowD) - 1) / (m.n(blueF) - m.n(redC))
        assertEquals(64.17, abbe(Material.Glass), 0.05)
        assertEquals(25.68, abbe(Material.Flint), 0.05)
    }

    @Test fun `shorter wavelengths are always slowed more`() {
        for (m in Material.entries) for (nm in 390..770 step 10) {
            assertTrue("$m $nm", m.n(nm.toDouble()) > m.n(nm + 10.0))
        }
    }

    private fun prismBench(source: OpticalComponent, material: Material = Material.Flint) = Bench(
        components = listOf(source, Prism("prism", Pose(Vec2(0.0, 0.18), Angles.toRadians(57.0)), material, side = 0.1)),
    )
    private val lamp = WhiteLamp("lamp", Pose(Vec2(-0.2, 0.2)))

    private fun TraceResult.spectrum() = segments.filter { it.hit == null && it.direction.y < -0.5 }
        .groupBy { it.wavelength.nanometres }.mapValues { (_, s) -> s.maxBy { it.power } }

    @Test fun `a prism puts the colours in order and violet turns most`() {
        val straight = Vec2(1.0, 0.0)
        val turned = trace(prismBench(lamp)).spectrum().toSortedMap().values.map { angleBetween(straight, it.direction) }
        assertEquals(WhiteLamp.SAMPLES, turned.size)
        assertEquals(turned.sortedDescending(), turned)
        assertEquals(10.8, Angles.toDegrees(turned.first() - turned.last()), 0.1)
    }

    @Test fun `crown glass spreads colours less than flint`() {
        fun spread(m: Material) = trace(prismBench(lamp, m)).spectrum().values.map { it.direction.angle }.let { it.max() - it.min() }
        assertTrue(spread(Material.Glass) < spread(Material.Flint) / 4)
    }

    @Test fun `one colour stays one colour`() {
        val green = Wavelength.ofNanometres(540.0)
        val t = trace(prismBench(LaserSource("laser", lamp.pose, green)))
        assertEquals(setOf(green), t.segments.map { it.wavelength }.toSet())
        // A lone colour takes exactly the path it takes as part of white light.
        val alone = t.spectrum().values.single().direction
        val among = trace(prismBench(lamp)).spectrum().entries.first { it.key in 539.0..541.0 }.value.direction
        assertEquals(0.0, alone.distanceTo(among), 1e-12)
    }

    @Test fun `without glass white light stays together`() {
        val t = trace(Bench(components = listOf(lamp, PlaneMirror("m", Pose(Vec2(0.1, 0.2), Angles.toRadians(200.0))))))
        assertEquals(1, t.segments.filter { it.hit == null }.map { it.direction }.toSet().size)
        assertEquals(WhiteLamp.SAMPLES, t.segments.map { it.wavelength }.toSet().size)
    }

    @Test fun `power is conserved for white light on random benches`() {
        val random = Random(5)
        repeat(300) {
            fun pose() = Pose(Vec2(random.nextDouble(-0.3, 0.3), random.nextDouble(-0.3, 0.3)), random.nextDouble(0.0, 2 * PI))
            val t = trace(
                Bench(
                    components = listOf(
                        WhiteLamp("w", pose()), Prism("p", pose(), Material.entries.random(random)),
                        GlassBlock("g", pose(), Material.entries.random(random)), PlaneMirror("m", pose()), Receiver("r", pose()),
                    ),
                ),
            )
            assertEquals(1e-3, t.emitted, 1e-15)
            assertEquals(t.emitted, t.received.values.sum() + t.absorbed + t.escaped + t.cutOff, 1e-15)
        }
    }

    private fun atTip(degrees: Double, light: LightSource, material: Material = Material.Glass) = trace(
        Bench(components = listOf(light, Prism("p", Pose(Vec2.Zero, Angles.toRadians(degrees)), material))),
    )

    /** On the grid of holes this is easily reached, and one face alone would let the light pass as if there were no prism. */
    @Test fun `a beam that meets the tip of a prism is halved by its two faces`() {
        val lamp = WhiteLamp("lamp", Pose(Vec2(-0.2, 0.0)))
        for (degrees in listOf(0.0, 60.0, 180.0)) for (material in Material.entries) {
            val light = atTip(degrees, lamp, material)
            val gone = light.segments.filter { it.hit == null }
            val straight = gone.filter { kotlin.math.abs(it.direction.y) < 1e-9 && it.direction.x > 0 }.sumOf { it.power }
            assertTrue("$material $degrees: $straight", straight < 0.05 * light.emitted)
            val up = gone.filter { it.direction.y > 1e-9 }.sumOf { it.power }
            val down = gone.filter { it.direction.y < -1e-9 }.sumOf { it.power }
            assertEquals("$material $degrees", up, down, 1e-9 * light.emitted)
            assertEquals(light.emitted, light.received.values.sum() + light.absorbed + light.escaped + light.cutOff, 1e-12)
        }
    }

    @Test fun `each half behaves like a beam just beside the tip`() {
        fun colours(y: Double, up: Boolean) = trace(
            Bench(components = listOf(WhiteLamp("lamp", Pose(Vec2(-0.2, y))), Prism("p", Pose(Vec2.Zero, Angles.toRadians(180.0))))),
        ).segments.filter { it.hit == null && it.power > 1e-5 && (it.direction.y > 0) == up }.map { it.direction.angle }.distinctBy { Math.round(it * 1e9) }.sorted()
        for (up in listOf(true, false)) {
            val tip = colours(0.0, up)
            val beside = colours(if (up) -1e-4 else 1e-4, up) + colours(if (up) 1e-4 else -1e-4, up)
            assertTrue("a spectrum", tip.size >= 31 && tip.last() - tip.first() > Angles.toRadians(1.0))
            for (angle in tip) assertTrue("$angle", beside.any { kotlin.math.abs(it - angle) < 1e-6 })
        }
    }
}
