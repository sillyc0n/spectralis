package com.spectralis.app.wave

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectralis.app.R
import com.spectralis.app.ui.LabColours
import com.spectralis.app.ui.Readout
import com.spectralis.waves.WaveField
import com.spectralis.waves.WaveSetup
import com.spectralis.waves.WaveSimulator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.roundToInt

/** Metres per second in the picture. The real speed is about 600 million million times higher. */
private const val SHOWN_SPEED = 0.5e-6

/** Where the parts of the picture go. */
private class Places(size: Size, strip: Float, graph: Float, gap: Float, label: Float) {
    private val side = minOf(size.width - strip - graph - 2 * gap, size.height - 2 * label).coerceAtLeast(1f)
    private val left = (size.width - side - strip - graph - 2 * gap) / 2
    private val top = (size.height - side) / 2
    val field = Rect(left, top, left + side, top + side)
    val strip = Rect(field.right + gap, top, field.right + gap + strip, field.bottom)
    val graph = Rect(this.strip.right + gap / 2, top, this.strip.right + gap / 2 + graph, field.bottom)

    fun x(metres: Double) = field.left + ((metres / WaveField.PITCH + WaveField.PLATE_COLUMN) / WaveField.SIZE).toFloat() * field.width
    fun y(metres: Double) = field.center.y - (metres / WaveField.PITCH / WaveField.SIZE).toFloat() * field.height
    fun onScreen(metres: Double) = strip.center.y - (metres / SCREEN_HALF / 2).toFloat() * strip.height
}

private fun DrawScope.places() = Places(size, 26.dp.toPx(), 44.dp.toPx(), 12.dp.toPx(), 24.dp.toPx())

/**
 * The waves around the plate, and beside them the screen with its brightness. All dark while the light is off.
 * [marks] points out places on the screen, in metres above its middle.
 */
@Composable
fun WaveView(setup: WaveSetup, lightOn: Boolean, running: Boolean, modifier: Modifier, marks: List<Double> = emptyList()) {
    val description = describe(setup, lightOn)
    Box(modifier.semantics { contentDescription = description }) {
        if (lightOn) MovingWaves(setup, running)
        Equipment(setup, lightOn, marks)
    }
}

@Composable
private fun MovingWaves(setup: WaveSetup, running: Boolean) {
    val simulator = remember { WaveSimulator() }
    val picture = remember { WavePicture() }
    // The last field stays until the next is ready, so a slider never waits for the calculation.
    val field by produceState<WaveField?>(null, setup) { value = withContext(Dispatchers.Default) { simulator.field(setup) } }
    // Metres the waves have moved. Read only while drawing, so a new frame composes nothing.
    val moved = remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { now ->
            moved.doubleValue += (now - last) / 1e9 * SHOWN_SPEED
            last = now
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val shown = field ?: return@Canvas
        picture.show(shown, 2 * PI * moved.doubleValue / shown.setup.wavelength.metres)
        val at = places().field
        drawImage(
            picture.image, dstOffset = IntOffset(at.left.roundToInt(), at.top.roundToInt()),
            dstSize = IntSize(at.width.roundToInt(), at.height.roundToInt()), filterQuality = FilterQuality.Low,
        )
    }
}

/** Everything that stands still. */
@Composable
private fun Equipment(setup: WaveSetup, lightOn: Boolean, marks: List<Double>) {
    val text = rememberTextMeasurer()
    val strip = remember(setup, lightOn) { if (lightOn) screenStrip(setup) else null }
    val style = Readout.copy(color = LabColours.Quiet, fontSize = 11.sp, lineHeight = 14.sp)
    val scale = stringResource(R.string.wave_scale)
    val far = stringResource(R.string.wave_screen)
    Canvas(Modifier.fillMaxSize()) {
        val at = places()
        val line = 1.dp.toPx()
        drawRect(LabColours.Line, at.field.topLeft, at.field.size, style = Stroke(line))

        // The plate, with its openings left out.
        val left = at.x(-WaveField.HIDDEN * WaveField.PITCH / 2)
        val right = at.x(WaveField.HIDDEN * WaveField.PITCH)
        var top = at.field.top
        for (slit in setup.slits.sortedDescending()) {
            drawRect(LabColours.Metal, Offset(left, top), Size(right - left, at.y(slit + setup.width / 2) - top))
            top = at.y(slit - setup.width / 2)
        }
        drawRect(LabColours.Metal, Offset(left, top), Size(right - left, at.field.bottom - top))

        if (strip != null) {
            drawImage(
                strip, dstOffset = IntOffset(at.strip.left.roundToInt(), at.strip.top.roundToInt()),
                dstSize = IntSize(at.strip.width.roundToInt(), at.strip.height.roundToInt()), filterQuality = FilterQuality.Low,
            )
            val curve = Path()
            for (i in 0 until STRIP step 2) {
                val x = at.graph.left + setup.brightness(stripHeight(i)).toFloat() * at.graph.width
                val y = at.graph.top + (i + 0.5f) / STRIP * at.graph.height
                if (i == 0) curve.moveTo(x, y) else curve.lineTo(x, y)
            }
            drawPath(curve, LabColours.Text, style = Stroke(1.5.dp.toPx()))
        }
        drawRect(LabColours.Line, at.strip.topLeft, at.strip.size, style = Stroke(line))
        // Every 100 mm.
        for (tick in -5..5) {
            val y = at.onScreen(tick / 10.0)
            drawLine(LabColours.Metal, Offset(at.strip.left - 4.dp.toPx(), y), Offset(at.strip.left, y), line)
        }

        // Arrowheads that point at the strip from the side of the curve.
        for (mark in marks) {
            val y = at.onScreen(mark)
            val tip = at.strip.right + 1.dp.toPx()
            val arrow = Path().apply { moveTo(tip, y); lineTo(tip + 9.dp.toPx(), y - 5.dp.toPx()); lineTo(tip + 9.dp.toPx(), y + 5.dp.toPx()); close() }
            drawPath(arrow, LabColours.Ground, style = Stroke(3.dp.toPx()))
            drawPath(arrow, LabColours.Text)
        }

        val below = at.field.bottom + 5.dp.toPx()
        val bar = at.x(5e-6) - at.x(0.0)
        drawLine(LabColours.Quiet, Offset(at.field.left, below + 6.dp.toPx()), Offset(at.field.left + bar, below + 6.dp.toPx()), 2.dp.toPx())
        drawText(text, scale, Offset(at.field.left + bar + 6.dp.toPx(), below), style)
        val screen = text.measure(far, style)
        drawText(screen, topLeft = Offset(at.graph.right - screen.size.width, below))
    }
}

/** What the screen shows, in words and numbers; also the description for screen readers. */
@Composable
fun describe(setup: WaveSetup, lightOn: Boolean): String {
    if (!lightOn) return stringResource(R.string.wave_dark)
    val lines = setup.lineSpacing
    val band = setup.bandWidth
    return when {
        setup.count > 1 && lines != null -> stringResource(R.string.lines_apart, lines * 1000)
        band != null && band < 2 * SCREEN_HALF -> stringResource(R.string.band_wide, band * 1000)
        else -> stringResource(R.string.band_wider)
    }
}
