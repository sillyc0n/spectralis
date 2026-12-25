package com.photonlab.app

import com.photonlab.app.experiment.SteerViewModel
import com.photonlab.optics.Angles
import com.photonlab.optics.HitKind
import com.photonlab.optics.Vec2
import com.photonlab.optics.trace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SteerViewModelTest {
    private val model = SteerViewModel()
    private fun light() = trace(model.state.value.bench!!)

    @Test fun `it starts unsolved with the beam visibly on the block`() {
        assertFalse(SteerViewModel.isSolved(light()))
        assertEquals("block", light().segments.last().hit?.componentId)
    }

    @Test fun `whole degree steps can solve it, over a small forgiving range`() {
        val solutions = (0 until 360).filter {
            model.turnByHand(SteerViewModel.MIRROR, Angles.toRadians(it.toDouble()))
            SteerViewModel.isSolved(light())
        }
        assertTrue("$solutions", solutions.size in 2..4)
        // The normal must bisect the directions back to the laser and on to the receiver.
        val toReceiver = (Vec2(-0.050, 0.200) - Vec2(0.100, -0.150)).angle
        assertTrue(solutions.any { kotlin.math.abs(it - Angles.toDegrees((Math.PI + toReceiver) / 2)) < 1 })
        assertEquals(HitKind.Detected, run {
            model.turnByHand(SteerViewModel.MIRROR, Angles.toRadians(solutions[0].toDouble()))
            light().segments.last().hit?.kind
        })
    }

    @Test fun `only the mirror's angle can change`() {
        val before = model.state.value
        model.move(SteerViewModel.MIRROR, Vec2.Zero)
        model.select(null)
        assertEquals(before, model.state.value)
    }
}
