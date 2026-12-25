package com.spectralis.app.lab

import android.os.Build
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectralis.app.ui.LabColours
import com.spectralis.app.ui.LightMesh
import com.spectralis.app.ui.LightPainter
import com.spectralis.app.ui.PlainLight
import com.spectralis.app.ui.Readout
import com.spectralis.app.ui.degrees
import com.spectralis.app.ui.milliwatts
import com.spectralis.learning.Overlay
import com.spectralis.optics.Angles
import com.spectralis.optics.Bench
import com.spectralis.optics.HitKind
import com.spectralis.optics.Lens
import com.spectralis.optics.OpticalComponent
import com.spectralis.optics.Receiver
import com.spectralis.optics.TraceResult
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Everything needed to draw one frame. */
class BenchFrame(
    val bench: Bench,
    val selected: OpticalComponent?,
    val projection: Projection,
    /** What the engine calculated, or null while the light is off. */
    val light: TraceResult?,
    val beams: Beams?,
    val overlay: Overlay,
    /** Shown only while a part is being moved, when it helps to see where parts can go. */
    val showGrid: Boolean,
    /** 0 to 1, for fading the light and the turning ring in. */
    val lightLevel: Float,
    val ringLevel: Float,
)

/** Draws a bench. Kept behind an interface so Canvas can be swapped for OpenGL ES if it must be. */
fun interface BenchRenderer {
    fun DrawScope.draw(frame: BenchFrame)
}

/** Radius in pixels of the turning ring: clear of the part, and never too small to grab. */
fun ringRadius(part: OpticalComponent, projection: Projection, density: Float): Float {
    val reach = part.housing.vertices.maxOf { it.length } * projection.pixelsPerMetre
    return (reach + 28 * density).toFloat().coerceIn(76 * density, 150 * density)
}

