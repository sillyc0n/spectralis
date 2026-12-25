package com.spectralis.learning

import com.spectralis.optics.Angles
import com.spectralis.optics.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonSessionTest {
    private val catalog = LessonCatalog.load("en")
    private val prediction = LessonSession.start(catalog["predict"]!!)
    private fun LessonSession.aim(degrees: Double) = turn("mirror", Angles.toRadians(degrees))

    @Test fun `the first guess is made in the dark and then the light stays on`() {
        assertNull(prediction.light)
        val missed = prediction.aim(100.0).switchLightOn()
        assertEquals(Phase.Missed, missed.phase)
        assertNotNull(missed.light)
        assertTrue(missed.hintShown)
        val closer = missed.aim(120.0)
        assertEquals(Phase.Missed, closer.phase)
        assertNotNull("steered by sight", closer.light)
        val solved = closer.aim(135.0)
        assertTrue(solved.canContinue)
        assertFalse("it wasn't predicted", solved.evidence!!.firstTry)
        assertEquals("moving on past the target doesn't lose it", solved, solved.aim(90.0))
        assertTrue(prediction.aim(135.0).switchLightOn().evidence!!.firstTry)
    }

    @Test fun `a wrong choice is explained and remembered`() {
        val start = LessonSession.start(catalog["straight-lines"]!!)
        val ask = start.move("block", Vec2(0.0, 0.2)).next()!!
        val wrong = ask.choose(0)
        assertEquals(Phase.Working, wrong.phase)
        assertEquals(0, wrong.lastWrong)
        assertFalse(wrong.hintShown)
        assertFalse("a question has one hint", wrong.showHint().hasMoreHints)
        assertNull(wrong.evidence)
        assertEquals(wrong, wrong.choose(0))
        assertEquals(wrong, wrong.choose(7))
        assertEquals(Evidence("straight-lines", "path", Competency.Observation, false), wrong.choose(1).evidence)
        assertTrue(ask.choose(1).evidence!!.firstTry)
    }

    @Test fun `a miss brings a hint and asking brings a stronger one`() {
        val missed = prediction.switchLightOn()
        assertEquals(1, missed.hintLevel)
        assertTrue(missed.hasMoreHints)
        assertFalse(missed.showHint().hasMoreHints)
        assertEquals(0, missed.aim(135.0).next()!!.hintLevel)
    }

    @Test fun `doing something isn't evidence of understanding, and can be undone`() {
        val start = LessonSession.start(catalog["straight-lines"]!!)
        val solved = start.move("block", Vec2(0.0, 0.2))
        assertTrue(solved.canContinue)
        assertNull(solved.evidence)
        assertFalse(solved.move("block", Vec2.Zero).canContinue)
    }

    @Test fun `only what the step allows can change`() {
        val start = LessonSession.start(catalog["straight-lines"]!!)
        assertEquals(start, start.move("receiver", Vec2.Zero))
        assertEquals(start, start.turn("laser", 1.0))
        assertEquals(prediction, prediction.move("mirror", Vec2.Zero))
    }

    @Test fun `faulty files are rejected with a reason`() {
        fun load(change: (String, String) -> String?) = LessonCatalog.load("en") { path ->
            LessonCatalog::class.java.getResource("/lessons/$path")?.readText()?.let { change(path, it) }
        }
        fun fails(change: (String, String) -> String?) {
            assertThrows(InvalidLessonException::class.java) { load(change) }
        }
        fun edit(old: String, new: String) = fails { path, text ->
            if (path == "straight-lines.json") text.also { assertTrue(old in it) }.replaceFirst(old, new) else text
        }
        load { _, text -> text }
        fails { path, text -> if (path == "measure.json") null else text }
        fails { path, text -> if (path == "text/en.json") text.replace("measure.rule.hint", "nothing") else text }
        fails { path, text -> if (path == "index.json") text.replace("\"steer-the-beam\",", "") else text }
        edit("\"schemaVersion\": 1", "\"schemaVersion\": 2")
        edit("\"correct\": 1", "\"correct\": 3")
        edit("\"receiver\": \"receiver\"", "\"receiver\": \"block\"")
        edit("\"block\"\n", "\"nobody\"\n")
        edit("\"type\": \"do\"", "\"type\": \"dance\"")
    }

    @Test fun `the wave bench changes only what a step allows`() {
        val start = LessonSession.start(catalog["line-spacing"]!!)
        val now = start.waves!!
        assertNull("no rays here", start.light)
        assertEquals("the slits are fixed", start, start.adjust(WaveControl.Spacing.choices(now).last()))
        val red = WaveControl.Colour.choices(now).last()
        assertTrue(start.adjust(red).canContinue)
        assertFalse("turning back undoes it", start.adjust(red).adjust(now).canContinue)
        assertEquals("the bench goes on to the next step", red, start.adjust(red).next()!!.waves)
    }

    @Test fun `a wave prediction is made in the dark too`() {
        val step = catalog["line-spacing"]!!.steps.last()
        val start = LessonSession.start(catalog["line-spacing"]!!.copy(steps = listOf(step)))
        assertFalse(start.lightOn)
        val missed = start.switchLightOn()
        assertEquals(Phase.Missed, missed.phase)
        val right = WaveControl.Spacing.choices(start.waves!!).first { it.lineSpacing!! < 0.16 }
        assertEquals(Phase.Solved, missed.adjust(right).phase)
        assertTrue(start.adjust(right).switchLightOn().evidence!!.firstTry)
    }

    @Test fun `every choice on the wave bench is possible and keeps the rest`() {
        for (count in 1..5) {
            val now = WaveControl.Slits.choices(catalog["two-slits"]!!.steps.first().waves!!).first { it.count == count }
            for (control in WaveControl.entries) {
                val all = control.choices(now)
                val at = control.current(now, all)
                assertEquals("$control", now.lineSpacing, all[at].lineSpacing)
                assertEquals("$control", now.bandWidth, all[at].bandWidth)
            }
        }
    }
}
