package com.photonlab.app.lesson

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
import com.photonlab.app.R
import com.photonlab.app.lab.BenchView
import com.photonlab.app.lab.kind
import com.photonlab.app.lab.label
import com.photonlab.app.ui.AngleStepper
import com.photonlab.app.ui.BenchLayout
import com.photonlab.app.ui.LabColours
import com.photonlab.app.ui.TopBar
import com.photonlab.learning.LessonCatalog
import com.photonlab.learning.Phase
import com.photonlab.learning.Step

@Composable
fun LessonScreen(catalog: LessonCatalog, model: LessonViewModel, onClose: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val session = state.session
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
                    BenchView(
                        state.asBenchState(), session.bench, session.light, model,
                        it.semantics { contentDescription = description },
                    )
                },
                panel = { modifier ->
                    // A new step starts at the top of its text.
                    key(session.stepIndex) { Guide(catalog, state, model, onClose, modifier) }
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
    onClose: () -> Unit,
    modifier: Modifier,
) = Column(modifier.background(LabColours.Panel).padding(horizontal = 16.dp, vertical = 12.dp)) {
    val session = state.session
    val lesson = session.lesson
    val step = session.step
    val working = session.phase == Phase.Working

    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            when {
                step is Step.Read || working -> catalog.task(lesson, step)
                session.phase == Phase.Missed -> catalog.missed(lesson, step)
                else -> catalog.done(lesson, step)
            },
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyLarge,
        )
        if (working && session.hintShown) {
            Text(catalog.hint(lesson, step), style = MaterialTheme.typography.bodyMedium, color = LabColours.Quiet)
        }
        if (working && step is Step.Ask) {
            repeat(step.options) { option ->
                OutlinedButton(
                    { model.choose(option) },
                    Modifier.fillMaxWidth(),
                    enabled = option !in session.wrongOptions,
                ) { Text(catalog.option(lesson, step, option)) }
            }
        }
        val turning = state.turning
        if (turning != null && step !is Step.Ask) {
            session.bench[turning]?.let {
                // With the light on, a second number would compete with the angles drawn on the bench.
                AngleStepper(
                    stringResource(R.string.turn_part, stringResource(it.kind.label)),
                    it.pose.rotation, showValue = !session.lightOn, step = 1.0, model::turnBy,
                )
            }
        }
    }

    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
        if (working && !session.hintShown) {
            TextButton(model::showHint) { Text(stringResource(R.string.hint)) }
        }
        when {
            session.canContinue -> Button({ if (model.next()) onClose() }) {
                Text(stringResource(if (session.isLastStep) R.string.finish else R.string.next_step))
            }
            session.phase == Phase.Missed -> Button(model::tryAgain) { Text(stringResource(R.string.try_again)) }
            step is Step.Predict -> Button(model::switchLightOn) { Text(stringResource(R.string.switch_on)) }
        }
    }
}
