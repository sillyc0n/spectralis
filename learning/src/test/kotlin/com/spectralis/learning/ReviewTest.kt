package com.spectralis.learning

import com.spectralis.optics.Angles
import com.spectralis.optics.HitKind
import com.spectralis.optics.Material
import com.spectralis.optics.TraceResult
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

class ReviewTest {
    private val catalog = LessonCatalog.load("en")
    private val questions = catalog.questions
    private val day = 24 * 60 * 60 * 1000L
    private val finished = mapOf("measure" to 0L)
    private val own = questions.filter { it.lessonId == "measure" }

    @Test fun `questions come a day after their lesson and not before`() {
        assertEquals(emptyList<ReviewQuestion>(), ReviewSchedule.due(questions, finished, emptyMap(), day - 1))
        assertEquals(own, ReviewSchedule.due(questions, finished, emptyMap(), day))
        assertEquals(emptyList<ReviewQuestion>(), ReviewSchedule.due(questions, emptyMap(), emptyMap(), 99 * day))
    }

    @Test fun `waits grow while answers are right and start over after a wrong one`() {
        var memory: Memory? = null
        var now = 0L
        val waits = List(6) {
            memory = ReviewSchedule.after(memory, true, now)
            ((memory!!.dueAtMillis - now) / day).also { now = memory!!.dueAtMillis }
        }
        assertEquals(listOf(3L, 7L, 21L, 60L, 60L, 60L), waits)
        assertEquals(Memory(0, now + day), ReviewSchedule.after(memory, false, now))
    }

    @Test fun `the longest overdue question comes first`() {
        val (a, b) = own
        val memories = mapOf(a.step.id to Memory(1, 5 * day), b.step.id to Memory(1, 4 * day))
        assertEquals(listOf(b, a), ReviewSchedule.due(questions, finished, memories, 9 * day))
        assertEquals(listOf(b), ReviewSchedule.due(questions, finished, memories, 4 * day))
    }

    @Test fun `mastery needs every question twice and can be lost`() {
        val twice = own.associate { it.step.id to Memory(2, 0) }
        assertTrue(ReviewSchedule.isMastered("measure", questions, twice))
        assertFalse(ReviewSchedule.isMastered("measure", questions, twice - own[0].step.id))
        assertFalse(ReviewSchedule.isMastered("measure", questions, twice + (own[0].step.id to Memory(0, 0))))
        assertFalse(ReviewSchedule.isMastered("no-such-lesson", questions, twice))
    }

    @Test fun `every lesson has two questions and each can be answered`() {
        for (lesson in catalog.lessons) assertEquals(lesson.id, 2, questions.count { it.lessonId == lesson.id })
        for (q in questions) {
            val start = LessonSession.start(catalog.review(listOf(q)))
            assertFalse(start.canContinue)
            val solved = when (val step = q.step) {
                is Step.Ask -> start.choose(step.correct)
                is Step.Predict -> {
                    val id = step.turnable.single()
                    assertEquals("${step.id} is solved at the start", Phase.Missed, start.switchLightOn().phase)
                    val found = (0 until 360).filter { start.turn(id, Angles.toRadians(it.toDouble())).switchLightOn().canContinue }
                    assertTrue("${step.id}: $found", found.size in 1..8)
                    start.turn(id, Angles.toRadians(found[found.size / 2].toDouble())).switchLightOn()
                }
                else -> throw AssertionError("${q.step.id} assesses nothing")
            }
            assertTrue(q.step.id, solved.canContinue)
            assertTrue(solved.evidence!!.firstTry)
            assertTrue("the answer is shown", solved.lightOn)
        }
    }

    private fun light(id: String): TraceResult = trace(questions.first { it.step.id == id }.step.scene!!)
    private fun degrees(radians: Double) = Angles.toDegrees(radians)

