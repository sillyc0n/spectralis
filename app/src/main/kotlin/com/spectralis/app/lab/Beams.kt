package com.spectralis.app.lab

import androidx.compose.ui.graphics.Color
import com.spectralis.app.ui.mixedColour
import com.spectralis.optics.Hit
import com.spectralis.optics.HitKind
import com.spectralis.optics.TraceResult
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import kotlin.math.round
import kotlin.math.sqrt

/** One visible beam: all the wavelengths from one source that share the same straight path. */
class Beam(
    val start: Vec2,
    val end: Vec2,
    val direction: Vec2,
    val hit: Hit?,
    val colour: Color,
    /** Power, compared with what the source put into these wavelengths. */
    val fraction: Double,
    /** Holds several wavelengths, which have different angles of refraction. */
    val isMixed: Boolean,
    /** One of many neighbouring beams that together make a spectrum. */
    val inSpectrum: Boolean,
    /** One of several rays from the same lamp. */
    val isOneOfMany: Boolean,
) {
    /** How brightly to draw it. Square root, so that beams a hundred times weaker can still be seen. */
    val strength: Float get() = sqrt(fraction).toFloat()

    /**
     * Not worth drawing. A single colour of a spectrum is drawn more faintly, so it drops out sooner. Of many rays, the
     * few per cent that each face of a lens reflects would bury the ones that matter.
     */
    val isTooFaint: Boolean get() = fraction < if (isOneOfMany) 0.06 else if (inSpectrum) 1.0 / 200 else 1.0 / 2500
}

/** What a trace looks like. [fans] says how many rays each source of several has. Worked out once per trace, since a fade or a zoom redraws it many times. */
class Beams(light: TraceResult, fans: Map<String, Int> = emptyMap()) {
    val all: List<Beam>

    /** The mixed colour of the light entering each receiver, and how strong it is. */
    val arriving: Map<String, Pair<Color, Float>>

    init {
        val emitted = HashMap<Pair<String, Wavelength>, Double>()
        // The first segment of each wavelength from a source carries all its power, or all that one ray has.
        for (s in light.segments) emitted.putIfAbsent(s.sourceId to s.wavelength, s.power)
        val wavelengths = emitted.keys.groupingBy { it.first }.eachCount()

        all = light.segments.groupBy { Path(it.sourceId, it.start.key(), it.end.key()) }.values.map { together ->
            val s = together.first()
            val mix = together.groupBy { it.wavelength }.mapValues { (_, same) -> same.sumOf { it.power } }
            Beam(
                s.start, s.end, s.direction, s.hit, mixedColour(mix),
                mix.values.sum() / mix.keys.sumOf { emitted.getValue(s.sourceId to it) },
                isMixed = mix.size > 1,
                inSpectrum = mix.size < wavelengths.getValue(s.sourceId),
                isOneOfMany = s.sourceId in fans,
            )
        }

        val brightest = emitted.entries.groupBy({ it.key.first }, { it.value })
            .maxOfOrNull { (source, powers) -> powers.sum() * (fans[source] ?: 1) } ?: 1.0
        arriving = light.segments.filter { it.hit?.kind == HitKind.Detected }.groupBy { it.hit!!.componentId }.mapValues { (_, s) ->
            val mix = s.groupBy { it.wavelength }.mapValues { (_, same) -> same.sumOf { it.power } }
            mixedColour(mix) to sqrt(mix.values.sum() / brightest).toFloat().coerceAtMost(1f)
        }
    }

    /** Equal to a tenth of a micrometre, far finer than the screen shows. */
    private data class Path(val source: String, val start: Pair<Double, Double>, val end: Pair<Double, Double>)

    private fun Vec2.key() = round(x * 1e7) to round(y * 1e7)
}
