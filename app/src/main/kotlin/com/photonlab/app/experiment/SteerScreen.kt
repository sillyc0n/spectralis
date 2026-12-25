package com.photonlab.app.experiment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.photonlab.app.R
import com.photonlab.app.lab.BenchView
import com.photonlab.app.ui.AngleStepper
import com.photonlab.app.ui.BenchLayout
import com.photonlab.app.ui.LabColours
import com.photonlab.app.ui.TopBar
import com.photonlab.app.ui.degrees
import com.photonlab.optics.Bench
import com.photonlab.optics.HitKind
import com.photonlab.optics.TraceResult
import com.photonlab.optics.trace

@Composable
fun SteerScreen(model: SteerViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val bench = state.bench ?: return
    val light = remember(bench) { trace(bench) }
    val solved = SteerViewModel.isSolved(light)

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(R.string.steer_title, onBack) {
                TextButton(model::startAgain) { Text(stringResource(R.string.start_again)) }
            }
            BenchLayout(
                // The angles appear as the explanation, once there is something to explain.
                bench = { BenchView(state.copy(showAngles = solved), bench, light, model, it) },
                panel = { Guide(bench, light, solved, model, it) },
            )
        }
    }
}

@Composable
private fun Guide(bench: Bench, light: TraceResult, solved: Boolean, model: SteerViewModel, modifier: Modifier) = Column(
    modifier.background(LabColours.Panel).verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(
        stringResource(if (solved) R.string.steer_solved else R.string.steer_task),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleMedium,
    )
    bench[SteerViewModel.MIRROR]?.let { AngleStepper(it.pose.rotation, step = 1.0, model::turnBy) }
    val bounce = light.segments.firstNotNullOfOrNull { s -> s.hit?.takeIf { it.kind == HitKind.Reflected } }
    val left = bounce?.reflectionAngle
    Text(
        if (solved && left != null) stringResource(R.string.steer_measured, degrees(bounce.incidenceAngle), degrees(left))
        else stringResource(R.string.steer_how),
        style = MaterialTheme.typography.bodyMedium,
        color = LabColours.Quiet,
    )
}
