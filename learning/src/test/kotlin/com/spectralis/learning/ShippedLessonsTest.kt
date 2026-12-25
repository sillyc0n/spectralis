package com.spectralis.learning

import com.spectralis.optics.Angles
import com.spectralis.optics.Bench
import com.spectralis.optics.HitKind
import com.spectralis.optics.Lens
import com.spectralis.optics.Material
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import com.spectralis.optics.trace
import com.spectralis.waves.WaveSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.roundToInt
import kotlin.math.sin

/** Plays the lessons that ship with the app. */
class ShippedLessonsTest {
    private val catalog = LessonCatalog.load("en")

    /** Whole-degree settings of the turnable part that solve this step, as a player could reach them. */
    private fun solutions(s: LessonSession): List<Int> {
        val id = s.step.turnable.single()
        return (0 until 360).filter { s.turn(id, Angles.toRadians(it.toDouble())).switchLightOn().phase == Phase.Solved }
    }

    /** The same for the wave bench: every setting its one control offers. */
    private fun waveSolutions(s: LessonSession): List<WaveSetup> =
        s.controls.single().choices(s.waves!!).filter { s.adjust(it).switchLightOn().phase == Phase.Solved }

    /** Places on the rail, one mounting hole apart, that solve this step. */
    private fun slidesTo(s: LessonSession): List<Double> = (-12..12).map { it * Bench.HOLE_PITCH }.filter { x ->
        val moved = s.move(s.step.slides.single(), Vec2(x, 0.0)).switchLightOn()
        moved.phase == Phase.Solved && abs(moved.bench[s.step.slides.single()]!!.pose.position.x - x) < 1e-9
    }

    private fun solve(s: LessonSession): LessonSession = when (val step = s.step) {
        is Step.Read -> s
        is Step.Ask -> s.choose(step.correct)
        is Step.Do, is Step.Predict ->
            if (s.waves != null) waveSolutions(s).let { s.adjust(it[it.size / 2]).switchLightOn() }
            else if (step.slides.isNotEmpty()) slidesTo(s).let { s.move(step.slides.single(), Vec2(it[it.size / 2], 0.0)).switchLightOn() }
            else if (step.turnable.isEmpty()) s.move(step.movable.single(), Vec2(0.0, 0.15))
            else s.turn(step.turnable.single(), Angles.toRadians(solutions(s).let { it[it.size / 2] }.toDouble())).switchLightOn()
    }

    @Test fun `every lesson can be finished and nothing is solved at the start`() {
        assertEquals(20, catalog.lessons.size)
        for (lesson in catalog.lessons) {
            var s = LessonSession.start(lesson)
            while (true) {
                val where = "${lesson.id}.${s.step.id}"
                if (s.step !is Step.Read) assertFalse(where, s.canContinue)
                val step = s.step
                if (step is Step.Do) assertFalse("$where is already solved", s.waves?.let(step.objective::isMet) ?: step.objective.isMet(s.light!!))
                if (step is Step.Predict) assertEquals(where, Phase.Missed, s.switchLightOn().phase)
                val solved = solve(s)
                assertTrue("$where can't be solved", solved.canContinue)
                assertEquals(where, step.shows != null, solved.evidence != null)
                s = solved.next() ?: break
            }
            assertTrue(s.isLastStep)
        }
    }

    @Test fun `turning steps are precise enough to teach but wide enough to hit`() {
        for (lesson in catalog.lessons) {
            var s: LessonSession? = LessonSession.start(lesson)
            while (s != null) {
                val step = s.step
                if ((step is Step.Do || step is Step.Predict) && step.turnable.isNotEmpty()) {
                    val found = solutions(s)
                    assertTrue("${lesson.id}.${step.id}: $found", found.size in 1..8)
                }
                s = solve(s).next()
            }
        }
    }

