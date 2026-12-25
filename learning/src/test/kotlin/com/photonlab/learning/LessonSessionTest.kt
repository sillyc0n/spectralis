package com.photonlab.learning

import com.photonlab.optics.Angles
import com.photonlab.optics.Vec2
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

    @Test fun `a prediction is made in the dark and can't be steered once lit`() {
        assertNull(prediction.light)
        val missed = prediction.aim(100.0).switchLightOn()
        assertEquals(Phase.Missed, missed.phase)
        assertNotNull(missed.light)
        assertEquals(missed, missed.aim(135.0))
        val again = missed.tryAgain()
        assertNull(again.light)
        assertTrue(again.hintShown)
        assertEquals(100.0, Angles.toDegrees(again.bench["mirror"]!!.pose.rotation), 1e-9)
        val solved = again.aim(135.0).switchLightOn()
        assertTrue(solved.canContinue)
        assertFalse("it took two tries", solved.evidence!!.firstTry)
        assertTrue(prediction.aim(135.0).switchLightOn().evidence!!.firstTry)
    }

    @Test fun `a wrong choice shows the hint and is remembered`() {
        val start = LessonSession.start(catalog["straight-lines"]!!)
        val ask = start.move("block", Vec2(0.0, 0.2)).next()!!
        val wrong = ask.choose(0)
        assertEquals(Phase.Working, wrong.phase)
        assertTrue(wrong.hintShown)
        assertNull(wrong.evidence)
        assertEquals(wrong, wrong.choose(0))
        assertEquals(wrong, wrong.choose(7))
        assertEquals(Evidence("straight-lines", "path", Competency.Observation, false), wrong.choose(1).evidence)
        assertTrue(ask.choose(1).evidence!!.firstTry)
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
}
