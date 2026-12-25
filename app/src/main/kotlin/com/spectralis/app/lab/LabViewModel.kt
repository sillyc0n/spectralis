package com.spectralis.app.lab

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spectralis.learning.Overlay
import com.spectralis.optics.Angles
import com.spectralis.optics.Bench
import com.spectralis.optics.GlassBlock
import com.spectralis.optics.LaserSource
import com.spectralis.optics.Lens
import com.spectralis.optics.Obstacle
import com.spectralis.optics.OpticalComponent
import com.spectralis.optics.PlaneMirror
import com.spectralis.optics.PointLamp
import com.spectralis.optics.Pose
import com.spectralis.optics.Prism
import com.spectralis.optics.RayBox
import com.spectralis.optics.Receiver
import com.spectralis.optics.Vec2
import com.spectralis.optics.WhiteLamp
import com.spectralis.storage.ExperimentRepository
import com.spectralis.storage.LabSettings
import com.spectralis.storage.LoadedExperiment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class PartKind { Laser, Lamp, Mirror, Receiver, Block, ClearBlock, Prism, RayBox, PointLamp, Lens, DivergingLens }

val OpticalComponent.kind: PartKind
    get() = when (this) {
        is LaserSource -> PartKind.Laser
        is WhiteLamp -> PartKind.Lamp
        is PlaneMirror -> PartKind.Mirror
        is Receiver -> PartKind.Receiver
        is Obstacle -> PartKind.Block
        is GlassBlock -> PartKind.ClearBlock
        is Prism -> PartKind.Prism
        is RayBox -> PartKind.RayBox
        is PointLamp -> PartKind.PointLamp
        is Lens -> if (radius > 0) PartKind.Lens else PartKind.DivergingLens
    }

/** A part with its default properties, facing right at the bench centre. */
fun newPart(kind: PartKind, id: String): OpticalComponent {
    val pose = Pose(Vec2.Zero)
    return when (kind) {
        PartKind.Laser -> LaserSource(id, pose)
        PartKind.Lamp -> WhiteLamp(id, pose)
        PartKind.Mirror -> PlaneMirror(id, pose)
        PartKind.Receiver -> Receiver(id, pose)
        PartKind.Block -> Obstacle(id, pose)
        PartKind.ClearBlock -> GlassBlock(id, pose)
        PartKind.Prism -> Prism(id, pose)
        PartKind.RayBox -> RayBox(id, pose)
        PartKind.PointLamp -> PointLamp(id, pose)
        PartKind.Lens -> Lens(id, pose)
        PartKind.DivergingLens -> Lens(id, pose, radius = -0.150)
    }
}

/** [bench] is null until the saved layout has been read. */
data class LabState(
    val bench: Bench? = null,
    val selectedId: String? = null,
    val viewport: Viewport = Viewport(),
    val lightOn: Boolean = true,
    val overlay: Overlay = Overlay.None,
) {
    val selected: OpticalComponent? get() = selectedId?.let { bench?.get(it) }
}

sealed interface LabEvent {
    data class Removed(val kind: PartKind, val before: Bench) : LabEvent
    data class WasReset(val before: Bench) : LabEvent
    data object Unreadable : LabEvent
}

