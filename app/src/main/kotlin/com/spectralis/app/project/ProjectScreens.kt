package com.spectralis.app.project

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectralis.app.R
import com.spectralis.app.lab.LabScreen
import com.spectralis.app.lab.LabViewModel
import com.spectralis.app.lab.TaskPanels
import com.spectralis.app.lesson.LessonRow
import com.spectralis.app.ui.BenchLayout
import com.spectralis.app.ui.LabColours
import com.spectralis.app.ui.SectionPage
import com.spectralis.app.ui.TopBar
import com.spectralis.app.ui.milliwatts
import com.spectralis.app.wave.WaveControls
import com.spectralis.app.wave.WaveReadout
import com.spectralis.app.wave.WaveView
import com.spectralis.app.wave.WaveViewModel
import com.spectralis.learning.LessonCatalog
import com.spectralis.learning.PrismEffect
import com.spectralis.learning.Project
import com.spectralis.learning.Quantity
import com.spectralis.learning.RayProject
import com.spectralis.learning.Requirement
import com.spectralis.learning.WaveProject
import com.spectralis.learning.WaveRequirement
import com.spectralis.learning.isMetWith
import com.spectralis.learning.prismEffect
import com.spectralis.optics.Angles
import com.spectralis.storage.Progress
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.floor

/** How long a design has to work before it counts, so that a part swept through the right place doesn't. */
private const val HOLD_MILLIS = 500L

/** Where a finished project is noted, beside the finished lessons. */
val Project.progressId: String get() = "project/$id"

@Composable
fun EngineeringScreen(catalog: LessonCatalog, progress: Progress?, onOpen: (Project) -> Unit, onBack: () -> Unit) =
    SectionPage(R.string.engineering, onBack, ready = progress != null) {
        if (progress == null) return@SectionPage
        Text(stringResource(R.string.engineering_intro), color = LabColours.Quiet)
        Spacer(Modifier.height(12.dp))
        val built = catalog.projects.count { it.progressId in progress.finishedLessons }
        Text(stringResource(R.string.projects_finished, built, catalog.projects.size))
        Spacer(Modifier.height(20.dp))
        val next = catalog.projects.firstOrNull { it.progressId !in progress.finishedLessons }
        catalog.projects.forEach { project ->
            val complete = project.progressId in progress.finishedLessons
            LessonRow(
                catalog.title(project), catalog.about(project),
                finished = complete, isNext = project == next,
                note = if (complete) stringResource(R.string.complete) else null,
            ) { onOpen(project) }
            Spacer(Modifier.height(8.dp))
        }
    }

@Composable
fun RayProjectScreen(
    catalog: LessonCatalog, project: RayProject, model: LabViewModel, completed: Boolean,
    onMet: () -> Unit, onBack: () -> Unit,
) {
    // Kept here, because the brief goes away while a part is selected.
    var hints by rememberSaveable { mutableIntStateOf(0) }
    LabScreen(
        model, catalog.title(project), onBack,
        TaskPanels(
            status = { bench, light ->
                val effect = light?.let { prismEffect(bench, it) }
                Specification(catalog, project, light?.let(project::measure), completed, onMet, effect?.let { stringResource(it.label) })
            },
            brief = { light -> Brief(catalog, project, light != null && project.isMet(light), hints) { hints++ } },
            help = { light -> if (light != null && project.isMet(light)) null else ({ hints = maxOf(hints, 1) }) },
        ),
    )
}

@Composable
fun WaveProjectScreen(
    catalog: LessonCatalog, project: WaveProject, model: WaveViewModel, completed: Boolean,
    onMet: () -> Unit, onBack: () -> Unit,
) {
    val setup = model.setup.collectAsStateWithLifecycle().value
    var running by rememberSaveable { mutableStateOf(true) }
    var hints by rememberSaveable { mutableIntStateOf(0) }
    val marks = project.requirements.filterIsInstance<WaveRequirement.Brightness>().map { it.atMillimetres / 1000 }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(catalog.title(project), onBack)
            if (setup != null) BenchLayout(
                bench = {
                    Column(it) {
                        Box(Modifier.padding(horizontal = 12.dp)) { Specification(catalog, project, project.measure(setup), completed, onMet) }
                        WaveView(setup, lightOn = true, running, Modifier.fillMaxWidth().weight(1f), marks)
                    }
                },
                panel = {
                    Column(it.background(LabColours.Panel).padding(horizontal = 16.dp, vertical = 4.dp)) {
                        WaveControls(setup, project.controls, model::change)
                        WaveReadout(setup, lightOn = true, running) { on -> running = on }
                        Box(Modifier.weight(1f)) { Brief(catalog, project, project.isMet(setup), hints) { hints++ } }
                    }
                },
            )
        }
    }
}

