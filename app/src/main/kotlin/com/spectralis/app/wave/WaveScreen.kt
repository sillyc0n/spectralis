package com.spectralis.app.wave

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectralis.app.R
import com.spectralis.app.ui.BenchLayout
import com.spectralis.app.ui.LabColours
import com.spectralis.app.ui.TopBar
import com.spectralis.learning.WaveControl
import com.spectralis.optics.Wavelength
import com.spectralis.waves.WaveSetup

/** The laboratory's wave bench: every control, no task. */
@Composable
fun WaveScreen(model: WaveViewModel, onBack: () -> Unit) {
    val setup = model.setup.collectAsStateWithLifecycle().value
    var running by rememberSaveable { mutableStateOf(true) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(R.string.wave_bench, onBack)
            if (setup != null) BenchLayout(
                bench = { WaveView(setup, lightOn = true, running, it) },
                panel = {
                    Column(it.background(LabColours.Panel).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
                        WaveReadout(setup, lightOn = true, running) { on -> running = on }
                        WaveControls(setup, WaveControl.entries, model::change)
                    }
                },
            )
        }
    }
}

/** Where the laboratory's wave bench is saved. */
const val WAVE_LAB = "lab"
val WaveLabStart = WaveSetup(Wavelength.ofNanometres(600.0), count = 2, width = 1e-6, spacing = 4e-6)