class LabViewModel(
    private val experiments: ExperimentRepository,
    settings: Flow<LabSettings>,
    private val saveScope: CoroutineScope,
    val rules: BenchRules = BenchRules.Laboratory,
) : ViewModel(), BenchActions {
    private val _state = MutableStateFlow(LabState())
    val state: StateFlow<LabState> = _state.asStateFlow()

    val settings: StateFlow<LabSettings> = settings.stateIn(viewModelScope, SharingStarted.Eagerly, LabSettings())

    private val _events = Channel<LabEvent>(Channel.BUFFERED)
    val events: Flow<LabEvent> = _events.receiveAsFlow()

    private val saving = Mutex()
    private var saved: Bench? = null

    init {
        viewModelScope.launch {
            val loaded = experiments.load(rules.experiment)
            val bench = (loaded as? LoadedExperiment.Found)?.bench?.takeIf(rules::accepts) ?: rules.start
            saved = bench
            _state.update { it.copy(bench = bench) }
            if (loaded is LoadedExperiment.Unreadable) _events.send(LabEvent.Unreadable)
            autosave()
        }
    }

    @OptIn(FlowPreview::class)
    private suspend fun autosave() = _state.debounce(AUTOSAVE_DELAY_MS).collect { save() }

    /** Saves now if anything changed. Call when the app may be about to stop. */
    fun save() {
        saveScope.launch {
            saving.withLock {
                val bench = _state.value.bench
                if (bench != null && bench != saved) {
                    experiments.save(rules.experiment, bench)
                    saved = bench
                }
            }
        }
    }

    fun switchLight(on: Boolean) = _state.update { it.copy(lightOn = on) }

    fun showAngles(on: Boolean) = _state.update { it.copy(overlay = if (on) Overlay.Angles else Overlay.None) }

    override fun canMove(id: String) = !rules.isFixed(id)

    /** Fixed equipment can't be selected, so it never gets a ring or a Remove button. */
    override fun select(id: String?) = _state.update { it.copy(selectedId = id?.takeUnless(rules::isFixed)) }

    fun selectNext() = _state.update { s ->
        val ids = s.bench?.components.orEmpty().map { it.id }.filterNot(rules::isFixed)
        s.copy(selectedId = ids.getOrNull(ids.indexOf(s.selectedId) + 1) ?: ids.firstOrNull())
    }

    override fun look(viewport: Viewport) = _state.update { it.copy(viewport = viewport) }

    override fun move(id: String, to: Vec2) = edit { bench ->
        val target = if (settings.value.snapToHoles) Bench.nearestHole(to) else to
        bench[id]?.let { bench.replacing(it.withPose(it.pose.at(bench.clamp(target)))) } ?: bench
    }

    /** Turning by hand lands on whole degrees; [turnBy] reaches the values between. */
    override fun turnByHand(id: String, radians: Double) = turn(id) { wholeDegrees(radians) }

    fun turnBy(id: String, degrees: Double) = turn(id) { turnedByTenths(it, degrees) }

    private fun turn(id: String, next: (Double) -> Double) = edit { bench ->
        bench[id]?.let { bench.replacing(it.withPose(it.pose.turnedTo(next(it.pose.rotation)))) } ?: bench
    }

    fun change(component: OpticalComponent) = edit { it.replacing(component) }

    /** Adds a part, if the rules allow another, at the free mounting hole nearest the middle of the view, and selects it. */
    fun add(kind: PartKind) = _state.update { s ->
        val bench = s.bench ?: return@update s
        val id = bench.freeId(kind.name.lowercase())
        if (rules.left(kind, bench) == 0) return@update s
        val part = rules.newPart(kind, id)
        val placed = part.withPose(part.pose.at(freeSpot(bench, part, s.viewport.centre)))
        s.copy(bench = bench.plus(placed), selectedId = id)
    }

    fun remove(id: String) {
        val before = _state.value.bench ?: return
        val part = before[id] ?: return
        _state.update { it.copy(bench = before.without(id), selectedId = null) }
        _events.trySend(LabEvent.Removed(part.kind, before))
    }

    fun reset() {
        val before = _state.value.bench ?: return
        _state.update { it.copy(bench = rules.start, selectedId = null, viewport = Viewport()) }
        _events.trySend(LabEvent.WasReset(before))
    }

    fun restore(bench: Bench) = _state.update { it.copy(bench = bench, selectedId = null) }

    private fun edit(change: (Bench) -> Bench) = _state.update { s -> s.copy(bench = s.bench?.let(change)) }

    override fun onCleared() = save()

    companion object {
        const val EXPERIMENT = "laboratory"
        private const val AUTOSAVE_DELAY_MS = 400L
        private const val CLEARANCE = 0.005

        fun startingBench() = Bench(
            components = listOf(
                LaserSource("laser-1", Pose(Vec2(-0.150, -0.100))),
                PlaneMirror("mirror-1", Pose(Vec2(0.150, -0.100), Angles.toRadians(120.0))),
                Receiver("receiver-1", Pose(Vec2(0.150, 0.200), Angles.toRadians(270.0))),
            ),
        )

        private fun freeSpot(bench: Bench, part: OpticalComponent, near: Vec2): Vec2 {
            val start = Bench.nearestHole(near)
            val reach = -24..24
            return reach.flatMap { i -> reach.map { j -> start + Vec2(i * Bench.HOLE_PITCH, j * Bench.HOLE_PITCH) } }
                .filter { bench.clamp(it) == it }
                .filter { spot ->
                    val moved = part.withPose(part.pose.at(spot))
                    bench.components.none { it.mayTouch(moved) }
                }
                .minByOrNull { it.distanceTo(start) }
                ?: bench.clamp(start)
        }

        /** Compares enclosing circles: simple, and errs on the side of leaving space. */
        private fun OpticalComponent.mayTouch(other: OpticalComponent): Boolean =
            middle().distanceTo(other.middle()) < reach() + other.reach() + CLEARANCE

        private fun OpticalComponent.localMiddle(): Vec2 =
            housing.vertices.reduce(Vec2::plus) * (1.0 / housing.vertices.size)

        private fun OpticalComponent.middle(): Vec2 = pose.toBench(localMiddle())

        private fun OpticalComponent.reach(): Double = housing.vertices.maxOf { it.distanceTo(localMiddle()) }
    }
}
