package com.spectralis.app.lesson

import androidx.lifecycle.ViewModel
import com.spectralis.app.lab.BenchActions
import com.spectralis.app.lab.LabState
import com.spectralis.app.lab.Viewport
import com.spectralis.app.lab.turnedByTenths
import com.spectralis.app.lab.wholeDegrees
import com.spectralis.learning.Evidence
import com.spectralis.learning.Lesson
import com.spectralis.learning.LessonSession
import com.spectralis.optics.Bench
import com.spectralis.optics.Vec2
import com.spectralis.waves.WaveSetup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LessonState(val session: LessonSession, val viewport: Viewport = Viewport()) {
    /** The part being turned; it carries the ring. */
    /** The part on a rail, if there is one to slide. */
    val sliding: String? get() = session.step.slides.firstOrNull(session::canMove)
    val turning: String? get() = session.step.turnable.firstOrNull(session::canTurn)

    fun asBenchState() = LabState(session.bench, turning, viewport, session.lightOn, session.step.overlay)
}

/** Connects a [LessonSession], which holds all the rules, to the screen and to saved progress. */
class LessonViewModel(
    lesson: Lesson,
    private val saveScope: CoroutineScope,
    /** Called once for each step that shows something about the player. */
    private val onEvidence: suspend (Evidence) -> Unit,
    private val onFinished: suspend () -> Unit = {},
) : ViewModel(), BenchActions {
    private val _state = MutableStateFlow(LessonState(LessonSession.start(lesson)))
    val state: StateFlow<LessonState> = _state.asStateFlow()

    private fun act(action: (LessonSession) -> LessonSession) {
        val before = _state.value.session
        val after = action(before)
        _state.value = _state.value.copy(session = after)
        val evidence = after.evidence
        if (evidence != null && before.evidence == null) saveScope.launch {
            onEvidence(evidence)
        }
    }

    override fun canMove(id: String) = _state.value.session.canMove(id)
    override fun select(id: String?) = Unit
    override fun look(viewport: Viewport) { _state.value = _state.value.copy(viewport = viewport) }
    override fun move(id: String, to: Vec2) = act { it.move(id, Bench.nearestHole(to)) }
    override fun turnByHand(id: String, radians: Double) = act { it.turn(id, wholeDegrees(radians)) }

    fun turnBy(degrees: Double) {
        val id = _state.value.turning ?: return
        act { s -> s.bench[id]?.let { s.turn(id, turnedByTenths(it.pose.rotation, degrees)) } ?: s }
    }

    /** By one mounting hole to the left or right. */
    fun slideBy(holes: Int) {
        val id = _state.value.sliding ?: return
        act { s -> s.bench[id]?.let { s.move(id, Bench.nearestHole(it.pose.position + Vec2(holes * Bench.HOLE_PITCH, 0.0))) } ?: s }
    }

    fun adjust(to: WaveSetup) = act { it.adjust(to) }
    fun choose(option: Int) = act { it.choose(option) }
    fun switchLightOn() = act { it.switchLightOn() }
    fun showHint() = act { it.showHint() }

    /** Moves on, and returns true if the lesson is over. */
    fun next(): Boolean {
        val session = _state.value.session
        if (session.canContinue && session.isLastStep) {
            saveScope.launch { onFinished() }
            return true
        }
        act { it.next() ?: it }
        return false
    }
}
