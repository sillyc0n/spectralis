package com.spectralis.app.wave

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.spectralis.app.R
import com.spectralis.app.ui.LabColours
import com.spectralis.app.ui.Readout
import com.spectralis.app.ui.spectralColour
import com.spectralis.learning.WaveControl
import com.spectralis.waves.WaveSetup
import kotlin.math.roundToInt

/** The measured result and a button that holds the waves still. */
@Composable
fun WaveReadout(setup: WaveSetup, lightOn: Boolean, running: Boolean, onRunning: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(describe(setup, lightOn), Modifier.weight(1f), color = LabColours.Quiet)
        if (lightOn) TextButton({ onRunning(!running) }) { Text(stringResource(if (running) R.string.pause else R.string.run)) }
    }

@Composable
fun WaveControls(setup: WaveSetup, controls: List<WaveControl>, onChange: (WaveSetup) -> Unit) = Column {
    for (control in controls) if (control == WaveControl.Slits) SlitCount(setup, onChange) else Notches(control, setup, onChange)
}

/** The buttons go below their label where both don't fit on one line. */
@Composable
private fun SlitCount(setup: WaveSetup, onChange: (WaveSetup) -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.Center, Alignment.CenterVertically) {
        Text(stringResource(R.string.slits), color = LabColours.Quiet)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (choice in WaveControl.Slits.choices(setup)) {
                FilterChip(choice.count == setup.count, { onChange(choice) }, { Text(choice.count.toString(), style = Readout) })
            }
        }
    }

/** A slider with one notch for each choice. */
@Composable
private fun Notches(control: WaveControl, setup: WaveSetup, onChange: (WaveSetup) -> Unit) {
    val choices = control.choices(setup)
    if (choices.size < 2) return
    val at = control.current(setup, choices)
    val name = stringResource(
        when (control) {
            WaveControl.Colour -> R.string.colour
            WaveControl.Slits -> R.string.slits
            WaveControl.Width -> R.string.slit_width
            WaveControl.Spacing -> R.string.slit_spacing
        },
    )
    val shown = when (control) {
        WaveControl.Colour -> stringResource(R.string.nanometres, setup.wavelength.nanometres)
        WaveControl.Slits -> setup.count.toString()
        WaveControl.Width -> stringResource(R.string.micrometres, setup.width * 1e6)
        WaveControl.Spacing -> stringResource(R.string.micrometres, setup.spacing * 1e6)
    }
    val colour = if (control == WaveControl.Colour) spectralColour(setup.wavelength) else LabColours.Text
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(92.dp), color = LabColours.Quiet)
        Slider(
            at.toFloat(),
            { place -> choices[place.roundToInt().coerceIn(choices.indices)].let { if (it != setup) onChange(it) } },
            Modifier.weight(1f).semantics { contentDescription = name; stateDescription = shown },
            valueRange = 0f..choices.lastIndex.toFloat(),
            colors = SliderDefaults.colors(thumbColor = colour, activeTrackColor = colour),
        )
        Text(shown, Modifier.width(76.dp), style = Readout, textAlign = TextAlign.End)
    }
}
