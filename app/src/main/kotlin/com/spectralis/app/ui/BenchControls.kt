package com.spectralis.app.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.spectralis.app.R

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
        StepButton("−", step, -step, onTurn)
        Text(if (showValue) degrees(radians) else "", Modifier.width(if (showValue) 84.dp else 12.dp), style = Readout, textAlign = TextAlign.Center)
        StepButton("+", step, step, onTurn)
    }

@Composable
private fun StepButton(sign: String, size: Double, turn: Double, onTurn: (Double) -> Unit) {
    val amount = if (size % 1.0 == 0.0) "%.0f".format(size) else size.toString()
    val description = stringResource(R.string.turn_by, "$sign$amount°")
    OutlinedButton({ onTurn(turn) }, Modifier.semantics { contentDescription = description }) {
        Text(sign, style = Readout)
    }
}
