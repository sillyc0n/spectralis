package com.spectralis.app.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Draws light that adds to whatever is under it. Spreads are in dp. */
interface LightPainter {
    fun beam(hue: Color, from: Offset, to: Offset, strength: Float)
    fun spectrum(hue: Color, from: Offset, to: Offset, alpha: Float)
    fun spot(hue: Color, centre: Offset, spread: Float, strength: Float)
}

/** One canvas command or more for each piece of light. Works everywhere, but slowly when there are many. */
class PlainLight(private val scope: DrawScope) : LightPainter {
    override fun beam(hue: Color, from: Offset, to: Offset, strength: Float) = scope.glowingLine(hue, from, to, strength)
    override fun spectrum(hue: Color, from: Offset, to: Offset, alpha: Float) = scope.spectrumLine(hue, from, to, alpha)
    override fun spot(hue: Color, centre: Offset, spread: Float, strength: Float) = scope.glowingSpot(hue, centre, spread.dp, strength)
}

/**
 * Collects any amount of light into triangles that shade smoothly between their corners, and draws them with
 * a single command. Preparing commands, not filling pixels, is what limits a phone running at 120 Hz.
 *
 * Needs Android 10: before that, a hardware canvas ignores drawVertices.
 */
class LightMesh : LightPainter {
    private var density = 1f
    private var positions = FloatArray(8_192)
    private var colours = IntArray(4_096)
    private var indices = ShortArray(16_384)
    private var vertexCount = 0
    private var indexCount = 0
    private var canvas: Canvas? = null
    private val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }

    fun draw(canvas: Canvas, density: Float, content: LightMesh.() -> Unit) {
        this.canvas = canvas
        this.density = density
        content()
        flush()
        this.canvas = null
    }

    override fun beam(hue: Color, from: Offset, to: Offset, strength: Float) = strip(from, to, BEAM) { hue.lit(it, strength) }

    override fun spectrum(hue: Color, from: Offset, to: Offset, alpha: Float) = strip(from, to, SPECTRUM) { hue.lit(it, 0.6f * alpha) }

    override fun spot(hue: Color, centre: Offset, spread: Float, strength: Float) {
        reserve(1 + (FALLOFF.size - 1) * SPOKES, (2 * FALLOFF.size - 3) * SPOKES * 3)
        val middle = vertexCount
        vertex(centre.x, centre.y, hue.lit(Shade(0f, 1f, 0f), strength))
        for (ring in 1 until FALLOFF.size) {
            val (t, a) = FALLOFF[ring]
            val colour = hue.lit(Shade(0f, a, 0f), strength)
            for (k in 0 until SPOKES) {
                val r = t * spread * density
                vertex(centre.x + r * COS[k], centre.y + r * SIN[k], colour)
            }
        }
        for (k in 0 until SPOKES) {
            val next = (k + 1) % SPOKES
            triangle(middle, middle + 1 + k, middle + 1 + next)
            for (ring in 1 until FALLOFF.size - 1) {
                val inner = middle + 1 + (ring - 1) * SPOKES
                val outer = inner + SPOKES
                triangle(inner + k, outer + k, outer + next)
                triangle(inner + k, outer + next, inner + next)
            }
        }
    }

    /** What a beam looks like [at] so many dp from its axis: how much of its hue, and how much white. */
    private class Shade(val at: Float, val hue: Float, val white: Float)

    private inline fun strip(from: Offset, to: Offset, profile: List<Shade>, colour: (Shade) -> Int) {
        val along = to - from
        val length = along.getDistance()
        if (length < 0.5f) return
        reserve(2 * profile.size, 6 * (profile.size - 1))
        val across = Offset(-along.y, along.x) / length * density
        val first = vertexCount
        for (shade in profile) {
            val side = across * shade.at
            val c = colour(shade)
            vertex(from.x + side.x, from.y + side.y, c)
            vertex(to.x + side.x, to.y + side.y, c)
        }
        for (i in 0 until profile.size - 1) {
            val v = first + 2 * i
            triangle(v, v + 1, v + 2)
            triangle(v + 1, v + 3, v + 2)
        }
    }

    /** Opaque, and dark where the light is weak: adding a dark colour adds little light. */
    private fun Color.lit(shade: Shade, strength: Float): Int {
        fun channel(v: Float) = ((v * shade.hue + shade.white) * strength * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)
    }

    private fun vertex(x: Float, y: Float, colour: Int) {
        positions[2 * vertexCount] = x
        positions[2 * vertexCount + 1] = y
        colours[vertexCount++] = colour
    }

    private fun triangle(a: Int, b: Int, c: Int) {
        indices[indexCount++] = a.toShort()
        indices[indexCount++] = b.toShort()
        indices[indexCount++] = c.toShort()
    }

    private fun reserve(vertices: Int, corners: Int) {
        if (vertexCount + vertices > MOST_VERTICES) flush()
        if (vertexCount + vertices > colours.size) {
            positions = positions.copyOf(positions.size * 2)
            colours = colours.copyOf(colours.size * 2)
        }
        if (indexCount + corners > indices.size) indices = indices.copyOf(indices.size * 2)
    }

    private fun flush() {
        if (indexCount > 0) {
            canvas?.drawVertices(
                Canvas.VertexMode.TRIANGLES, vertexCount * 2, positions, 0, null, 0, colours, 0, indices, 0, indexCount, paint,
            )
        }
        vertexCount = 0
        indexCount = 0
    }

    private companion object {
        /** Indices are 16 bits wide and signed on the way in. */
        const val MOST_VERTICES = 32_000
        const val SPOKES = 20
        val COS = FloatArray(SPOKES) { cos(2 * PI * it / SPOKES).toFloat() }
        val SIN = FloatArray(SPOKES) { sin(2 * PI * it / SPOKES).toFloat() }

        /** Mirrors a half profile, given from the axis outwards. */
        private fun profile(vararg half: Shade) = half.reversed().map { Shade(-it.at, it.hue, it.white) } + half

        private const val SPREAD = 16f
        private const val BLOOM = 0.42f

        /** A nearly white core, then the hue, then the bloom. The narrow steps between them soften the edges. */
        private val BEAM = profile(
            Shade(0.4f, 1f, 0.7f), Shade(0.9f, 1f, 0f), Shade(1.3f, 1f, 0f), Shade(1.9f, BLOOM, 0f),
            *FALLOFF.drop(1).map { (t, a) -> Shade(t * SPREAD, a * BLOOM, 0f) }.toTypedArray(),
        )
        private val SPECTRUM = profile(Shade(1.2f, 1f, 0f), Shade(1.9f, 0f, 0f))
    }
}