/**
 * For every requirement, what the bench measures now, under a line that says whether the project is complete.
 * [values] is null while the light is off. [completed] tells of an earlier design. The height never changes while
 * parts are moved. [note] says what the light is doing.
 */
@Composable
private fun Specification(catalog: LessonCatalog, project: Project, values: List<Double?>?, completed: Boolean, onMet: () -> Unit, note: String? = null) {
    val met = values != null && project.isMetWith(values)
    LaunchedEffect(met) {
        if (met) {
            delay(HOLD_MILLIS)
            onMet()
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (met) LabColours.Text else LabColours.Panel)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(2.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().semantics { if (met) liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val count = project.requirements.zip(values.orEmpty()).count { (r, value) -> value != null && r.isMet(value) }
            Text(
                if (met) stringResource(R.string.project_complete)
                else stringResource(R.string.requirements_met, count, project.requirements.size),
                Modifier.weight(1f), if (met) LabColours.Ground else LabColours.Text,
                style = MaterialTheme.typography.titleMedium, fontWeight = if (met) FontWeight.Bold else null,
            )
            if (completed && !met) Text(
                "✓ " + stringResource(R.string.completed_before), color = LabColours.Quiet, style = MaterialTheme.typography.bodySmall,
            )
        }
        if (note != null) Text(
            note, color = if (met) LabColours.Ground else LabColours.Text, style = MaterialTheme.typography.bodySmall, maxLines = 1,
        )
        project.requirements.forEachIndexed { i, requirement ->
            RequirementRow(catalog.name(project, requirement), requirement, values?.get(i), if (met) LabColours.Ground else LabColours.Text)
        }
    }
}

private val PrismEffect.label: Int
    @StringRes get() = when (this) {
        PrismEffect.NoPrism -> R.string.prism_none
        PrismEffect.Missed -> R.string.prism_missed
        PrismEffect.Spreads -> R.string.prism_spreads
        PrismEffect.StaysWhite -> R.string.prism_white
        PrismEffect.TooDense -> R.string.prism_dense
    }

/** The task with the first [shown] hints, or what there is to learn from having solved it. */
@Composable
private fun Brief(catalog: LessonCatalog, project: Project, met: Boolean, shown: Int, onMore: () -> Unit) {
    val hints = remember(project) { catalog.hints(project) }
    val scroll = rememberScrollState()
    LaunchedEffect(shown, met) {
        withFrameNanos { } // the new hint has to be laid out first
        scroll.animateScrollTo(if (met || shown == 0) 0 else scroll.maxValue)
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = 4.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(8.dp),
    ) {
        Text(if (met) catalog.done(project) else catalog.task(project), style = MaterialTheme.typography.bodyMedium)
        if (!met) {
            hints.take(shown).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = LabColours.Quiet) }
            if (shown < hints.size) TextButton(onMore) { Text(stringResource(if (shown == 0) R.string.hint else R.string.more_help)) }
        }
    }
}

@Composable
private fun RequirementRow(name: String, requirement: Requirement, value: Double?, colour: Color) {
    val met = value != null && requirement.isMet(value)
    val least = requirement.least
    val most = requirement.most
    fun shown(value: Double, roundUp: Boolean = false) = when (requirement.quantity) {
        Quantity.Power -> milliwatts(value)
        Quantity.Share -> percent(value, roundUp)
        Quantity.Length -> "%.0f mm".format(if (least != null && most != null) value * 1000 else away(value * 1000, roundUp))
        Quantity.Angle -> "%.1f°".format(away(Angles.toDegrees(value) * 10, roundUp) / 10)
    }
    val goal = when {
        least != null && most != null -> stringResource(R.string.between, shown(least), shown(most))
        least != null -> stringResource(R.string.at_least, shown(least))
        most != null -> stringResource(R.string.at_most, shown(most, roundUp = true))
        else -> ""
    }
    val state = stringResource(if (met) R.string.met else R.string.not_met)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                append(name)
                withStyle(SpanStyle(color = colour.copy(alpha = 0.65f))) { append("  $goal") }
            },
            Modifier.weight(1f), colour, style = MaterialTheme.typography.bodySmall,
        )
        Text(
            if (value == null) "–" else shown(value, roundUp = least == null), color = colour,
            style = MaterialTheme.typography.bodyMedium, fontWeight = if (met) FontWeight.Bold else null,
        )
        Text(
            if (met) "✓" else "",
            Modifier.width(22.dp).semantics { contentDescription = state }, colour, textAlign = TextAlign.End,
        )
    }
}

/** Rounded away from the goal, so that a value just short of it never reads as if it had reached it. */
private fun percent(share: Double, up: Boolean) = "%.0f%%".format(away(share * 100, up))

private fun away(exact: Double, up: Boolean) = if (up) ceil(exact - 1e-9) else floor(exact + 1e-9)