    /** The lesson says "half the angle between the rays", so exactly that must work. */
    @Test fun `predictions are solved by the arithmetic the text teaches`() {
        var s = LessonSession.start(catalog["predict"]!!)
        for ((apart, sign) in listOf(90 to -1, 50 to -1, 120 to 1)) {
            assertEquals(180.0, Angles.toDegrees(s.bench["mirror"]!!.pose.rotation), 1e-6)
            val solved = s.turn("mirror", Angles.toRadians(180.0 + sign * apart / 2.0)).switchLightOn()
            assertEquals("$apart", Phase.Solved, solved.phase)
            val hit = solved.light!!.segments.first().hit!!
            assertEquals(apart / 2.0, Angles.toDegrees(hit.incidenceAngle), 1e-6)
            assertEquals(HitKind.Detected, solved.light!!.segments.last().hit?.kind)
            s = solved.next() ?: return
        }
    }

    /** Steps to [id], solving everything before it. */
    private fun reach(lesson: String, id: String): LessonSession {
        var s = LessonSession.start(catalog[lesson]!!)
        while (s.step.id != id) s = solve(s).next()!!
        return s
    }

    private fun LessonSession.hits(component: String) = light!!.segments.mapNotNull { it.hit }.filter { it.componentId == component }

    /** The lesson text quotes these numbers, so they must be what the bench shows. */
    @Test fun `numbers in the refraction lessons are what the engine finds`() {
        for ((step, inside) in listOf("glass" to 28, "diamond" to 17)) {
            val hit = solve(reach("how-much", step)).hits("block").first()
            assertEquals(45.0, Angles.toDegrees(hit.incidenceAngle), 0.5)
            assertEquals(step, inside, Angles.toDegrees(hit.refractionAngle!!).roundToInt())
        }
        val yellow = Wavelength.ofNanometres(589.0)
        fun degrees(sine: Double) = Angles.toDegrees(asin(sine))
        val water = Material.Water.refractiveIndex(yellow)
        val glass = Material.Glass.refractiveIndex(yellow)
        assertEquals(32, degrees(sin(Angles.toRadians(45.0)) / water).roundToInt())
        assertEquals(49, degrees(1 / water).roundToInt())
        assertEquals(41, degrees(1 / glass).roundToInt())
        assertEquals(198_000.0, Material.Glass.speedOfLight(yellow) / 1000, 500.0)
        assertEquals("2.42 1.52 1.33", listOf(Material.Diamond, Material.Glass, Material.Water)
            .joinToString(" ") { "%.2f".format(java.util.Locale.ROOT, it.refractiveIndex(yellow)) })
    }

    @Test fun `indices quoted in the colour lessons are right`() {
        fun quoted(m: Material) = listOf(400.0, 700.0).map { "%.2f".format(java.util.Locale.ROOT, m.refractiveIndex(Wavelength.ofNanometres(it))) }
        assertEquals(listOf("1.85", "1.77"), quoted(Material.Flint))
        assertEquals(listOf("1.53", "1.51"), quoted(Material.Glass))
    }

    @Test fun `the prism reflects everything in glass and loses most of it in water`() {
        val glass = solve(reach("glass-mirror", "corner"))
        assertTrue(glass.hits("prism").any { it.kind == HitKind.TotallyReflected })
        val water = reach("glass-mirror", "see")
        val long = water.light!!.segments[1]
        assertEquals(45.0, Angles.toDegrees(long.hit!!.incidenceAngle), 1e-6)
        assertEquals(HitKind.Refracted, long.hit!!.kind)
        val received = water.light!!.received["receiver"]!!
        assertTrue("$received", received > 0.0 && received < 0.2e-3)
    }

