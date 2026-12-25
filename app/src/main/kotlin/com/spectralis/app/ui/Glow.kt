package com.spectralis.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.exp

/**
 * Bell-shaped falloff from the middle (1) to the edge (0). Keep this short: a gradient of more than about
 * eight steps can't be computed directly by the GPU, which then needs a texture for it.
 */
internal val FALLOFF = List(5) { i ->
    val t = i / 4f
    t to (exp(-4.5f * t * t) - exp(-4.5f)) / (1 - exp(-4.5f))
}

/** Light seen edge-on: a soft bloom around a nearly white core. Decoration only; it carries no data. */
fun DrawScope.glowingLine(hue: Color, from: Offset, to: Offset, strength: Float, spread: Dp = 16.dp) {
    val along = to - from
    val length = along.getDistance()
    if (length < 0.5f) return
    if (strength < 0.12f) {
        // A bloom this faint can't be seen, and glass makes many faint beams.
        drawLine(hue, from, to, 1.5.dp.toPx(), alpha = strength * 1.5f, blendMode = BlendMode.Plus)
        return
    }
    val radius = spread.toPx()
    val across = Offset(-along.y, along.x) / length * radius
    val stops = FALLOFF.reversed().map { (t, a) -> (1 - t) / 2 to hue.copy(alpha = a * 0.42f * strength) } +
        FALLOFF.drop(1).map { (t, a) -> (1 + t) / 2 to hue.copy(alpha = a * 0.42f * strength) }
    val bloom = Brush.linearGradient(*stops.toTypedArray(), start = from - across, end = from + across)
    drawLine(bloom, from, to, radius * 2, blendMode = BlendMode.Plus)
    drawLine(hue, from, to, 3.dp.toPx(), alpha = strength, blendMode = BlendMode.Plus)
    drawLine(lerp(hue, Color.White, 0.7f), from, to, 1.3.dp.toPx(), alpha = strength)
}

/**
 * One of many neighbouring beams in a spectrum. No white core, which would hide the colour; where beams
 * overlap they add up, so a spectrum that hasn't spread yet still looks white. That is also why [alpha]
 * must fall faster than a single beam's: many faint ones would otherwise add up to a bright one.
 */
fun DrawScope.spectrumLine(hue: Color, from: Offset, to: Offset, alpha: Float) {
    if (alpha > 0.2f) drawLine(hue, from, to, 9.dp.toPx(), alpha = 0.06f * alpha, blendMode = BlendMode.Plus)
    drawLine(hue, from, to, 3.dp.toPx(), alpha = 0.6f * alpha, blendMode = BlendMode.Plus)
}

/** A round bloom, for where light leaves or lands. */
fun DrawScope.glowingSpot(hue: Color, centre: Offset, spread: Dp, strength: Float) {
    val stops = FALLOFF.map { (t, a) -> t to hue.copy(alpha = a * strength) }
    val radius = spread.toPx()
    drawCircle(
        Brush.radialGradient(*stops.toTypedArray(), center = centre, radius = radius),
        radius, centre, blendMode = BlendMode.Plus,
    )
}
