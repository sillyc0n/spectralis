package com.spectralis.app.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.spectralis.app.R
import kotlin.math.round
import kotlinx.coroutines.delay

/** A bench with one panel: below it on a tall screen, beside it on a wide one. */
@Composable
fun BenchLayout(bench: @Composable (Modifier) -> Unit, panel: @Composable (Modifier) -> Unit) =
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row {
                bench(Modifier.weight(1f).fillMaxHeight())
                panel(Modifier.width(300.dp).fillMaxHeight())
            }
        } else {
            // The panel gets what a square bench leaves over. It doesn't depend on the panel's content, so the
            // bench keeps still from step to step.
            val panelHeight = (maxHeight - maxWidth).coerceIn(288.dp, 400.dp)
            Column {
                bench(Modifier.weight(1f).fillMaxWidth())
                panel(Modifier.height(panelHeight).fillMaxWidth())
            }
        }
    }

/** Fine control over a part that is mainly turned by dragging. [step] is in degrees. */
@Composable
fun AngleStepper(label: String, radians: Double, showValue: Boolean, step: Double, onTurn: (Double) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = LabColours.Quiet)
        TurnButton("−", step, onTurn)
        Text(if (showValue) degrees(radians) else "", Modifier.width(if (showValue) 84.dp else 12.dp), style = Readout, textAlign = TextAlign.Center)
        TurnButton("+", step, onTurn)
    }

/** Moves a part along its rail, one mounting hole at a time. */
@Composable
fun SlideStepper(label: String, shown: String, onSlide: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = LabColours.Quiet)
            Text(shown, style = MaterialTheme.typography.bodyMedium)
        }
        for ((sign, holes, name) in listOf(Triple("←", -1, R.string.slide_left), Triple("→", 1, R.string.slide_right))) {
            val description = stringResource(name)
            OutlinedButton({ onSlide(holes) }, Modifier.padding(start = 12.dp).semantics { contentDescription = description }) {
                Text(sign, style = Readout)
            }
        }
    }

/**
 * A slider with a button at each side for the last few steps, which are hard to hit with a finger. Both move by whole
 * units. Where there is no room for all of it in one line, the buttons go around the value, above the slider.
 */
@Composable
fun FineSlider(
    name: String, shown: String, value: Float, range: ClosedFloatingPointRange<Float>, colour: Color, onChange: (Float) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    fun by(step: Int) = onChange((round(value) + step).coerceIn(range))
    val less: @Composable () -> Unit = {
        StepButton("−", stringResource(R.string.less, name), enabled = value > range.start) { by(-1) }
    }
    val more: @Composable () -> Unit = {
        StepButton("+", stringResource(R.string.more_of, name), enabled = value < range.endInclusive) { by(1) }
    }
    val slider: @Composable (Modifier) -> Unit = { modifier ->
        Slider(
            value, { onChange(round(it)) },
            modifier.semantics { contentDescription = name; stateDescription = shown },
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = colour, activeTrackColor = colour),
        )
    }
    val label: @Composable (Modifier) -> Unit = {
        Text(name, it.clearAndSetSemantics {}, style = MaterialTheme.typography.bodySmall, color = LabColours.Quiet)
    }
    if (maxWidth < 300.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                less()
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    label(Modifier)
                    Text(shown, style = Readout)
                }
                more()
            }
            slider(Modifier.fillMaxWidth())
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            less()
            slider(Modifier.weight(1f))
            more()
            Column(Modifier.width(76.dp), horizontalAlignment = Alignment.End) {
                label(Modifier)
                Text(shown, style = Readout)
            }
        }
    }
}

/** Turns by [step] degrees. */
@Composable
fun TurnButton(sign: String, step: Double, onTurn: (Double) -> Unit) {
    val amount = if (step % 1.0 == 0.0) "%.0f".format(step) else step.toString()
    StepButton(sign, stringResource(R.string.turn_by, "$sign$amount°")) { onTurn(if (sign == "+") step else -step) }
}

/** One step for a tap; held down, it goes on stepping. */
@Composable
private fun StepButton(sign: String, description: String, enabled: Boolean = true, onStep: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val held by touches.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(held, enabled) {
        if (!held || !enabled) return@LaunchedEffect
        repeated = false
        delay(HOLD_MS)
        repeated = true
        while (true) {
            step()
            delay(REPEAT_MS)
        }
    }
    OutlinedIconButton(
        // Letting go after a long press is not one more tap.
        { if (repeated) repeated = false else step() },
        Modifier.semantics { contentDescription = description },
        enabled = enabled,
        interactionSource = touches,
    ) { Text(sign, style = Readout) }
}

private const val HOLD_MS = 450L
private const val REPEAT_MS = 70L
