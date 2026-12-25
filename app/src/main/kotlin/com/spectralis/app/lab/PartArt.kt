package com.spectralis.app.lab

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.spectralis.app.ui.spectralColour
import com.spectralis.optics.Angles
import com.spectralis.optics.LaserSource
import com.spectralis.optics.Material
import com.spectralis.optics.Obstacle
import com.spectralis.optics.OpticalComponent
import com.spectralis.optics.PlaneMirror
import com.spectralis.optics.PointLamp
import com.spectralis.optics.Polygon
import com.spectralis.optics.RayBox
import com.spectralis.optics.Receiver
import com.spectralis.optics.TransparentComponent
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import com.spectralis.optics.WhiteLamp

/** The room light comes from the upper left of the screen, whichever way a part is turned. */
private val ROOM_LIGHT = Vec2(-0.6, 0.8)

/** Each outline is exactly the part's housing, so what you see is what blocks light. */
fun DrawScope.drawPart(part: OpticalComponent, origin: Offset, pixelsPerMetre: Float, arriving: Color? = null) =
    withTransform({
        translate(origin.x, origin.y)
        rotate(-Angles.toDegrees(part.pose.rotation).toFloat(), Offset.Zero)
    }) {
        // Inside here x points the way the part faces and y points down the screen, both in pixels.
        val art = PartArt(this, pixelsPerMetre, ROOM_LIGHT.rotated(-part.pose.rotation))
        when (part) {
            is LaserSource -> art.laser(spectralColour(part.wavelength))
            is WhiteLamp -> art.lamp()
            is RayBox -> art.rayBox(part, spectralColour(part.wavelength))
            is PointLamp -> art.pointLamp(spectralColour(part.wavelength))
            is PlaneMirror -> art.mirror(part.length.toFloat())
            is Receiver -> art.receiver(part.aperture.toFloat(), arriving)
            is Obstacle -> art.block(part.width.toFloat(), part.height.toFloat())
            is TransparentComponent -> art.clear(part)
        }
    }

/** Soft and slightly below the part. Drawn for every part before any light, so it never dims a beam. */
fun DrawScope.drawPartShadow(part: OpticalComponent, origin: Offset, pixelsPerMetre: Float) {
    val cast = origin + Offset(2.dp.toPx(), 5.dp.toPx())
    withTransform({
        translate(cast.x, cast.y)
        rotate(-Angles.toDegrees(part.pose.rotation).toFloat(), Offset.Zero)
    }) {
        if (part is TransparentComponent) {
            // Clear parts cast a faint shadow, in their own shape.
            val outline = part.housing.path(pixelsPerMetre)
            for (grow in 1..3) drawPath(outline, Color.Black, alpha = 0.06f, style = Stroke(grow * 4.dp.toPx()))
            drawPath(outline, Color.Black, alpha = 0.12f)
            return@withTransform
        }
        val corners = part.housing.vertices
        val topLeft = Offset(corners.minOf { it.x }.toFloat(), corners.minOf { it.y }.toFloat()) * pixelsPerMetre
        val bottomRight = Offset(corners.maxOf { it.x }.toFloat(), corners.maxOf { it.y }.toFloat()) * pixelsPerMetre
        for (grow in 1..6) {
            val g = grow * 1.5.dp.toPx()
            drawRoundRect(
                Color.Black, topLeft - Offset(g, g),
                Size(bottomRight.x - topLeft.x + 2 * g, bottomRight.y - topLeft.y + 2 * g),
                CornerRadius(g), alpha = 0.10f,
            )
        }
    }
}

