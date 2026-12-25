package com.photonlab.app.lab

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.photonlab.app.BuildConfig
import com.photonlab.app.R
import com.photonlab.app.ui.LabColours
import com.photonlab.app.ui.Readout
import com.photonlab.app.ui.TopBar
import com.photonlab.app.ui.degrees
import com.photonlab.app.ui.spectralColour
import com.photonlab.learning.Overlay
import com.photonlab.optics.Bench
import com.photonlab.optics.GlassBlock
import com.photonlab.optics.LaserSource
import com.photonlab.optics.Material
import com.photonlab.optics.Obstacle
import com.photonlab.optics.OpticalComponent
import com.photonlab.optics.PlaneMirror
import com.photonlab.optics.Prism
import com.photonlab.optics.Receiver
import com.photonlab.optics.TraceResult
import com.photonlab.optics.TransparentComponent
import com.photonlab.optics.Wavelength
import com.photonlab.optics.WhiteLamp
import com.photonlab.optics.trace
import kotlin.math.round

val PartKind.label: Int
    @StringRes get() = when (this) {
        PartKind.Laser -> R.string.laser
        PartKind.Lamp -> R.string.lamp
        PartKind.Mirror -> R.string.mirror
        PartKind.Receiver -> R.string.receiver
        PartKind.Block -> R.string.block
        PartKind.ClearBlock -> R.string.clear_block
        PartKind.Prism -> R.string.prism
    }

private val Material.label: Int
    @StringRes get() = when (this) {
        Material.Water -> R.string.water
        Material.Acrylic -> R.string.acrylic
        Material.Glass -> R.string.glass
        Material.Flint -> R.string.flint
        Material.Diamond -> R.string.diamond
    }

@Composable
fun LabScreen(model: LabViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showData by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.save() }
    LabMessages(model, snackbar)

    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            // On a wide screen the controls fit in the space beside the square bench.
            val controls = if (maxWidth > maxHeight) {
                Modifier.width(((maxWidth - maxHeight) / 2).coerceIn(200.dp, 340.dp))
            } else {
                Modifier.fillMaxWidth()
            }
            state.bench?.let { bench ->
                val light = remember(bench, state.lightOn) { if (state.lightOn) trace(bench) else null }
                DescribedBench(state, bench, light, model, Modifier.fillMaxSize())
                Column(
                    controls.align(Alignment.BottomEnd).padding(12.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AddButton(model)
                    if (showData) {
                        TraceData(light, Modifier.fillMaxWidth().height(240.dp))
                    } else {
                        state.selected?.let { SelectionBar(it, model) }
                    }
                }
            }
            TopBar(R.string.laboratory, onBack) { MoreMenu(state, model, showData) { showData = it } }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp))
        }
    }
}

/** Everything that isn't needed all the time. */
@Composable
private fun MoreMenu(state: LabState, model: LabViewModel, showData: Boolean, onShowData: (Boolean) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val more = stringResource(R.string.more)
    IconButton({ open = true }, Modifier.semantics { contentDescription = more }) {
        Canvas(Modifier.size(20.dp)) {
            for (y in listOf(0.2f, 0.5f, 0.8f)) {
                drawCircle(LabColours.Text, 2.dp.toPx(), Offset(size.width / 2, size.height * y))
            }
        }
    }
    DropdownMenu(open, { open = false }) {
        @Composable
        fun item(@StringRes label: Int, action: () -> Unit) =
            DropdownMenuItem({ Text(stringResource(label)) }, { open = false; action() })
        val angles = state.overlay == Overlay.Angles
        item(if (angles) R.string.hide_angles else R.string.show_angles) { model.showAngles(!angles) }
        item(R.string.fit) { model.look(Viewport()) }
        item(if (state.lightOn) R.string.light_off else R.string.light_on) { model.switchLight(!state.lightOn) }
        item(R.string.reset) { model.reset() }
        if (BuildConfig.DEBUG) {
            item(if (showData) R.string.hide_trace_data else R.string.trace_data) { onShowData(!showData) }
        }
    }
}