    /**
     * What a finger can do: every target must be at least 2° wide, unless the lesson asks for an exact angle
     * that the bench displays.
     */
    @Test fun `targets are wide enough to hit by hand`() {
        val narrow = mutableListOf<String>()
        for (lesson in catalog.lessons + catalog.review(catalog.questions)) for (step in lesson.steps) {
            val objective = (step as? Step.Do)?.objective ?: (step as? Step.Predict)?.objective ?: continue
            if (step.controls.isNotEmpty()) continue
            if (objective is Objective.Incidence || step.turnable.isEmpty()) continue
            val scene = step.scene ?: lesson.steps.takeWhile { it != step }.last { it.scene != null }.scene!!
            val id = step.turnable.single()
            val part = scene[id]!!
            val met = (0 until 3600).filter {
                objective.isMet(trace(scene.replacing(part.withPose(part.pose.turnedTo(Angles.toRadians(it / 10.0))))))
            }
            val widest = met.fold(0 to listOf<Int>()) { (best, run), i ->
                val next = if (run.lastOrNull() == i - 1) run + i else listOf(i)
                maxOf(best, next.size) to next
            }.first / 10.0
            println("TARGET ${lesson.id}.${step.id} $widest°")
            if (widest < 2.0) narrow += "${lesson.id}.${step.id} $widest°"
        }
        assertEquals(emptyList<String>(), narrow)
    }

    /** A slider with one right notch would be a test of the finger, and one with many would teach nothing. */
    @Test fun `wave targets are at least three notches wide`() {
        for (lesson in catalog.lessons) {
            var s: LessonSession? = LessonSession.start(lesson)
            while (s != null) {
                val control = s.controls.singleOrNull()
                if (control != null) {
                    val all = control.choices(s.waves!!)
                    val right = waveSolutions(s).map(all::indexOf)
                    val where = "${lesson.id}.${s.step.id}: $right of ${all.size}"
                    if (control != WaveControl.Slits) {
                        assertTrue(where, right.size >= 3 && right.last() - right.first() == right.size - 1)
                        assertTrue(where, right.size <= all.size / 2)
                    }
                }
                s = solve(s).next()
            }
        }
    }

    @Test fun `numbers in the wave lessons are what the engine finds`() {
        fun setup(nm: Double, count: Int, width: Double, spacing: Double) = WaveSetup(Wavelength.ofNanometres(nm), count, width * 1e-6, spacing * 1e-6)
        assertEquals(113.0, setup(450.0, 2, 1.0, 4.0).lineSpacing!! * 1000, 1.0)
        assertEquals(150.0, setup(600.0, 2, 1.0, 4.0).lineSpacing!! * 1000, 3.0)
        assertEquals(240.0, setup(600.0, 1, 5.0, 6.0).bandWidth!! * 1000, 3.0)
        assertEquals(200.0, setup(500.0, 1, 5.0, 6.0).bandWidth!! * 1000, 3.0)
        assertEquals(200.0, setup(600.0, 5, 1.0, 3.0).lineSpacing!! * 1000, 5.0)
        assertEquals(100.0, setup(500.0, 2, 1.0, 5.0).lineSpacing!! * 1000, 1.0)
        assertEquals(50.0, setup(500.0, 2, 1.0, 10.0).lineSpacing!! * 1000, 1.0)
        // "One slit lights the whole screen" and "there was light there".
        assertNotNull(setup(600.0, 2, 1.0, 4.0).lineHalfWidth)
        assertTrue(setup(600.0, 1, 1.0, 4.0).let { one -> (0..500).all { one.brightness(it / 1000.0) > 0.05 } })
        assertTrue(setup(600.0, 1, 1.0, 4.0).brightness(setup(600.0, 2, 1.0, 4.0).lineHalfWidth!!) > 0.5)
    }

    @Test fun `sliding targets are two to four holes wide and in one place`() {
        for (lesson in catalog.lessons) {
            var s: LessonSession? = LessonSession.start(lesson)
            while (s != null) {
                if (s.step.slides.isNotEmpty()) {
                    val found = slidesTo(s)
                    assertTrue("${lesson.id}.${s.step.id}: $found", found.size in 2..4 && found.last() - found.first() < found.size * Bench.HOLE_PITCH)
                }
                s = solve(s).next()
            }
        }
    }

    @Test fun `a part on a rail stays on it and doesn't pass its neighbours`() {
        val start = LessonSession.start(catalog["gather-light"]!!)
        fun to(x: Double) = start.move("receiver", Vec2(x, 0.2)).bench["receiver"]!!.pose.position
        assertEquals(Vec2(0.1, 0.0), to(0.1))
        assertEquals(-0.075, to(-0.3).x, 1e-9)
        assertEquals(0.3, to(0.5).x, 1e-9)
    }

