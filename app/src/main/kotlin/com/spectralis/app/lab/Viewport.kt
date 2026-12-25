package com.spectralis.app.lab

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.spectralis.optics.Bench
import com.spectralis.optics.Vec2

/** What part of the bench is in view. Independent of screen size, so it survives rotation. */
data class Viewport(val centre: Vec2 = Vec2.Zero, val zoom: Double = 1.0) {
    companion object {
        const val MIN_ZOOM = 0.75
        const val MAX_ZOOM = 10.0
    }
}

/**
 * The only place bench metres (y up) and screen pixels (y down) meet.
 * At zoom 1 the whole bench fits with a small margin.
 */
class Projection(val viewport: Viewport, private val screen: Size, private val bench: Bench) {
    val pixelsPerMetre: Double =
        minOf(screen.width / bench.width, screen.height / bench.height).coerceAtLeast(1.0) * MARGIN * viewport.zoom

    fun toScreen(p: Vec2) = Offset(
        (screen.width / 2 + (p.x - viewport.centre.x) * pixelsPerMetre).toFloat(),
        (screen.height / 2 - (p.y - viewport.centre.y) * pixelsPerMetre).toFloat(),
    )

    fun toBench(o: Offset) = Vec2(
        viewport.centre.x + (o.x - screen.width / 2) / pixelsPerMetre,
        viewport.centre.y - (o.y - screen.height / 2) / pixelsPerMetre,
    )

    fun metres(pixels: Float): Double = pixels / pixelsPerMetre

    /** The view after a pan and a zoom that keeps the bench point under [focus] under the fingers. */
    fun transformed(focus: Offset, pan: Offset, zoomBy: Float): Viewport {
        val zoom = (viewport.zoom * zoomBy).coerceIn(Viewport.MIN_ZOOM, Viewport.MAX_ZOOM)
        val held = toBench(focus)
        val after = Projection(viewport.copy(zoom = zoom), screen, bench).toBench(focus + pan)
        return Viewport(bench.clamp(viewport.centre + (held - after)), zoom)
    }

    private companion object {
        const val MARGIN = 0.92
    }
}
