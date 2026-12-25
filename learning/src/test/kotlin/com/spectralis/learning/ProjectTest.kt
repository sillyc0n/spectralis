package com.spectralis.learning

import com.spectralis.optics.Angles
import com.spectralis.optics.Bench
import com.spectralis.optics.GlassBlock
import com.spectralis.optics.HitKind
import com.spectralis.optics.Material
import com.spectralis.optics.OpticalComponent
import com.spectralis.optics.PlaneMirror
import com.spectralis.optics.Pose
import com.spectralis.optics.Prism
import com.spectralis.optics.Vec2
import com.spectralis.optics.trace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectTest {
    private val projects = LessonCatalog.load("en").projects.associateBy { it.id }

    private fun at(x: Double, y: Double, degrees: Double) = Pose(Vec2(x, y), Angles.toRadians(degrees))
    private fun mirror(id: String, x: Double, y: Double, degrees: Double) = PlaneMirror(id, at(x, y, degrees), reflectance = 0.95)

    /** One design that works for each project, using only what a finger can set: grid holes and whole degrees. */
    private val designs: Map<String, List<OpticalComponent>> = mapOf(
        "over-the-wall" to listOf(mirror("m1", -0.1, -0.15, 120.0), mirror("m2", 0.1, 0.2, 263.0)),
        "without-a-mirror" to listOf(Prism("p", at(0.0, -0.05, 0.0))),
        "watch-the-beam" to listOf(GlassBlock("g", at(0.0, 0.0, 315.0), width = 0.020, height = 0.020 * 100 / 60)),
        "two-colours" to listOf(Prism("p", at(0.0, 0.175, 55.0), Material.Flint, side = 0.100)),
    )

    private fun Project.with(parts: List<OpticalComponent>) = trace(Bench(components = scene.components + parts))
    private fun Project.report(parts: List<OpticalComponent>) = with(parts).let { l -> requirements.map { it.measure(l) } }

    @Test fun `every project has a design that meets it with the parts supplied`() {
        assertEquals(designs.keys, projects.keys)
        for ((id, design) in designs) {
            val project = projects.getValue(id)
            assertFalse("$id is met at the start", project.isMet(project.with(emptyList())))
            assertTrue("$id: ${project.report(design)}", project.isMet(project.with(design)))
            for (part in design) {
                assertEquals("on the grid", 0.0, part.pose.position.distanceTo(Bench.nearestHole(part.pose.position)), 1e-9)
            }
            val used = design.groupingBy { if (it is PlaneMirror) ProjectPart.Mirror else if (it is Prism) ProjectPart.Prism else ProjectPart.ClearBlock }.eachCount()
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

    @Test fun `limits work both ways`() {
        val monitor = Requirement.Power("r", 0.05, 0.15)
        assertEquals(listOf(false, true, true, false), listOf(0.04, 0.05, 0.15, 0.16).map(monitor::isMet))
        val dark = trace(projects.getValue("two-colours").scene)
        assertEquals(0.0, Requirement.Purity("red", 400.0, 700.0, 0.9).measure(dark), 0.0)
    }
}
