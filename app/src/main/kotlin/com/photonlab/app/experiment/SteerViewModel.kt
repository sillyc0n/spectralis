package com.photonlab.app.experiment

import androidx.lifecycle.ViewModel
import com.photonlab.app.lab.BenchActions
import com.photonlab.app.lab.LabState
import com.photonlab.app.lab.Viewport
import com.photonlab.app.lab.turnedByTenths
import com.photonlab.app.lab.wholeDegrees
import com.photonlab.optics.Angles
import com.photonlab.optics.Bench
import com.photonlab.optics.LaserSource
import com.photonlab.optics.Obstacle
import com.photonlab.optics.PlaneMirror
import com.photonlab.optics.Pose
import com.photonlab.optics.Receiver
import com.photonlab.optics.TraceResult
import com.photonlab.optics.Vec2
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The first experiment: only the mirror can be touched, and only turned.
 * Written by hand for now; the level format in Milestone 3 replaces it.
 */
class SteerViewModel : ViewModel(), BenchActions {
    private val _state = MutableStateFlow(start())
    val state: StateFlow<LabState> = _state.asStateFlow()

    override fun canMove(id: String) = false
    override fun move(id: String, to: Vec2) = Unit
    override fun select(id: String?) = Unit
    override fun look(viewport: Viewport) = _state.update { it.copy(viewport = viewport) }
    override fun turnByHand(id: String, radians: Double) = turn { wholeDegrees(radians) }

    fun turnBy(degrees: Double) = turn { turnedByTenths(it, degrees) }

    fun startAgain() = _state.update { start() }

    private fun turn(next: (Double) -> Double) = _state.update { s ->
        val bench = s.bench ?: return@update s
        val mirror = bench[MIRROR] ?: return@update s
        s.copy(bench = bench.replacing(mirror.withPose(mirror.pose.turnedTo(next(mirror.pose.rotation)))))
    }

    companion object {
        const val MIRROR = "mirror"
        const val RECEIVER = "receiver"

        /** Most of the laser's 1 mW. The rule reads the simulation; it does no optics itself. */
        private const val REQUIRED_WATTS = 0.9e-3

        fun isSolved(light: TraceResult) = (light.received[RECEIVER] ?: 0.0) >= REQUIRED_WATTS

        private fun start() = LabState(bench = bench, selectedId = MIRROR)

        /** At the start the beam lands on the block, so the player sees at once where it goes. */
        private val bench = Bench(
            components = listOf(
                LaserSource("laser", Pose(Vec2(-0.175, -0.150))),
                PlaneMirror(MIRROR, Pose(Vec2(0.100, -0.150), Angles.toRadians(120.0))),
                Obstacle("block", Pose(Vec2(0.200, 0.025))),
                Receiver(RECEIVER, Pose(Vec2(-0.050, 0.200), Angles.toRadians(293.0))),
            ),
        )
    }
}