    /** The light that comes on after an answer must agree with the answer. */
    @Test fun `answers agree with what the engine shows`() {
        assertEquals(1e-3, light("gap").received["receiver"]!!, 1e-12)
        light("facing").segments.last().let { assertEquals(-1.0, it.direction.x, 1e-9) }
        assertEquals(70.0, degrees(light("from-surface").segments[0].hit!!.incidenceAngle), 1e-6)
        light("twenty-five").segments[0].hit!!.let {
            assertEquals(25.0, degrees(it.incidenceAngle), 1e-6)
            assertEquals(25.0, degrees(it.reflectionAngle!!), 1e-6)
        }
        assertEquals(50.0, degrees(light("hundred-apart").segments[0].hit!!.incidenceAngle), 1e-6)
        light("leaving").segments[1].hit!!.let { assertTrue(it.refractionAngle!! > it.incidenceAngle) }
        light("flint-angle").segments[0].hit!!.let {
            assertEquals(45.0, degrees(it.incidenceAngle), 1e-6)
            assertEquals(23.0, degrees(it.refractionAngle!!), 0.5)
        }
        light("in-diamond").segments[0].hit!!.let {
            assertEquals(35.0, degrees(it.incidenceAngle), 1e-6)
            assertEquals(HitKind.TotallyReflected, it.kind)
        }
        assertEquals(HitKind.TotallyReflected, light("acrylic-prism").segments[1].hit!!.kind)
        val yellow = Wavelength.ofNanometres(589.0)
        assertEquals(24.0, degrees(asin(1 / Material.Diamond.refractiveIndex(yellow))), 0.5)
        assertEquals(42.0, degrees(asin(1 / Material.Acrylic.refractiveIndex(yellow))), 0.5)

        val straight = light("flat-block").segments
        assertTrue("nothing separates", straight.all { abs(it.direction.y) < 1e-12 })
        assertEquals(1, light("red-laser").segments.map { it.wavelength }.toSet().size)
        fun quoted(m: Material) = listOf(400.0, 700.0).map { "%.2f".format(java.util.Locale.ROOT, m.refractiveIndex(Wavelength.ofNanometres(it))) }
        assertEquals(listOf("1.34", "1.33"), quoted(Material.Water))
        fun width(t: TraceResult) = t.segments.filter { it.hit == null && it.direction.y < -0.3 && it.power > 2e-5 }.map { it.direction.angle }
            .let { it.max() - it.min() }
        assertTrue(width(light("water-prism")) in 1e-4..0.02)
    }

    /** The strongest hints name a setting, so that setting has to work. */
    @Test fun `settings given in hints solve their steps`() {
        fun check(lesson: Lesson, id: String, degrees: Double) {
            val step = lesson.steps.first { it.id == id }
            val scene = step.scene ?: lesson.steps.takeWhile { it.id != id }.last { it.scene != null }.scene!!
            val alone = lesson.copy(steps = listOf(if (step is Step.Do) step.copy(scene = scene) else step))
            val solved = LessonSession.start(alone).turn(step.turnable.single(), Angles.toRadians(degrees)).switchLightOn()
            assertTrue("${lesson.id}.$id at $degrees°", solved.canContinue)
        }
        val review = catalog.review(questions)
        for ((id, at) in listOf("aim-again" to 65.0, "seventy" to 145.0, "hundred" to 230.0, "downwards" to 225.0)) check(review, id, at)
        for ((where, at) in listOf(
            "straight-lines.aim" to 40.0, "the-normal.back" to 180.0, "measure.thirty" to 150.0, "measure.fifty-five" to 125.0,
            "predict.ninety" to 135.0, "predict.fifty" to 155.0, "predict.one-twenty" to 240.0, "into-glass.straight" to 0.0,
            "how-much.glass" to 45.0, "how-much.diamond" to 45.0, "trapped-light.critical" to 41.0, "glass-mirror.corner" to 135.0,
            "pick-a-colour.green" to 46.0,
        )) check(catalog[where.substringBefore('.')]!!, where.substringAfter('.'), at)
    }

    @Test fun `wave settings given in hints solve their steps`() {
        fun check(where: String, control: WaveControl, setting: (WaveSetup) -> Boolean) {
            var s = LessonSession.start(catalog[where.substringBefore('.')]!!)
            while (s.step.id != where.substringAfter('.')) {
                val step = s.step
                s = (if (step is Step.Ask) s.choose(step.correct) else s.controls.firstOrNull()?.choices(s.waves!!)
                    ?.map { s.adjust(it).switchLightOn() }?.first { it.canContinue } ?: s).next()!!
            }
            val choice = control.choices(s.waves!!).first(setting)
            assertTrue(where, s.adjust(choice).switchLightOn().canContinue)
        }
        fun um(value: Double, wanted: Double) = abs(value - wanted * 1e-6) < 1e-9
        check("two-slits.second", WaveControl.Slits) { it.count == 2 }
        check("line-spacing.colour", WaveControl.Colour) { it.wavelength.nanometres > 645 }
        check("line-spacing.closer", WaveControl.Spacing) { um(it.spacing, 2.5) }
        check("line-spacing.set", WaveControl.Spacing) { um(it.spacing, 4.0) }
        check("one-slit.narrow", WaveControl.Width) { um(it.width, 2.0) }
        check("one-slit.set", WaveControl.Width) { um(it.width, 5.0) }
        check("many-slits.sharper", WaveControl.Slits) { it.count == 4 }
        check("many-slits.set", WaveControl.Colour) { it.wavelength.nanometres > 599 }
    }

    @Test fun `a dark question lights up once answered`() {
        val start = LessonSession.start(catalog.review(listOf(questions.first { it.step.id == "gap" })))
        assertNull(start.light)
        assertNull("a wrong answer gives nothing away", start.choose(1).light)
        assertNotNull(start.choose(0).light)
    }
}
