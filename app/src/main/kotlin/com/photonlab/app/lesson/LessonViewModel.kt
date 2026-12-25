package com.photonlab.app.lesson

import androidx.lifecycle.ViewModel
import com.photonlab.app.lab.BenchActions
import com.photonlab.app.lab.LabState
import com.photonlab.app.lab.Viewport
import com.photonlab.app.lab.turnedByTenths
import com.photonlab.app.lab.wholeDegrees
import com.photonlab.learning.Lesson
import com.photonlab.learning.LessonSession
import com.photonlab.optics.Bench
import com.photonlab.optics.Vec2
import com.photonlab.storage.Answer
import com.photonlab.storage.ProgressRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LessonState(val session: LessonSession, val viewport: Viewport = Viewport()) {
    /** The part being turned; it carries the ring. */
    val turning: String? get() = session.step.turnable.firstOrNull(session::canTurn)

    fun asBenchState() = LabState(session.bench, turning, viewport, session.lightOn, session.step.overlay)
}

/** Connects a [LessonSession], which holds all the rules, to the screen and to saved progress. */
class LessonViewModel(
    lesson: Lesson,
    private val progress: ProgressRepository,
    private val saveScope: CoroutineScope,
) : ViewModel(), BenchActions {
    private val _state = MutableStateFlow(LessonState(LessonSession.start(lesson)))
    val state: StateFlow<LessonState> = _state.asStateFlow()

    private fun act(action: (LessonSession) -> LessonSession) {
        val before = _state.value.session
        val after = action(before)
        _state.value = _state.value.copy(session = after)
        val evidence = after.evidence
        if (evidence != null && before.evidence == null) saveScope.launch {
            progress.recordAnswer(Answer(evidence.lessonId, evidence.stepId, evidence.firstTry))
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

    fun choose(option: Int) = act { it.choose(option) }
    fun switchLightOn() = act { it.switchLightOn() }
    fun tryAgain() = act { it.tryAgain() }
    fun showHint() = act { it.showHint() }

    /** Moves on, and returns true if the lesson is over. */
    fun next(): Boolean {
        val session = _state.value.session
        if (session.canContinue && session.isLastStep) {
            saveScope.launch { progress.finishLesson(session.lesson.id) }
            return true
        }
        act { it.next() ?: it }
        return false
    }
}