class CanvasBenchRenderer(private val text: TextMeasurer) : BenchRenderer {
    private val mesh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) LightMesh() else null

    private fun DrawScope.light(content: LightPainter.() -> Unit) =
        if (mesh == null) PlainLight(this).content() else mesh.draw(drawContext.canvas.nativeCanvas, density, content)

    override fun DrawScope.draw(frame: BenchFrame) {
        val p = frame.projection
        val scale = p.pixelsPerMetre.toFloat()
        val parts = frame.bench.components
        drawSurface(frame)
        parts.forEach { drawPartShadow(it, p.toScreen(it.pose.position), scale) }
        // Light goes under the parts, so a beam's bloom stops at whatever the beam hits.
        frame.beams?.let { light { drawBeams(it, p, frame.lightLevel) } }
        for (part in parts) {
            drawPart(part, p.toScreen(part.pose.position), scale, frame.beams?.arriving?.get(part.id)?.let { (hue, strength) -> lerp(Color.Black, hue, strength) })
        }
        frame.light?.let { light ->
            frame.beams?.let {
                light { drawSpots(it, p, frame.lightLevel) }
                if (frame.overlay == Overlay.Normal || frame.overlay == Overlay.Angles) drawNormals(it, p, withAngles = frame.overlay == Overlay.Angles)
            }
            drawReadings(light, frame)
        }
        for (lens in parts) if (lens is Lens && (frame.overlay == Overlay.Focus || lens === frame.selected)) drawFocus(lens, p)
        frame.selected?.let { drawRing(it, p, frame.ringLevel) }
    }

    /** The axis of a lens, and on both sides the point where parallel light meets. */
    private fun DrawScope.drawFocus(lens: Lens, p: Projection) {
        val distance = abs(lens.focus(Wavelength.ofNanometres(589.0)))
        fun at(x: Double) = p.toScreen(lens.pose.toBench(Vec2(x, 0.0)))
        val dashes = 24
        for (i in -dashes until dashes) {
            val step = distance * 1.15 / dashes
            drawLine(LabColours.Quiet, at(i * step), at((i + 0.5) * step), 1.dp.toPx(), alpha = 0.6f)
        }
        val labels = mutableListOf<Rect>()
        for (x in listOf(-distance, distance)) {
            drawCircle(LabColours.Ground, 6.dp.toPx(), at(x))
            drawCircle(LabColours.Text, 4.dp.toPx(), at(x), style = Stroke(1.5.dp.toPx()))
            drawLabel("F", at(x) + Offset(0f, 20.dp.toPx()), labels)
        }
    }

    private fun DrawScope.drawSurface(frame: BenchFrame) {
        val bench = frame.bench
        val p = frame.projection
        val topLeft = p.toScreen(Vec2(-bench.width / 2, bench.height / 2))
        val bottomRight = p.toScreen(Vec2(bench.width / 2, -bench.height / 2))
        val size = Size(bottomRight.x - topLeft.x, bottomRight.y - topLeft.y)
        val corner = CornerRadius(6.dp.toPx())
        // A dark anodised plate, lit softly from the upper left, with a machined edge.
        drawRoundRect(LabColours.Bench, topLeft, size, corner)
        drawRoundRect(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.085f), Color.Transparent),
                center = topLeft + Offset(size.width * 0.2f, size.height * 0.1f), radius = size.maxDimension * 0.95f,
            ),
            topLeft, size, corner,
        )
        drawRoundRect(
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.03f)), topLeft, bottomRight,
            ),
            topLeft, size, corner, style = Stroke(1.dp.toPx()),
        )
        if (!frame.showGrid) return

        val columns = holesFromCentre(bench.width)
        val rows = holesFromCentre(bench.height)
        val holes = buildList {
            for (i in -columns..columns) for (j in -rows..rows) {
                add(p.toScreen(Vec2(i * Bench.HOLE_PITCH, j * Bench.HOLE_PITCH)))
            }
        }
        drawPoints(holes, PointMode.Points, LabColours.Line, 3.dp.toPx(), StrokeCap.Round)
    }

    /** How many holes fit between the centre and the edge, keeping half a pitch clear at the edge. */
    private fun holesFromCentre(side: Double): Int = floor(side / 2 / Bench.HOLE_PITCH - 0.5 + 1e-9).toInt()

    /** Grab it anywhere to turn the part: a rotation stage marked every 10°, with a knob facing forward. */
    private fun DrawScope.drawRing(part: OpticalComponent, p: Projection, level: Float) {
        val centre = p.toScreen(part.pose.position)
        val radius = ringRadius(part, p, density) * (0.85f + 0.15f * level)
        fun around(degrees: Double, distance: Float): Offset {
            val a = Angles.toRadians(degrees)
            return centre + Offset(cos(a).toFloat(), -sin(a).toFloat()) * distance
        }
        drawCircle(LabColours.Text, radius, centre, alpha = 0.09f * level, style = Stroke(22.dp.toPx()))
        val outer = radius + 11.dp.toPx()
        for ((ticks, length, alpha) in RING_MARKS) {
            val ends = ticks.flatMap { listOf(around(it.toDouble(), outer), around(it.toDouble(), outer - length.dp.toPx())) }
            drawPoints(ends, PointMode.Lines, LabColours.Text, 1.2.dp.toPx(), alpha = alpha * level)
        }
        val knob = around(Angles.toDegrees(part.pose.rotation), radius)
        val size = 11.dp.toPx()
        drawCircle(Color.Black, size + 2.dp.toPx(), knob + Offset(0f, 2.dp.toPx()), alpha = 0.35f * level)
        drawCircle(
            Brush.linearGradient(
                listOf(Color.White, Color(0xFFA9B5B1)), knob - Offset(size, size), knob + Offset(size, size),
            ),
            size, knob, alpha = level,
        )
    }

    private fun LightPainter.drawBeams(beams: Beams, p: Projection, level: Float) {
        for (b in beams.all) {
            if (b.isTooFaint) continue
            val from = p.toScreen(b.start)
            val to = p.toScreen(b.end)
            if (b.inSpectrum) spectrum(b.colour, from, to, b.strength * b.strength * b.strength * level)
            // Thin, or the bloom of many rays would hide where they meet.
            else if (b.isOneOfMany) spectrum(b.colour, from, to, 1.4f * b.strength * level)
            else beam(b.colour, from, to, b.strength * level)
        }
    }

    /** Scattered light where each beam lands. */
    private fun LightPainter.drawSpots(beams: Beams, p: Projection, level: Float) {
        for (b in beams.all) {
            if (b.isTooFaint) continue
            val hit = b.hit ?: continue
            val hue = b.colour
            val at = p.toScreen(hit.point)
            // Neighbours in a spectrum land close together, and their spots add up.
            val seen = level * if (b.inSpectrum) 0.1f * b.fraction.toFloat() else if (b.isOneOfMany) 0.25f * b.strength else b.strength
            when (hit.kind) {
                HitKind.Reflected -> spot(hue, at, 14f, 0.55f * seen)
                // A polished surface scatters very little.
                HitKind.Refracted, HitKind.TotallyReflected -> spot(hue, at, 9f, 0.3f * seen)
                HitKind.Absorbed -> spot(hue, at, 20f, 0.75f * seen)
                HitKind.Detected -> spot(hue, at, 44f, 0.6f * seen)
            }
            if (hit.kind == HitKind.Absorbed || hit.kind == HitKind.Detected) spot(Color.White, at, 5f, 0.8f * seen)
        }
    }

    /**
     * The surface normal, and optionally the measured angles, where the first few strong beams meet a
     * mirror or a boundary. The faint reflections inside glass are left out, or they would bury the rest.
     */
    private fun DrawScope.drawNormals(beams: Beams, p: Projection, withAngles: Boolean) {
        val labels = mutableListOf<Rect>()
        // Each colour of a spectrum has its own angles, and there is no room for them all.
        val strong = beams.all.filter { it.fraction >= STRONG && !it.inSpectrum }
        for (s in strong.filter { it.hit?.outgoing != null || it.hit?.refracted != null }.take(MAX_ANGLES)) {
            val hit = s.hit ?: continue
            val at = p.toScreen(hit.point)
            fun along(angle: Double, dp: Float) = at + Offset(cos(angle).toFloat(), -sin(angle).toFloat()) * dp.dp.toPx()
            val normal = hit.normal.angle
            // Separate strokes: a dash path effect came out solid on some GPUs.
            for (i in 0 until 8) drawLine(LabColours.Text, along(normal, i * 9f), along(normal, i * 9f + 5f), 1.dp.toPx())
            if (hit.refracted != null) {
                for (i in 0 until 8) drawLine(LabColours.Text, along(normal, -i * 9f), along(normal, -i * 9f - 5f), 1.dp.toPx())
            }
            // Light going straight through has nothing to measure.
            if (!withAngles || (hit.refracted != null && hit.incidenceAngle < 1e-3)) continue
            // The other angle worth reading: across the boundary if light gets through, else back from it.
            // Mixed light has no single angle of refraction.
            val other = when {
                hit.refracted == null -> Triple(hit.normal, hit.outgoing!!, hit.reflectionAngle!!)
                s.isMixed -> null
                else -> Triple(-hit.normal, hit.refracted!!, hit.refractionAngle!!)
            }
            for ((axis, ray, size) in listOfNotNull(Triple(hit.normal, -s.direction, hit.incidenceAngle), other)) {
                val normal = axis.angle
                val turn = atan2(axis cross ray, axis dot ray)
                val radius = 28.dp.toPx()
                drawArc(
                    LabColours.Text, -Angles.toDegrees(normal).toFloat(), -Angles.toDegrees(turn).toFloat(), useCenter = true,
                    topLeft = at - Offset(radius, radius), size = Size(radius * 2, radius * 2), alpha = 0.10f,
                )
                drawArc(
                    LabColours.Text,
                    startAngle = -Angles.toDegrees(normal).toFloat(),
                    sweepAngle = -Angles.toDegrees(turn).toFloat(),
                    useCenter = false,
                    topLeft = at - Offset(radius, radius),
                    size = Size(radius * 2, radius * 2),
                    style = Stroke(1.5.dp.toPx()),
                )
                // Keep the two labels apart when the angles are small.
                val side = if (turn < 0) -1 else 1
                drawLabel(degrees(size), along(normal + side * maxOf(abs(turn) / 2, 0.42), 56f), labels)
            }
        }
    }

    private fun DrawScope.drawReadings(light: TraceResult, frame: BenchFrame) {
        val labels = mutableListOf<Rect>()
        for (receiver in frame.bench.components.filterIsInstance<Receiver>()) {
            val power = light.received[receiver.id] ?: continue
            if (power < READABLE_WATTS) continue
            val f = receiver.pose.forward
            val back = frame.projection.toScreen(receiver.pose.toBench(Vec2(-Receiver.DEPTH, 0.0)))
            drawLabel(milliwatts(power), back + Offset((-f.x * 34).dp.toPx(), (f.y * 16).dp.toPx()), labels, moves = true)
        }
    }

    /** If it would cover one of the labels [before] it, it [moves] below them or is left out; zooming in makes room. */
    private fun DrawScope.drawLabel(label: String, centre: Offset, before: MutableList<Rect>, moves: Boolean = false) {
        val layout = text.measure(label, Readout.copy(color = LabColours.Text, fontSize = 13.sp, lineHeight = 16.sp))
        val size = Size(layout.size.width.toFloat(), layout.size.height.toFloat())
        var topLeft = centre - Offset(size.width / 2, size.height / 2)
        val pad = 3.dp.toPx()
        var area = Rect(topLeft, size).inflate(pad)
        while (true) {
            val covered = before.filter(area::overlaps).maxOfOrNull { it.bottom } ?: break
            if (!moves) return
            topLeft = Offset(topLeft.x, covered + pad)
            area = Rect(topLeft, size).inflate(pad)
        }
        before += area
        drawRoundRect(
            LabColours.Ground.copy(alpha = 0.75f), topLeft - Offset(pad, 0f),
            Size(size.width + 2 * pad, size.height), CornerRadius(pad),
        )
        drawText(layout, topLeft = topLeft)
    }

    private companion object {
        const val MAX_ANGLES = 6

        /** Degrees, length in dp and opacity, for marks every 90°, 30° and 10°. */
        val RING_MARKS = (0 until 360 step 10).groupBy { if (it % 90 == 0) 10 else if (it % 30 == 0) 7 else 4 }
            .map { (length, ticks) -> Triple(ticks, length, if (length == 10) 0.8f else 0.4f) }

        /** The fraction of its source's power from which a beam gets its angles drawn. */
        const val STRONG = 0.1

        /** Less than this would be shown as zero. */
        const val READABLE_WATTS = 5e-6
    }
}
