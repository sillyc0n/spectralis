package com.photonlab.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.photonlab.app.BuildConfig
import com.photonlab.app.R
import com.photonlab.app.Section
import com.photonlab.storage.LabSettings

/** The menu is helium's visible emission spectrum: one line per section, each its true hue. */
@Composable
fun MainMenuScreen(onOpen: (Section) -> Unit) = Surface(Modifier.fillMaxSize()) {
    BoxWithConstraints(Modifier.safeDrawingPadding()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    Masthead()
                }
                Spacer(Modifier.width(32.dp))
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                ) { Section.entries.forEach { MenuRow(it, onOpen) } }
            }
        } else {
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxSize()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            ) {
                Spacer(Modifier.height(56.dp))
                Masthead()
                Spacer(Modifier.height(40.dp))
                Section.entries.forEach { MenuRow(it, onOpen) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Masthead() {
    Text(
        stringResource(R.string.app_name),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.displayMedium,
    )
    Text(
        stringResource(R.string.tagline),
        style = MaterialTheme.typography.titleLarge,
        color = LabColours.Quiet,
    )
    Spacer(Modifier.height(32.dp))
    Canvas(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(6.dp))) {
        drawRect(LabColours.Bench)
        Section.entries.forEach { section ->
            // Linear in wavelength, 430 to 690 nm, like a real spectrometer scale.
            val x = ((section.line.nanometres - 430) / 260).toFloat() * size.width
            glowingLine(spectralColour(section.line), Offset(x, 0f), Offset(x, size.height), 1f, 26.dp)
        }
    }
}

@Composable
private fun MenuRow(section: Section, onOpen: (Section) -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(section) }.padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Canvas(Modifier.size(width = 14.dp, height = 44.dp)) {
        val x = size.width / 2
        glowingLine(spectralColour(section.line), Offset(x, 0f), Offset(x, size.height), 1f, 7.dp)
    }
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
        Text(stringResource(section.title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(section.about),
            style = MaterialTheme.typography.bodyMedium,
            color = LabColours.Quiet,
        )
    }
}

@Composable
fun TopBar(@StringRes title: Int, onBack: () -> Unit, actions: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        val back = stringResource(R.string.back)
        IconButton(onBack, Modifier.semantics { contentDescription = back }) {
            Canvas(Modifier.size(20.dp)) {
                val stroke = 2.dp.toPx()
                val left = Offset(size.width * 0.1f, size.height / 2)
                drawLine(LabColours.Text, left, Offset(size.width * 0.95f, size.height / 2), stroke)
                drawLine(LabColours.Text, left, Offset(size.width * 0.45f, size.height * 0.15f), stroke, StrokeCap.Round)
                drawLine(LabColours.Text, left, Offset(size.width * 0.45f, size.height * 0.85f), stroke, StrokeCap.Round)
            }
        }
        Text(
            stringResource(title),
            Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        actions()
    }

@Composable
private fun SectionPage(@StringRes title: Int, onBack: () -> Unit, content: @Composable () -> Unit) =
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(title, onBack)
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(Modifier.widthIn(max = 600.dp).padding(24.dp)) { content() }
            }
        }
    }

@Composable
fun CampaignScreen(onOpenExperiment: () -> Unit, onBack: () -> Unit) = SectionPage(R.string.campaign, onBack) {
    Column(
        Modifier.fillMaxWidth().background(LabColours.Panel)
            .clickable(role = Role.Button, onClick = onOpenExperiment).padding(20.dp),
    ) {
        Text(stringResource(R.string.steer_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.steer_about), color = LabColours.Quiet)
    }
    Spacer(Modifier.height(24.dp))
    Text(stringResource(R.string.campaign_empty), color = LabColours.Quiet)
}

/** For sections with no content yet. Says so plainly and offers something that works. */
@Composable
fun EmptySectionScreen(section: Section, @StringRes message: Int, onBack: () -> Unit, onOpenLab: () -> Unit) =
    SectionPage(section.title, onBack) {
        Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        Button(onOpenLab) { Text(stringResource(R.string.open_lab)) }
    }

/** [settings] is null until they have been read, so switches never show a wrong value. */
@Composable
fun SettingsScreen(
    settings: LabSettings?,
    onSnap: (Boolean) -> Unit,
    onBack: () -> Unit,
) = SectionPage(R.string.settings, onBack) {
    if (settings != null) {
        SwitchRow(R.string.snap_title, R.string.snap_about, settings.snapToHoles, onSnap)
    }
    Spacer(Modifier.height(32.dp))
    Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), color = LabColours.Quiet)
    Text(stringResource(R.string.offline), color = LabColours.Quiet)
}

@Composable
private fun SwitchRow(@StringRes title: Int, @StringRes about: Int, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(about), style = MaterialTheme.typography.bodyMedium, color = LabColours.Quiet)
    }
    Spacer(Modifier.width(16.dp))
    Switch(on, onCheckedChange = null)
}