@Composable
private fun LabMessages(model: LabViewModel, snackbar: SnackbarHostState) {
    val resources = LocalResources.current
    LaunchedEffect(model, resources) {
        model.events.collect { event ->
            val message = when (event) {
                is LabEvent.Removed -> resources.getString(R.string.removed, resources.getString(event.kind.label))
                is LabEvent.WasReset -> resources.getString(R.string.bench_reset)
                LabEvent.Unreadable -> resources.getString(R.string.unreadable)
            }
            val before = when (event) {
                is LabEvent.Removed -> event.before
                is LabEvent.WasReset -> event.before
                LabEvent.Unreadable -> null
            }
            val result = snackbar.showSnackbar(
                message,
                actionLabel = before?.let { resources.getString(R.string.undo) },
                duration = if (before == null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && before != null) model.restore(before)
        }
    }
}

@Composable
private fun DescribedBench(state: LabState, bench: Bench, light: TraceResult?, model: LabViewModel, modifier: Modifier) {
    val selection = state.selected?.let { stringResource(R.string.part_selected, stringResource(it.kind.label)) }
        ?: stringResource(R.string.nothing_selected)
    val description = bench.components.size.let { pluralStringResource(R.plurals.bench_description, it, it, selection) }
    val selectNext = stringResource(R.string.select_next)
    val left = stringResource(R.string.turn_left)
    val right = stringResource(R.string.turn_right)
    BenchView(
        state, bench, light, model,
        modifier.semantics {
            contentDescription = description
            customActions = buildList {
                add(CustomAccessibilityAction(selectNext) { model.selectNext(); true })
                state.selectedId?.let { id ->
                    add(CustomAccessibilityAction(left) { model.turnBy(id, 1.0); true })
                    add(CustomAccessibilityAction(right) { model.turnBy(id, -1.0); true })
                }
            }
        },
    )
}

@Composable
private fun AddButton(model: LabViewModel) = Box {
    var open by remember { mutableStateOf(false) }
    val add = stringResource(R.string.add_part)
    FloatingActionButton(
        { open = true },
        Modifier.semantics { contentDescription = add },
        containerColor = LabColours.Text,
        contentColor = LabColours.Ground,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val stroke = 2.dp.toPx()
            drawLine(LabColours.Ground, Offset(0f, center.y), Offset(size.width, center.y), stroke)
            drawLine(LabColours.Ground, Offset(center.x, 0f), Offset(center.x, size.height), stroke)
        }
    }
    DropdownMenu(open, { open = false }) {
        PartKind.entries.forEach { kind ->
            DropdownMenuItem(
                { Text(stringResource(kind.label)) },
                { open = false; model.add(kind) },
                leadingIcon = { PartIcon(kind) },
            )
        }
    }
}

/** Drawn by the same code as the bench, so a button looks like what it adds. */
@Composable
private fun PartIcon(kind: PartKind) = Canvas(Modifier.size(width = 44.dp, height = 36.dp)) {
    val part = newPart(kind, "icon")
    val tall = part.housing.vertices.let { v -> v.maxOf { it.y } - v.minOf { it.y } }.toFloat()
    val scale = minOf(440.dp.toPx(), size.height * 0.9f / tall)
    val middle = part.housing.vertices.map { it.x }.average().toFloat()
    drawPart(part, center - Offset(middle * scale, 0f), scale)
}