    @Test fun `numbers in the lens lessons are what the engine finds`() {
        val yellow = Wavelength.ofNanometres(589.0)
        fun focus(lesson: String, step: String) = (reach(lesson, step).bench["lens"] as Lens).focus(yellow) * 100
        assertEquals(15.0, focus("gather-light", "name"), 0.6)
        assertEquals(11.0, focus("focal-length", "rounder"), 0.4)
        assertEquals(20.0, focus("focal-length", "place"), 0.5)
        assertEquals(10.0, focus("focal-length", "dense"), 0.7)
        assertEquals("the shape of the first lens", (reach("gather-light", "meet").bench["lens"] as Lens).radius, (reach("focal-length", "dense").bench["lens"] as Lens).radius, 0.0)

        /** How far from the lens the strong rays of [source] come closest together, in centimetres. */
        fun image(bench: Bench, source: String): Vec2 {
            val lens = bench["lens"]!!.pose.position.x
            val rays = trace(bench).segments.filter { it.sourceId == source && it.hit == null && it.direction.x > 0.5 && it.power > 5e-5 }
            fun heights(x: Double) = rays.map { it.start.y + (x - it.start.x) * it.direction.y / it.direction.x }
            val best = (10..500).map { lens + it / 1000.0 }.minBy { x -> heights(x).let { it.max() - it.min() } }
            return Vec2((best - lens) * 100, heights(best).average())
        }
        val near = reach("images", "closer").bench
        assertEquals(35.0, image(near, "lamp").x, 1.5)
        val question = catalog.questions.first { it.step.id == "further" }.step.scene!!
        assertEquals(17.0, image(question, "lamp").x, 1.5)
        val two = reach("images", "upside").bench
        assertEquals(20.0, image(two, "top").x, 1.5)
        assertTrue("upside down", image(two, "top").y < -0.02 && image(two, "bottom").y > 0.02)
        val flatter = catalog.questions.first { it.step.id == "flatter" }.step.scene!!["lens"] as Lens
        assertEquals(20.0, flatter.focus(yellow) * 100, 0.5)
        val higher = catalog.questions.first { it.step.id == "higher" }.step.scene!!
        assertEquals("the same focus", 0.0, image(higher, "rays").y, 0.002)
    }

    @Test fun `each competency is assessed`() {
        val counts = catalog.lessons.flatMap { it.steps }.mapNotNull { it.shows }.groupingBy { it }.eachCount()
        for (c in Competency.entries) assertTrue("$c: $counts", (counts[c] ?: 0) >= 2)
    }

    @Test fun `there is no text that nothing uses`() {
        val text = LessonCatalog::class.java.getResource("/lessons/text/en.json")!!.readText()
        val steps = catalog.questions.map { "review.${it.step.id}" } + "review" + catalog.projects.map { "project.${it.id}" } + catalog.lessons.flatMap { l -> l.steps.map { "${l.id}.${it.id}" } }
        val keys = Regex("\"([^\"]+)\":").findAll(text).map { it.groupValues[1] }.toList()
        for (key in keys) {
            val owner = key.substringBeforeLast('.').removeSuffix(".option").removeSuffix(".wrong").removeSuffix(".need").let { if (it.startsWith("project.")) it.removeSuffix(".hint") else it }
            if (owner == "chapter") continue
            assertTrue(key, owner in steps || catalog[owner] != null)
        }
        assertTrue(abs(keys.size) > 50)
    }

    @Test fun `an unknown language falls back to English`() =
        assertEquals("Straight lines", LessonCatalog.load("xx").run { title(lessons[0]) })

    @Test fun `the last step has no next`() {
        var s = LessonSession.start(catalog["straight-lines"]!!)
        assertNull("unsolved", s.next())
        while (!s.isLastStep) s = solve(s).next()!!
        assertNull(solve(s).next())
    }
}
