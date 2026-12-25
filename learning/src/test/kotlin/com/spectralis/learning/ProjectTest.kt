package com.spectralis.learning

import com.spectralis.optics.Angles
import com.spectralis.optics.Bench
import com.spectralis.optics.GlassBlock
import com.spectralis.optics.HitKind
import com.spectralis.optics.Lens
import com.spectralis.optics.Material
import com.spectralis.optics.Obstacle
import com.spectralis.optics.OpticalComponent
import com.spectralis.optics.PlaneMirror
import com.spectralis.optics.PointLamp
import com.spectralis.optics.Pose
import com.spectralis.optics.Prism
import com.spectralis.optics.RayBox
import com.spectralis.optics.Receiver
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import com.spectralis.optics.trace
import com.spectralis.waves.WaveSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectTest {
    private val all = LessonCatalog.load("en").projects
    private val projects = all.filterIsInstance<RayProject>().associateBy { it.id }
    private val waveProjects = all.filterIsInstance<WaveProject>().associateBy { it.id }

    private fun at(x: Double, y: Double, degrees: Double) = Pose(Vec2(x, y), Angles.toRadians(degrees))
    private fun mirror(id: String, x: Double, y: Double, degrees: Double) = PlaneMirror(id, at(x, y, degrees), reflectance = 0.95)

    private fun lens(x: Double, mm: Int) = Lens("lens$x", at(x, 0.0, 0.0), radius = mm / 1000.0)

    /** One design that works for each project, using only what a finger can set: grid holes and whole degrees. */
    private val designs: Map<String, List<OpticalComponent>> = mapOf(
        "over-the-wall" to listOf(mirror("m1", -0.1, -0.15, 120.0), mirror("m2", 0.1, 0.2, 263.0)),
        "without-a-mirror" to listOf(Prism("p", at(0.0, -0.05, 0.0))),
        "watch-the-beam" to listOf(GlassBlock("g", at(0.0, 0.0, 133.0), width = 0.025, height = 0.025 * 100 / 60)),
        "two-colours" to listOf(Prism("p", at(0.0, 0.175, 55.0), Material.Flint, side = 0.100)),
        "two-rooms" to listOf(
            GlassBlock("g", at(0.0, 0.0, 135.0), Material.Diamond, width = 0.020, height = 0.020 * 100 / 60), mirror("m", 0.0, 0.2, 315.0),
        ),
        "sidestep" to listOf(GlassBlock("g", at(0.0, 0.0, 137.0), Material.Water, width = 0.110, height = 0.110 * 100 / 60)),
        "keyhole" to listOf(lens(-0.175, 240)),
        "searchlight" to listOf(lens(-0.05, 185)),
        "wider-beam" to listOf(lens(-0.1, -100), lens(0.05, 252)),
        "camera" to listOf(lens(0.05, 112)),
        "light-pipe" to listOf(mirror("m", -0.25, 0.0, 331.0)),
        "only-green" to listOf(
            Prism("p", at(0.0, 0.175, 55.0), Material.Flint, side = 0.100),
            Obstacle("left", at(0.1, -0.1, 0.0), GREEN_LEFT, GREEN_LEFT), Obstacle("right", at(0.175, -0.1, 0.0), GREEN_RIGHT, GREEN_RIGHT),
        ),
    )

    private fun RayProject.with(parts: List<OpticalComponent>) = trace(Bench(components = scene.components + parts))
    private fun RayProject.report(parts: List<OpticalComponent>) = measure(with(parts)).map { it ?: Double.NaN }

    @Test fun `every project has a design that meets it with the parts supplied`() {
        assertEquals(designs.keys, projects.keys)
        for ((id, design) in designs) {
            val project = projects.getValue(id)
            assertFalse("$id is met at the start", project.isMet(project.with(emptyList())))
            assertTrue("$id: ${project.report(design)}", project.isMet(project.with(design)))
            for (part in design) {
                assertEquals("on the grid", 0.0, part.pose.position.distanceTo(Bench.nearestHole(part.pose.position)), 1e-9)
            }
            val used = design.groupingBy { if (it is Lens) (if (it.radius > 0) ProjectPart.Lens else ProjectPart.DivergingLens) else if (it is PlaneMirror) ProjectPart.Mirror else if (it is Prism) ProjectPart.Prism else if (it is Obstacle) ProjectPart.DarkBlock else ProjectPart.ClearBlock }.eachCount()
            for ((kind, count) in used) assertTrue("$id $kind", count <= (project.parts[kind] ?: 0))
        }
    }

    /** A finger is rarely exact. One degree either way must still do. */
    @Test fun `designs tolerate a degree of error in any part`() {
        val failures = designs.flatMap { (id, design) ->
            val project = projects.getValue(id)
            design.flatMap { part ->
                listOf(-1.0, 1.0).mapNotNull { by ->
                    val moved = design.map { if (it === part) it.withPose(it.pose.turnedTo(it.pose.rotation + Angles.toRadians(by))) else it }
                    if (project.isMet(project.with(moved))) null else "$id ${part.id} $by: ${project.report(moved)}"
                }
            }
        }
        assertEquals(emptyList<String>(), failures)
    }

    /** The strongest hint names a design. It has to be the one that is tested here. */
    @Test fun `the last hint gives the settings of a design that works`() {
        val catalog = LessonCatalog.load("en")
        for ((id, design) in designs) {
            val hint = catalog.hints(projects.getValue(id)).last()
            for (part in design) if (part is Lens) assertTrue("$id: $hint", "%.0f mm".format(kotlin.math.abs(part.radius) * 1000) in hint)
            for (part in design) if (part !is Obstacle && part !is Lens) {
                assertTrue("$id: $hint", "%.0f°".format(Angles.toDegrees(part.pose.rotation)) in hint.replace("glass at 0°", "0°"))
            }
            for (part in design) if (part is GlassBlock) assertTrue("$id: $hint", "%.0f mm".format(part.width * 1000) in hint)
        }
        val waves = mapOf(
            "protect-the-sensor" to WaveSetup(Wavelength.ofNanometres(550.0), 2, 1e-6, 3e-6),
            "cancel-a-line" to WaveSetup(Wavelength.ofNanometres(600.0), 2, 2e-6, 4e-6),
            "dark-edge" to WaveSetup(Wavelength.ofNanometres(620.0), 1, 1.5e-6, 4e-6),
            "tell-colours-apart" to WaveSetup(Wavelength.ofNanometres(600.0), 5, 1e-6, 2.5e-6),
        )
        assertEquals(waveProjects.keys, waves.keys)
        for ((id, setup) in waves) {
            val project = waveProjects.getValue(id)
            assertTrue(id, project.isMet(setup) && project.accepts(setup))
            assertTrue(id, "%.1f µm".format(java.util.Locale.ROOT, (if (setup.count == 1) setup.width else setup.spacing) * 1e6) in catalog.hints(project).last())
        }
    }

    /** What the second hint of "Watch the beam" says. */
    @Test fun `a block is too thick as it comes and must tilt the right way`() {
        val watch = projects.getValue("watch-the-beam")
        fun block(degrees: Int, width: Double) = watch.report(listOf(GlassBlock("g", at(0.0, 0.0, degrees.toDouble()), width = width, height = width * 100 / 60)))
        assertFalse((0 until 180).any { watch.isMetWith(block(it, 0.060)) })
        assertTrue("misses the main receiver", block(133, 0.060)[0] < 0.1e-3)
        assertTrue("sends the faint beam down", block(47, 0.025).let { it[0] > 0.8e-3 && it[1] < 0.01e-3 })
        for (degrees in 130..135) assertTrue("$degrees", watch.isMetWith(block(degrees, 0.025)))
    }

    /** The tempting solutions must fail for the reason the text gives. */
    @Test fun `each specification rules out the careless design`() {
        val wall = projects.getValue("over-the-wall")
        assertTrue("two mirrors", 0.95 * 0.95 * 1e-3 >= 0.9e-3)
        assertTrue("three mirrors", 0.95 * 0.95 * 0.95 * 1e-3 < 0.9e-3)
        assertEquals(0.95 * 0.95 * 1e-3, wall.report(designs.getValue(wall.id)).single(), 1e-9)

        val turn = projects.getValue("without-a-mirror")
        for (dense in listOf(Material.Flint, Material.Diamond)) {
            assertFalse("$dense", turn.isMet(turn.with(listOf(Prism("p", at(0.0, -0.05, 0.0), dense)))))
        }
        val watch = projects.getValue("watch-the-beam")
        assertFalse("too thick", watch.isMet(watch.with(listOf(GlassBlock("g", at(0.0, 0.0, 315.0))))))
        val colours = projects.getValue("two-colours")
        assertFalse("ordinary glass", (0 until 360).any { d ->
            colours.isMet(colours.with(listOf(Prism("p", at(0.0, 0.175, d.toDouble()), Material.Glass, side = 0.100))))
        })
    }

    /** A new part lands in the middle. A beam that met a prism exactly at its tip would seem to ignore it. */
    @Test fun `a new prism bends the beam at once`() {
        val project = projects.getValue("without-a-mirror")
        val light = project.with(listOf(Prism("p", Pose(Vec2.Zero))))
        assertFalse(project.isMet(light))
        assertTrue(light.segments.any { it.hit?.kind == HitKind.TotallyReflected })
    }

    /** What the text says: some angles only turn the light, because it is reflected inside and leaves as it came. */
    @Test fun `a prism spreads white light at some angles only`() {
        val project = projects.getValue("two-colours")
        fun spread(degrees: Int, y: Double): Double {
            val light = project.with(listOf(Prism("p", at(0.0, y, degrees.toDouble()), Material.Flint)))
            fun brightest(nm: Double) = light.segments.filter { it.hit == null && kotlin.math.abs(it.wavelength.nanometres - nm) < 1 }.maxBy { it.power }.direction.angle
            return kotlin.math.abs(Angles.toDegrees(brightest(400.0) - brightest(700.0)))
        }
        assertEquals("leaves white", 0.0, spread(0, 0.175), 1e-6)
        assertTrue("leaves coloured", spread(50, 0.175) > 5)
    }

    private fun RayProject.effect(prism: Prism?) = Bench(components = scene.components + listOfNotNull(prism)).let { prismEffect(it, trace(it)) }

    @Test fun `the bench says what a prism does to white light`() {
        val project = projects.getValue("two-colours")
        fun effect(degrees: Double, material: Material, y: Double = 0.175) = project.effect(Prism("p", at(0.0, y, degrees), material))
        assertEquals(PrismEffect.NoPrism, project.effect(null))
        assertEquals(PrismEffect.Missed, effect(65.0, Material.Flint, y = 0.0))
        assertEquals(PrismEffect.StaysWhite, effect(0.0, Material.Glass))
        assertEquals(PrismEffect.StaysWhite, effect(0.0, Material.Glass, y = 0.2))
        assertEquals(PrismEffect.StaysWhite, effect(0.0, Material.Flint))
        assertEquals("a player's design", PrismEffect.TooDense, project.effect(Prism("p", at(-0.075, 0.175, 359.0), Material.Diamond, side = 0.113)))
        assertEquals(PrismEffect.Spreads, project.effect(designs.getValue(project.id).single() as Prism))
        assertEquals("no white light", null, projects.getValue("without-a-mirror").effect(Prism("p", at(0.0, 0.0, 0.0))))
    }

    /** Wherever a new prism is dragged into the beam, colours have to appear without any turning. */
    @Test fun `a prism as it comes spreads the colours`() {
        for (id in listOf("two-colours", "only-green")) for (material in listOf(Material.Glass, Material.Flint)) {
            val project = projects.getValue(id)
            for (y in listOf(0.2, 0.175)) for (x in listOf(-0.1, 0.0, 0.1)) {
                val prism = Prism("p", at(x, y, project.prismDegrees), material)
                assertEquals("$id $material $x $y", PrismEffect.Spreads, project.effect(prism))
                assertFalse("there is still something to do", project.isMet(project.with(listOf(prism))))
            }
        }
    }

    /** Every place on the axis for a lens, except inside the equipment. */
    private val places = (-7..7).map { it * Bench.HOLE_PITCH }

    @Test fun `lens projects have several designs, and a lens as it comes is not one`() {
        for (id in listOf("keyhole", "searchlight", "camera")) {
            val project = projects.getValue(id)
            fun works(x: Double, mm: Int) = project.isMet(project.with(listOf(lens(x, mm))))
            assertFalse("$id as it comes", places.any { works(it, 150) })
            val design = designs.getValue(id).single() as Lens
            val mm = (design.radius * 1000).toInt()
            for (by in -5..5) assertTrue("$id ${mm + by}", works(design.pose.position.x, mm + by))
            val good = places.sumOf { x -> (60..400 step 5).count { works(x, it) } }
            assertTrue("$id $good", good in 4..60)
        }
        val wider = projects.getValue("wider-beam")
        for (by in -5..5) assertTrue("$by", wider.isMet(wider.with(listOf(lens(-0.1, -100), lens(0.05, 252 + by)))))
        val alone = places.flatMap { x -> (60..400 step 5).flatMap { listOf(lens(x, it), lens(x, -it)) } }
        assertFalse("one lens is not enough", alone.any { wider.isMet(wider.with(listOf(it))) })
    }

    @Test fun `the picture in the camera is upside down`() {
        val project = projects.getValue("camera")
        val light = project.with(designs.getValue(project.id))
        fun main(lamp: String) = light.segments.filter { it.sourceId == lamp && it.hit?.kind == HitKind.Detected }.maxBy { it.power }.hit!!.componentId
        assertEquals("upper" to "lower", main("green") to main("red"))
    }

    @Test fun `beam width and spread are measured on the main rays`() {
        fun light(vararg parts: OpticalComponent) = trace(Bench(components = parts.toList() + Receiver("r", at(0.2, 0.0, 180.0), 0.09)))
        val width = RayRequirement.BeamWidth("r", atLeastMillimetres = 1.0)
        val spread = RayRequirement.Divergence("r", 2.0)
        val parallel = light(RayBox("b", at(-0.2, 0.0, 0.0), width = 0.03))
        assertEquals(0.03, width.measure(parallel)!!, 1e-12)
        assertEquals(0.0, spread.measure(parallel)!!, 1e-12)
        val fan = light(PointLamp("b", at(0.0, 0.0, 0.0), spread = Angles.toRadians(10.0)))
        assertEquals(Angles.toRadians(10.0), spread.measure(fan)!!, 1e-12)
        assertEquals(null, width.measure(light()))
        assertEquals(null, spread.measure(light()))
    }

    @Test fun `limits work both ways`() {
        val monitor = RayRequirement.Power("r", 0.05, 0.15)
        assertEquals(listOf(false, true, true, false), listOf(0.04, 0.05, 0.15, 0.16).map(monitor::isMet))
        val dark = trace(projects.getValue("two-colours").scene)
        assertEquals(0.0, RayRequirement.Purity("red", 400.0, 700.0, 0.9).measure(dark), 0.0)
    }

    /** Every design the controls can make, as a player could reach it. */
    private fun WaveProject.everything(): List<WaveSetup> =
        controls.fold(listOf(start)) { found, control -> found.flatMap(control::choices) }.distinct()

    @Test fun `every wave project has several designs but is far from trivial`() {
        assertEquals(setOf("protect-the-sensor", "cancel-a-line", "tell-colours-apart", "dark-edge"), waveProjects.keys)
        for ((id, project) in waveProjects) {
            assertFalse("$id is met at the start", project.isMet(project.start))
            val all = project.everything()
            val good = all.filter(project::isMet)
            // Where a specification names its own wavelengths, the colour of the light changes nothing, so it doesn't count.
            val colourMatters = project.requirements.any { it is WaveRequirement.Brightness }
            fun kinds(setups: List<WaveSetup>) = setups.distinctBy { listOf(it.count, it.width, it.spacing, if (colourMatters) it.wavelength else null) }.size
            assertTrue("$id: ${kinds(good)} of ${kinds(all)}", kinds(good) >= 3 && kinds(good) <= kinds(all) / 10)
            assertTrue(id, good.all(project::accepts))
        }
    }

    @Test fun `wave projects teach what their text says`() {
        fun setup(nm: Double, count: Int, width: Double, spacing: Double) = WaveSetup(Wavelength.ofNanometres(nm), count, width * 1e-6, spacing * 1e-6)
        val cancel = waveProjects.getValue("cancel-a-line")
        for (width in listOf(2.0, 2.5, 3.0)) {
            val half = setup(600.0, 2, width, 2 * width)
            assertTrue("half as wide as their distance", cancel.isMet(half) && cancel.measure(half)[2]!! < 1e-12)
        }
        val apart = waveProjects.getValue("tell-colours-apart")
        assertFalse("two slits are never sharp enough", apart.everything().any { it.count == 2 && apart.isMet(it) })
        assertFalse("nor is one", apart.isMet(setup(600.0, 1, 1.0, 4.0)))
    }

    @Test fun `a saved wave design must still fit its project`() {
        val project = waveProjects.getValue("protect-the-sensor")
        assertTrue(project.accepts(WaveControl.Spacing.choices(project.start).last()))
        assertFalse("the colour is fixed", project.accepts(WaveControl.Colour.choices(project.start).last()))
        assertFalse("the width is fixed", project.accepts(WaveControl.Width.choices(project.start).last()))
    }

    @Test fun `new ray projects rule out the careless design`() {
        val rooms = projects.getValue("two-rooms")
        fun splitter(m: Material) = rooms.report(designs.getValue(rooms.id).map { if (it is GlassBlock) it.withMaterial(m) else it })
        assertTrue(splitter(Material.Glass)[1] < 0.1e-3)
        assertFalse(rooms.isMetWith(splitter(Material.Flint)))

        val side = projects.getValue("sidestep")
        for (m in Material.entries - Material.Water) for (mm in 20..150 step 10) for (degrees in 0 until 180) {
            val block = GlassBlock("g", at(0.0, 0.0, degrees.toDouble()), m, mm / 1000.0, mm / 600.0)
            assertFalse("$m $mm $degrees", side.isMet(side.with(listOf(block))))
        }

        val pipe = projects.getValue("light-pipe")
        val zigzag = pipe.with(designs.getValue(pipe.id)).segments.count { it.hit?.kind == HitKind.TotallyReflected }
        assertTrue("$zigzag", zigzag >= 2)
        assertFalse("not straight in", (0 until 360).any { pipe.isMet(pipe.with(listOf(mirror("m", -0.25, 0.1, it.toDouble())))) })

        val green = projects.getValue("only-green")
        assertFalse("blocks as they come", green.isMet(green.with(designs.getValue(green.id).map { if (it is Obstacle) it.copy(width = 0.05, height = 0.05) else it })))
    }

    /** The gap is set with sliders a millimetre to a notch. */
    @Test fun `the gap for green has room for a finger`() {
        val project = projects.getValue("only-green")
        for (left in -2..2) for (right in -2..2) {
            val design = designs.getValue(project.id).map {
                if (it is Obstacle) (it.width + (if (it.id == "left") left else right) / 1000.0).let { size -> it.copy(width = size, height = size) } else it
            }
            assertTrue("$left $right: ${project.report(design)}", project.isMet(project.with(design)))
        }
    }
}

private const val GREEN_LEFT = 0.047
private const val GREEN_RIGHT = 0.042