/** Appears only while a part is selected. Tapping empty bench puts it away. */
@Composable
private fun SelectionBar(part: OpticalComponent, model: LabViewModel) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(LabColours.Panel)
        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.part_and_angle, stringResource(part.kind.label), degrees(part.pose.rotation)),
            Modifier.weight(1f),
        )
        TextButton({ model.remove(part.id) }) { Text(stringResource(R.string.remove)) }
    }
    if (part is TransparentComponent) MaterialPicker(part, model)
    when (part) {
        is LaserSource -> {
            val nm = part.wavelength.nanometres
            PropertySlider(
                R.string.colour, stringResource(R.string.nanometres, nm), nm, 400f..700f, spectralColour(part.wavelength),
            ) { model.change(part.copy(wavelength = Wavelength.ofNanometres(it))) }
        }
        is WhiteLamp -> Unit
        is PlaneMirror -> SizeSlider(part.length, 20f..150f) { model.change(part.copy(length = it)) }
        is Receiver -> SizeSlider(part.aperture, 5f..75f) { model.change(part.copy(aperture = it)) }
        is Obstacle -> SizeSlider(part.width, 10f..150f) { model.change(part.copy(width = it, height = it)) }
        is GlassBlock -> SizeSlider(part.width, 20f..150f) {
            model.change(part.copy(width = it, height = it * part.height / part.width))
        }
        is Prism -> SizeSlider(part.side, 30f..150f) { model.change(part.copy(side = it)) }
    }
}

@Composable
private fun MaterialPicker(part: TransparentComponent, model: LabViewModel) = Column {
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        Material.entries.forEach { material ->
            FilterChip(
                part.material == material,
                { model.change(part.withMaterial(material)) },
                { Text(stringResource(material.label)) },
            )
        }
    }
    Text(
        stringResource(R.string.refractive_index, part.material.refractiveIndex(Wavelength.ofNanometres(589.0))),
        color = LabColours.Quiet,
    )
}

@Composable
private fun SizeSlider(metres: Double, rangeMm: ClosedFloatingPointRange<Float>, onChange: (Double) -> Unit) =
    PropertySlider(
        R.string.size, stringResource(R.string.millimetres, metres * 1000), metres * 1000, rangeMm, LabColours.Text,
    ) { onChange(it / 1000) }

/** Moves in whole units. */
@Composable
private fun PropertySlider(
    @StringRes label: Int,
    shown: String,
    value: Double,
    range: ClosedFloatingPointRange<Float>,
    colour: Color,
    onChange: (Double) -> Unit,
) = Row(verticalAlignment = Alignment.CenterVertically) {
    val name = stringResource(label)
    Slider(
        value.toFloat(),
        { onChange(round(it.toDouble())) },
        Modifier.weight(1f).semantics { contentDescription = name },
        valueRange = range,
        colors = SliderDefaults.colors(thumbColor = colour, activeTrackColor = colour),
    )
    Text(shown, Modifier.width(76.dp), style = Readout, textAlign = TextAlign.End)
}

/** Development only: the engine's own numbers, exactly as calculated. */
@Composable
private fun TraceData(light: TraceResult?, modifier: Modifier) = Column(
    modifier.background(LabColours.Panel).verticalScroll(rememberScrollState())
        .horizontalScroll(rememberScrollState()).padding(16.dp),
) {
    val lines = buildList {
        if (light == null) {
            add("light off")
        } else {
            add("emitted   %.6e W".format(light.emitted))
            light.received.forEach { (id, power) -> add("%-9s %.6e W".format(id, power)) }
            add("absorbed  %.6e W".format(light.absorbed))
            add("escaped   %.6e W".format(light.escaped))
            add("cut off   %.6e W".format(light.cutOff))
            // A runaway path can have thousands of pieces; the first ones are what matter.
            light.segments.take(100).forEachIndexed { i, s ->
                add("")
                add("#$i ${s.sourceId} %.0f nm %.3e W".format(s.wavelength.nanometres, s.power))
                add("  from (%.6f, %.6f)".format(s.start.x, s.start.y))
                add("  to   (%.6f, %.6f)".format(s.end.x, s.end.y))
                val hit = s.hit
                if (hit == null) {
                    add("  left the bench")
                } else {
                    add("  ${hit.kind} at ${hit.componentId}")
                    add("  in  %.9f°".format(Math.toDegrees(hit.incidenceAngle)))
                    hit.reflectionAngle?.let { add("  out %.9f°".format(Math.toDegrees(it))) }
                    hit.refractionAngle?.let { add("  through %.9f°".format(Math.toDegrees(it))) }
                }
            }
        }
    }
    Text(lines.joinToString("\n"), style = Readout.copy(fontSize = 12.sp, lineHeight = 16.sp))
}
