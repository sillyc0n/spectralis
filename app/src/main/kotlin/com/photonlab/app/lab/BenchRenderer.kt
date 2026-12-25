package com.photonlab.app.lab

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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photonlab.app.ui.LabColours
import com.photonlab.app.ui.Readout
import com.photonlab.app.ui.degrees
import com.photonlab.app.ui.glowingLine
import com.photonlab.app.ui.glowingSpot
import com.photonlab.app.ui.milliwatts
import com.photonlab.app.ui.spectralColour
import com.photonlab.learning.Overlay
import com.photonlab.optics.Angles
import com.photonlab.optics.Bench
import com.photonlab.optics.HitKind
import com.photonlab.optics.OpticalComponent
import com.photonlab.optics.RaySegment
import com.photonlab.optics.Receiver
import com.photonlab.optics.TraceResult
import com.photonlab.optics.Vec2
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/** Everything needed to draw one frame. */
class BenchFrame(
    val bench: Bench,
    val selected: OpticalComponent?,
    val projection: Projection,
    /** What the engine calculated, or null while the light is off. */
    val light: TraceResult?,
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
    override fun DrawScope.draw(frame: BenchFrame) {
        val p = frame.projection
        val scale = p.pixelsPerMetre.toFloat()
        val parts = frame.bench.components
        drawSurface(frame)
        parts.forEach { drawPartShadow(it, p.toScreen(it.pose.position), scale) }
        // Light goes under the parts, so a beam's bloom stops at whatever the beam hits.
        frame.light?.let { drawBeams(it, p, frame.lightLevel) }
        for (part in parts) {
            drawPart(part, p.toScreen(part.pose.position), scale, frame.light?.let { arrivingAt(part, it) })
        }
        frame.light?.let { light ->
            drawSpots(light, p, frame.lightLevel)
            if (frame.overlay != Overlay.None) drawNormals(light, p, withAngles = frame.overlay == Overlay.Angles)
            drawReadings(light, frame)
        }
        frame.selected?.let { drawRing(it, p, frame.ringLevel) }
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
        for (tick in 0 until 360 step 10) {
            val major = tick % 90 == 0
            val length = (if (major) 10 else if (tick % 30 == 0) 7 else 4).dp.toPx()
            val outer = radius + 11.dp.toPx()
            drawLine(
                LabColours.Text, around(tick.toDouble(), outer), around(tick.toDouble(), outer - length),
                (if (major) 1.5 else 1.0).dp.toPx(), alpha = (if (major) 0.8f else 0.4f) * level,
            )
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

    /** The colour in a receiver's opening: that of the strongest beam entering it, dimmed to match. */
    private fun arrivingAt(part: OpticalComponent, light: TraceResult): Color? {
        val beam = light.segments.filter { it.hit?.kind == HitKind.Detected && it.hit?.componentId == part.id }
            .maxByOrNull { it.power } ?: return null
        return lerp(Color.Black, spectralColour(beam.wavelength), strength(beam, light.segments.maxOf { it.power }))
    }

    private fun DrawScope.drawBeams(light: TraceResult, p: Projection, level: Float) {
        val brightest = light.segments.maxOfOrNull { it.power } ?: return
        for (s in light.segments) {
            val seen = strength(s, brightest)
            if (seen < FAINTEST) continue
            glowingLine(spectralColour(s.wavelength), p.toScreen(s.start), p.toScreen(s.end), seen * level)
        }
    }

    /** Scattered light where each beam lands. */
    private fun DrawScope.drawSpots(light: TraceResult, p: Projection, level: Float) {
        val brightest = light.segments.maxOfOrNull { it.power } ?: return
        for (s in light.segments) {
            val hit = s.hit ?: continue
            val hue = spectralColour(s.wavelength)
            val at = p.toScreen(hit.point)
            val seen = strength(s, brightest) * level
            if (seen < FAINTEST) continue
            when (hit.kind) {
                HitKind.Reflected -> glowingSpot(hue, at, 14.dp, 0.55f * seen)
                // A polished surface scatters very little.
                HitKind.Refracted, HitKind.TotallyReflected -> glowingSpot(hue, at, 9.dp, 0.3f * seen)
                HitKind.Absorbed -> glowingSpot(hue, at, 20.dp, 0.75f * seen)
                HitKind.Detected -> glowingSpot(hue, at, 44.dp, 0.6f * seen)
            }
            if (hit.kind == HitKind.Absorbed || hit.kind == HitKind.Detected) glowingSpot(Color.White, at, 5.dp, 0.8f * seen)
        }
    }

    /** How brightly to draw a beam. Square root, so that ones a hundred times weaker can still be seen. */
    private fun strength(s: RaySegment, brightest: Double) = sqrt(s.power / brightest).toFloat()

    /**
     * The surface normal, and optionally the measured angles, where the first few strong beams meet a
     * mirror or a boundary. The faint reflections inside glass are left out, or they would bury the rest.
     */
    private fun DrawScope.drawNormals(light: TraceResult, p: Projection, withAngles: Boolean) {
        val labels = mutableListOf<Rect>()
        val brightest = light.segments.maxOfOrNull { it.power } ?: return
        val strong = light.segments.filter { it.power >= brightest * STRONG }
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
            val other = hit.refracted?.let { Triple(-hit.normal, it, hit.refractionAngle!!) }
                ?: Triple(hit.normal, hit.outgoing!!, hit.reflectionAngle!!)
            for ((axis, ray, size) in listOf(Triple(hit.normal, -s.direction, hit.incidenceAngle), other)) {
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
        for (receiver in frame.bench.components.filterIsInstance<Receiver>()) {
            val power = light.received[receiver.id] ?: continue
            if (power < READABLE_WATTS) continue
            val f = receiver.pose.forward
            val back = frame.projection.toScreen(receiver.pose.toBench(Vec2(-Receiver.DEPTH, 0.0)))
            drawLabel(milliwatts(power), back + Offset((-f.x * 34).dp.toPx(), (f.y * 16).dp.toPx()))
        }
    }

    /** Left out if it would cover one of the labels [before] it; zooming in makes room. */
    private fun DrawScope.drawLabel(label: String, centre: Offset, before: MutableList<Rect> = mutableListOf()) {
        val layout = text.measure(label, Readout.copy(color = LabColours.Text, fontSize = 13.sp, lineHeight = 16.sp))
        val size = Size(layout.size.width.toFloat(), layout.size.height.toFloat())
        val topLeft = centre - Offset(size.width / 2, size.height / 2)
        val pad = 3.dp.toPx()
        val area = Rect(topLeft, size).inflate(pad)
        if (before.any(area::overlaps)) return
        before += area
        drawRoundRect(
            LabColours.Ground.copy(alpha = 0.75f), topLeft - Offset(pad, 0f),
            Size(size.width + 2 * pad, size.height), CornerRadius(pad),
        )
        drawText(layout, topLeft = topLeft)
    }

    private companion object {
        const val MAX_ANGLES = 6

        /** Beams weaker than this aren't drawn: about 1/2500 of the brightest one's power. */
        const val FAINTEST = 0.02f

        /** The fraction of the brightest beam's power from which a beam gets its angles drawn. */
        const val STRONG = 0.1

        /** Less than this would be shown as zero. */
        const val READABLE_WATTS = 5e-6
    }
}
