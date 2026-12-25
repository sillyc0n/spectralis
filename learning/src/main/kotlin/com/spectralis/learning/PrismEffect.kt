package com.spectralis.learning

import com.spectralis.optics.Bench
import com.spectralis.optics.Prism
import com.spectralis.optics.TraceResult
import com.spectralis.optics.Vec2
import com.spectralis.optics.WhiteLamp
import kotlin.math.abs
import kotlin.math.asin

/** What a prism does to white light, read from a trace. */
enum class PrismEffect {
    NoPrism,

    /** No light reaches the prism. */
    Missed,

    /** The colours leave in different directions. */
    Spreads,

    /** All colours leave side by side: reflected inside, they go out as they came in. Another angle may spread them. */
    StaysWhite,

    /** As [StaysWhite], but this material is so dense that light can't pass straight through two faces at any angle. */
    TooDense,
}

/** Null on a bench without white light. */
fun prismEffect(bench: Bench, light: TraceResult): PrismEffect? {
    val lamp = bench.components.firstNotNullOfOrNull { it as? WhiteLamp } ?: return null
    val prism = bench.components.firstNotNullOfOrNull { it as? Prism } ?: return PrismEffect.NoPrism
    val arriving = light.segments.filter { it.hit?.componentId == prism.id }.map { it.wavelength }.toSet()
    if (arriving.isEmpty()) return PrismEffect.Missed

    fun isInside(p: Vec2) = prism.pose.toLocal(p) in prism.housing
    val strong = STRONG * lamp.emission.first().power
    val leaving = light.segments
        .filter { it.power > strong && isInside(it.start - it.direction * BESIDE) && !isInside(it.start + it.direction * BESIDE) }
        .groupBy({ it.wavelength }, { it.direction.angle })
    val first = leaving.values.firstOrNull()?.sorted()
    val together = first == null || leaving.keys == arriving && leaving.values.all { angles ->
        angles.size == first.size && angles.sorted().zip(first).all { (a, b) -> abs(a - b) < SAME_DIRECTION }
    }
    if (!together) return PrismEffect.Spreads
    val passes = lamp.emission.any { 2 * asin(1 / prism.material.refractiveIndex(it.wavelength)) > prism.apexAngle }
    return if (passes) PrismEffect.StaysWhite else PrismEffect.TooDense
}

/** The share of a colour that a ray must carry to matter. Leaves out faint extra reflections. */
private const val STRONG = 0.25

/** Radians; about 0.2 degrees. */
private const val SAME_DIRECTION = 0.0035

/** Metres to either side of a face. */
private const val BESIDE = 1e-6
