package com.spectralis.app.project

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.spectralis.app.R
import com.spectralis.app.lab.LabScreen
import com.spectralis.app.lab.LabViewModel
import com.spectralis.app.lab.TaskPanels
import com.spectralis.app.lesson.LessonRow
import com.spectralis.app.ui.LabColours
import com.spectralis.app.ui.SectionPage
import com.spectralis.app.ui.milliwatts
import com.spectralis.learning.LessonCatalog
import com.spectralis.learning.Project
import com.spectralis.learning.Requirement
import com.spectralis.optics.TraceResult
import com.spectralis.storage.Progress
import kotlin.math.floor

/** Where a finished project is noted, beside the finished lessons. */
val Project.progressId: String get() = "project/$id"

@Composable
fun EngineeringScreen(catalog: LessonCatalog, progress: Progress?, onOpen: (Project) -> Unit, onBack: () -> Unit) =
    SectionPage(R.string.engineering, onBack) {
        if (progress == null) return@SectionPage
        Text(stringResource(R.string.engineering_intro), color = LabColours.Quiet)
        Spacer(Modifier.height(20.dp))
        val next = catalog.projects.firstOrNull { it.progressId !in progress.finishedLessons }
        catalog.projects.forEach { project ->
            LessonRow(
                catalog.title(project), catalog.about(project),
                finished = project.progressId in progress.finishedLessons, isNext = project == next, mastered = false,
            ) { onOpen(project) }
            Spacer(Modifier.height(8.dp))
        }
    }

@Composable
fun ProjectScreen(catalog: LessonCatalog, project: Project, model: LabViewModel, onMet: () -> Unit, onBack: () -> Unit) =
    LabScreen(
        model, catalog.title(project), onBack,
        TaskPanels(status = { Specification(catalog, project, it, onMet) }, brief = { Brief(catalog, project, it) }),
    )

private fun Project.isMetBy(light: TraceResult?) = light != null && isMet(light)

/** For every requirement, what the bench measures now. Lights up when all of them are met. */
@Composable
private fun Specification(catalog: LessonCatalog, project: Project, light: TraceResult?, onMet: () -> Unit) {
    val met = project.isMetBy(light)
    LaunchedEffect(met) { if (met) onMet() }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (met) LabColours.Text else LabColours.Panel)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(2.dp),
    ) {
        project.requirements.forEach { RequirementRow(catalog, project, it, light, if (met) LabColours.Ground else LabColours.Text) }
    }
}

/** The task, or what there is to learn from having solved it. */
@Composable
private fun Brief(catalog: LessonCatalog, project: Project, light: TraceResult?) {
    var showHint by rememberSaveable { mutableStateOf(false) }
    val met = project.isMetBy(light)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(8.dp),
    ) {
        Text(if (met) catalog.done(project) else catalog.task(project), style = MaterialTheme.typography.bodyMedium)
        if (!met) {
            if (showHint) Text(catalog.hint(project), style = MaterialTheme.typography.bodyMedium, color = LabColours.Quiet)
            else TextButton({ showHint = true }) { Text(stringResource(R.string.hint)) }
        }
    }
}

@Composable
private fun RequirementRow(catalog: LessonCatalog, project: Project, requirement: Requirement, light: TraceResult?, colour: Color) {
    val value = light?.let(requirement::measure)
    val met = value != null && requirement.isMet(value)
    val goal = when (requirement) {
        is Requirement.Power -> requirement.atMost
            ?.let { stringResource(R.string.between, milliwatts(requirement.atLeast), milliwatts(it)) }
            ?: stringResource(R.string.at_least, milliwatts(requirement.atLeast))
        is Requirement.Purity -> stringResource(R.string.at_least, percent(requirement.atLeast))
    }
    val shown = when {
        value == null -> "–"
        requirement is Requirement.Power -> milliwatts(value)
        else -> percent(value)
    }
    val state = stringResource(if (met) R.string.met else R.string.not_met)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                append(catalog.name(project, requirement))
                withStyle(SpanStyle(color = colour.copy(alpha = 0.65f))) { append("  $goal") }
            },
            Modifier.weight(1f), colour, style = MaterialTheme.typography.bodySmall,
        )
        Text(shown, color = colour, style = MaterialTheme.typography.bodyMedium, fontWeight = if (met) FontWeight.Bold else null)
        Text(
            if (met) "✓" else "",
            Modifier.width(22.dp).semantics { contentDescription = state }, colour, textAlign = TextAlign.End,
        )
    }
}

/** Rounded down, so that a value just short of its goal never reads as if it had reached it. */
private fun percent(share: Double) = "%.0f%%".format(floor(share * 100 + 1e-9))
