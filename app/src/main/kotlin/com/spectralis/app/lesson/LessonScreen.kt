package com.spectralis.app.lesson

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectralis.app.R
import com.spectralis.app.lab.BenchView
import com.spectralis.app.lab.kind
import com.spectralis.app.lab.label
import com.spectralis.app.ui.AngleStepper
import com.spectralis.app.ui.SlideStepper
import com.spectralis.app.ui.BenchLayout
import com.spectralis.app.ui.LabColours
import com.spectralis.app.ui.TopBar
import com.spectralis.app.wave.WaveControls
import com.spectralis.app.wave.WaveReadout
import com.spectralis.app.wave.WaveView
import com.spectralis.learning.LessonCatalog
import com.spectralis.optics.Lens
import com.spectralis.learning.Phase
import com.spectralis.learning.Step

@Composable
fun LessonScreen(catalog: LessonCatalog, model: LessonViewModel, onClose: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val session = state.session
    var running by rememberSaveable { mutableStateOf(true) }
    val parts = session.bench.components.size
    val description = pluralStringResource(R.plurals.bench_description, parts, parts, "")

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(catalog.title(session.lesson), onClose) {
                Text(
                    stringResource(R.string.step_of, session.stepIndex + 1, session.lesson.steps.size),
                    Modifier.padding(end = 16.dp),
                    color = LabColours.Quiet,
                )
            }
            BenchLayout(
                bench = {
                    val waves = session.waves
                    if (waves != null) WaveView(waves, session.lightOn, running, it)
                    else BenchView(
                        state.asBenchState(), session.bench, session.light, model,
                        it.semantics { contentDescription = description },
                    )
                },
                panel = { modifier ->
                    // A new step starts at the top of its text.
                    key(session.stepIndex) { Guide(catalog, state, model, running, { running = it }, onClose, modifier) }
                },
            )
        }
    }
}

@Composable
private fun Guide(
    catalog: LessonCatalog,
    state: LessonState,
    model: LessonViewModel,
    running: Boolean,
    onRunning: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) = Column(modifier.background(LabColours.Panel).padding(horizontal = 16.dp, vertical = 12.dp)) {
    val session = state.session
    val lesson = session.lesson
    val step = session.step
    val working = session.phase != Phase.Solved

    // Above the text, whose length changes when a step is solved: a slider mustn't move under the finger.
    if (step.controls.isNotEmpty()) session.waves?.let { waves ->
        WaveControls(waves, step.controls, model::adjust)
        WaveReadout(waves, session.lightOn, running, onRunning)
    }
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            when {
                session.phase == Phase.Missed -> catalog.missed(lesson, step)
                step is Step.Read || working -> catalog.task(lesson, step)
                else -> catalog.done(lesson, step)
            },
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyLarge,
        )
        if (working) {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp)) {
                if (session.hintLevel >= 1) Help(catalog.hint(lesson, step))
                if (session.hintLevel >= 2) Help(catalog.more(lesson, step))
            }
        }
        if (working && step is Step.Ask) {
            repeat(step.options) { option ->
                OutlinedButton(
                    { model.choose(option) },
                    Modifier.fillMaxWidth(),
                    enabled = option !in session.wrongOptions,
                ) { Text(catalog.option(lesson, step, option)) }
                // Right under the finger that chose it, where it pushes no other option away unseen.
                if (option == session.lastWrong) {
                    Text(
                        catalog.wrong(lesson, step, option),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (step.controls.isEmpty()) session.waves?.let { WaveReadout(it, session.lightOn, running, onRunning) }
        val sliding = state.sliding?.let { session.bench[it] }
        if (sliding != null) {
            val lens = session.bench.components.filter { it is Lens && it !== sliding }.minByOrNull { it.pose.position.distanceTo(sliding.pose.position) }
            SlideStepper(
                stringResource(R.string.slide_part, stringResource(sliding.kind.label)),
                lens?.pose?.position?.distanceTo(sliding.pose.position)?.let { stringResource(R.string.from_lens, it * 100) }.orEmpty(),
                model::slideBy,
            )
        }
        val turning = state.turning
        if (turning != null && step !is Step.Ask) {
            session.bench[turning]?.let {
                // The hints of a prediction name settings. Elsewhere this number would only compete with the
                // angles drawn on the bench.
                AngleStepper(
                    stringResource(R.string.turn_part, stringResource(it.kind.label)),
                    it.pose.rotation, showValue = step is Step.Predict, step = 1.0, model::turnBy,
                )
            }
        }
    }

    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
        if (working && session.hasMoreHints) {
            TextButton(model::showHint) { Text(stringResource(if (session.hintShown) R.string.more_help else R.string.hint)) }
        }
        when {
            session.canContinue -> Button({ if (model.next()) onClose() }) {
                Text(stringResource(if (session.isLastStep) R.string.finish else R.string.next_step))
            }
            step is Step.Predict && session.phase == Phase.Working -> Button(model::switchLightOn) { Text(stringResource(R.string.switch_on)) }
        }
    }
}

@Composable
private fun Help(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = LabColours.Quiet)
