package com.spectralis.app.lab

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.spectralis.optics.Angles
import com.spectralis.optics.Bench
import com.spectralis.optics.LightSource
import com.spectralis.optics.TraceResult
import com.spectralis.optics.Vec2
import kotlin.math.abs
import kotlin.math.round

/** What touching a bench may do. Each mode decides what it allows. */
interface BenchActions {
    fun canMove(id: String): Boolean = true
    fun select(id: String?)
    fun look(viewport: Viewport)
    fun move(id: String, to: Vec2)
    fun turnByHand(id: String, radians: Double)
}

/** Turning by hand settles on whole degrees; the buttons reach the values between. */
fun wholeDegrees(radians: Double): Double = Angles.toRadians(round(Angles.toDegrees(radians)))

/** Lands on whole tenths of a degree, so repeated steps don't accumulate rounding error. */
fun turnedByTenths(radians: Double, degrees: Double): Double =
    Angles.toRadians(round((Angles.toDegrees(radians) + degrees) * 10) / 10)

/** The interactive bench: draws [state] and turns touches into calls on [actions]. */
@Composable
fun BenchView(
    state: LabState,
    bench: Bench,
    light: TraceResult?,
    actions: BenchActions,
    modifier: Modifier = Modifier,
) {
    val latest by rememberUpdatedState(state)
    val text = rememberTextMeasurer()
    var moving by remember { mutableStateOf(false) }
    val lightLevel = fadeIn(light != null, 350)
    val ringLevel = fadeIn(state.selectedId, 160)
    val beams = remember(light) { light?.let { Beams(it, bench.components.filterIsInstance<LightSource>().filter { lamp -> lamp.rays.size > 1 }.associate { lamp -> lamp.id to lamp.rays.size }) } }
    val renderer = remember(text) { CanvasBenchRenderer(text) }
    Canvas(modifier.clipToBounds().pointerInput(actions) { benchGestures({ latest }, actions) { moving = it } }) {
        val frame = BenchFrame(
            bench, state.selected, Projection(state.viewport, size, bench), light, beams, state.overlay, moving,
            lightLevel.value, ringLevel.value,
        )
        with(renderer) { draw(frame) }
    }
}

/** Runs from 0 to 1 each time [key] changes. */
@Composable
private fun fadeIn(key: Any?, millis: Int): Animatable<Float, AnimationVector1D> {
    val level = remember(key) { Animatable(0f) }
    LaunchedEffect(level) { level.animateTo(1f, tween(millis)) }
    return level
}

/** What a one-finger drag does, fixed when the finger goes down. */
private sealed interface Grab {
    class Part(val id: String, val offset: Vec2) : Grab
    class Ring(val id: String, val angleOffset: Double) : Grab
    data object View : Grab
}

private suspend fun PointerInputScope.benchGestures(state: () -> LabState, actions: BenchActions, onMoving: (Boolean) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    val grab = grabAt(down.position, state(), size.toSize(), density) ?: return@awaitEachGesture
    var dragging = false
    var twoFingers = false

    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        if (pressed.size != 1) onMoving(false)
        if (pressed.isEmpty()) break
        val s = state()
        val projection = Projection(s.viewport, size.toSize(), s.bench ?: break)

        if (pressed.size > 1) {
            // Once two fingers have been down, this gesture only ever moves the view.
            twoFingers = true
            val focus = event.calculateCentroid(useCurrent = false)
            if (focus != Offset.Unspecified) {
                actions.look(projection.transformed(focus, event.calculatePan(), event.calculateZoom()))
            }
        } else if (!twoFingers) {
            val finger = pressed.first()
            if (!dragging && (finger.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                dragging = true
                if (grab is Grab.Part && actions.canMove(grab.id)) {
                    actions.select(grab.id)
                    onMoving(true)
                }
            }
            if (dragging) {
                val at = projection.toBench(finger.position)
                when (grab) {
                    is Grab.Part -> if (actions.canMove(grab.id)) actions.move(grab.id, at + grab.offset)
                    is Grab.Ring -> s.bench[grab.id]?.let {
                        actions.turnByHand(grab.id, (at - it.pose.position).angle + grab.angleOffset)
                    }
                    Grab.View -> actions.look(
                        projection.transformed(finger.previousPosition, finger.position - finger.previousPosition, 1f),
                    )
                }
            }
        }
        event.changes.forEach { it.consume() }
    }

    if (!dragging && !twoFingers) {
        when (grab) {
            is Grab.Part -> actions.select(grab.id)
            is Grab.Ring -> Unit
            Grab.View -> actions.select(null)
        }
    }
}

private fun grabAt(touch: Offset, state: LabState, size: Size, density: Float): Grab? {
    val bench = state.bench ?: return null
    val projection = Projection(state.viewport, size, bench)
    val point = projection.toBench(touch)

    state.selected?.let { part ->
        val centre = projection.toScreen(part.pose.position)
        val radius = ringRadius(part, projection, density)
        val margin = RING_MARGIN.value * density
        val knob = centre + Offset(part.pose.forward.x.toFloat(), -part.pose.forward.y.toFloat()) * radius
        val onKnob = (touch - knob).getDistance() <= margin
        val onRing = abs((touch - centre).getDistance() - radius) <= margin
        // The ring can lie over a neighbour; touching that directly picks it instead.
        val direct = bench.componentAt(point, tolerance = projection.metres(DIRECT_MARGIN.value * density))
        if (onKnob || (onRing && (direct == null || direct.id == part.id))) {
            return Grab.Ring(part.id, part.pose.rotation - (point - part.pose.position).angle)
        }
    }
    val part = bench.componentAt(point, tolerance = projection.metres(PART_MARGIN.value * density)) ?: return Grab.View
    return Grab.Part(part.id, part.pose.position - point)
}

private val RING_MARGIN = 24.dp
private val DIRECT_MARGIN = 6.dp
private val PART_MARGIN = 24.dp