private fun Polygon.path(pixelsPerMetre: Float) = Path().apply {
    vertices.forEachIndexed { i, v ->
        val (x, y) = Offset(v.x.toFloat(), -v.y.toFloat()) * pixelsPerMetre
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private val Material.tint: Color
    get() = when (this) {
        Material.Water -> Color(0xFF6FB4DC)
        Material.Acrylic -> Color(0xFFC9D6DC)
        Material.Glass -> Color(0xFFA5DCC8)
        Material.Flint -> Color(0xFFE0D3A4)
        Material.Diamond -> Color(0xFFEAF2FF)
    }

private class PartArt(private val scope: DrawScope, private val scale: Float, private val light: Vec2) {
    /** A rounded box from [left] to [right] metres along x and [half] metres either side of the axis. */
    private fun box(left: Float, right: Float, half: Float, brush: Brush, corner: Float = 0.002f) = scope.drawRoundRect(
        brush, Offset(left, -half) * scale, Size((right - left) * scale, 2 * half * scale), CornerRadius(corner * scale),
    )

    /** A flat machined face: brighter towards the room light, with a lit rim. */
    private fun metal(left: Float, right: Float, half: Float, base: Color, corner: Float = 0.002f) {
        val centre = Offset((left + right) / 2, 0f) * scale
        val reach = maxOf(right - left, 2 * half) / 2 * scale
        val towards = Offset(light.x.toFloat(), -light.y.toFloat()) * reach
        fun shade(bright: Color, dark: Color) = Brush.linearGradient(listOf(bright, dark), centre + towards, centre - towards)
        box(left, right, half, shade(lerp(base, Color.White, 0.16f), lerp(base, Color.Black, 0.30f)), corner)
        val rim = 1.dp.value * scope.density
        scope.drawRoundRect(
            shade(Color.White.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.35f)),
            Offset(left * scale + rim / 2, -half * scale + rim / 2),
            Size((right - left) * scale - rim, 2 * half * scale - rim),
            CornerRadius(corner * scale), style = Stroke(rim),
        )
    }

    private fun lineAcross(x: Float, half: Float, colour: Color, width: Float) =
        scope.drawLine(colour, Offset(x, -half) * scale, Offset(x, half) * scale, width)

    fun laser(hue: Color) {
        // A cylinder on its side: the highlight runs along it and shifts towards the room light.
        val shine = (0.5f - 0.28f * light.y.toFloat()).coerceIn(0.2f, 0.8f)
        box(
            -0.090f, 0f, 0.016f,
            Brush.verticalGradient(
                0f to Color(0xFF2A3231), shine to Color(0xFFB4C0BC), 1f to Color(0xFF1E2524),
                startY = -0.016f * scale, endY = 0.016f * scale,
            ),
            corner = 0.003f,
        )
        // Cooling grooves, then a collar in the colour the laser emits.
        for (i in 0..4) lineAcross(-0.080f + i * 0.005f, 0.0145f, Color.Black.copy(alpha = 0.45f), 0.0016f * scale)
        box(-0.017f, -0.012f, 0.016f, Brush.verticalGradient(
            0f to lerp(hue, Color.Black, 0.6f), shine to hue, 1f to lerp(hue, Color.Black, 0.7f),
            startY = -0.016f * scale, endY = 0.016f * scale,
        ), corner = 0f)
        box(-0.005f, 0f, 0.006f, Brush.verticalGradient(listOf(Color(0xFF070909), Color(0xFF070909))), corner = 0.001f)
    }

    /** The laser's body, with a band of the spectrum in place of its single-colour collar. */
    fun lamp() {
        laser(Color.White)
        val bands = 6
        for (i in 0 until bands) {
            val x = -0.036f + i * 0.0025f
            val hue = spectralColour(Wavelength.ofNanometres(690.0 - 50.0 * i))
            box(x, x + 0.0026f, 0.016f, Brush.verticalGradient(
                listOf(lerp(hue, Color.Black, 0.6f), hue, lerp(hue, Color.Black, 0.7f)),
                startY = -0.016f * scale, endY = 0.016f * scale,
            ), corner = 0f)
        }
    }

    /** A flat box with a narrow slot for each ray. */
    fun rayBox(part: RayBox, hue: Color) {
        val half = part.housing.vertices.maxOf { it.y }.toFloat()
        metal(-RayBox.DEPTH.toFloat(), 0f, half, Color(0xFF4C5855), corner = 0.003f)
        lineAcross(-0.012f, half, lerp(hue, Color.Black, 0.35f), 0.003f * scale)
        for (ray in part.rays) {
            val y = -ray.start.y.toFloat()
            scope.drawLine(Color(0xFF070909), Offset(-0.006f, y) * scale, Offset(0f, y) * scale, 0.003f * scale)
        }
    }

    /** A small bulb in a holder, with its glowing point where the light starts. */
    fun pointLamp(hue: Color) {
        metal(-PointLamp.DEPTH.toFloat(), -0.007f, 0.010f, Color(0xFF4C5855), corner = 0.003f)
        scope.drawCircle(hue, 0.007f * scale, Offset.Zero, alpha = 0.35f)
        scope.drawCircle(lerp(hue, Color.White, 0.6f), 0.0035f * scale, Offset.Zero)
    }

    fun mirror(length: Float) {
        val back = -PlaneMirror.THICKNESS.toFloat()
        metal(back, 0f, length / 2, Color(0xFF3E4846), corner = 0.001f)
        box(
            back * 0.45f, 0f, length / 2,
            Brush.verticalGradient(
                0f to Color(0xFF9FB6BC), 0.3f to Color(0xFFF2FAFB), 0.5f to Color(0xFFB5CBD0),
                0.72f to Color(0xFFEAF5F7), 1f to Color(0xFF8FA6AC),
                startY = -length / 2 * scale, endY = length / 2 * scale,
            ),
            corner = 0.0005f,
        )
    }

    fun receiver(aperture: Float, arriving: Color?) {
        metal(-Receiver.DEPTH.toFloat(), 0f, aperture / 2 + Receiver.RIM.toFloat(), Color(0xFF4C5855), corner = 0.003f)
        // The recess glows from its opening inwards when light arrives.
        val dark = Color(0xFF070909)
        box(
            -0.014f, 0f, aperture / 2,
            Brush.horizontalGradient(
                listOf(arriving?.let { lerp(it, dark, 0.65f) } ?: dark, arriving ?: dark),
                startX = -0.014f * scale, endX = 0f,
            ),
            corner = 0.001f,
        )
    }

    /** Thin enough to see beams through; edges facing the room light shine, as polished ones do. */
    fun clear(part: TransparentComponent) {
        val outline = part.housing.path(scale)
        val tint = part.material.tint
        val reach = part.housing.vertices.maxOf { it.length }.toFloat() * scale
        val towards = Offset(light.x.toFloat(), -light.y.toFloat()) * reach
        scope.drawPath(outline, Brush.linearGradient(listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.10f)), towards, -towards))
        scope.drawPath(
            outline, Brush.linearGradient(listOf(lerp(tint, Color.White, 0.6f).copy(alpha = 0.9f), tint.copy(alpha = 0.35f)), towards, -towards),
            style = Stroke(1.5f * scope.density),
        )
    }

    /** Matte black, as a beam block should be. */
    fun block(width: Float, height: Float) {
        metal(-width / 2, width / 2, height / 2, Color(0xFF3A4341))
        val inset = minOf(width, height) * 0.14f
        metal(-width / 2 + inset, width / 2 - inset, height / 2 - inset, Color(0xFF232A28), corner = 0.001f)
    }
}
