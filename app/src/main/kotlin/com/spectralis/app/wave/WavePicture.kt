package com.spectralis.app.wave

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.spectralis.app.ui.spectralColour
import com.spectralis.optics.Wavelength
import com.spectralis.waves.WaveField
import com.spectralis.waves.WaveSetup
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Turns a calculated field into a moving picture. Crests are bright and everything else is dark, so a place where
 * waves cancel stays dark all the time. Weak waves are brightened (display only) to keep the pattern visible.
 */
class WavePicture {
    private val bitmap = createBitmap(WaveField.SIZE, WaveField.SIZE)
    private val pixels = IntArray(WaveField.SIZE * WaveField.SIZE)
    private val shades = IntArray(SHADES)
    private var shadesFor: Wavelength? = null
    val image: ImageBitmap = bitmap.asImageBitmap()

    /** [phase] is ωt in radians. */
    fun show(field: WaveField, phase: Double) {
        if (shadesFor != field.setup.wavelength) {
            val colour = spectralColour(field.setup.wavelength)
            for (i in shades.indices) shades[i] = colour.dimmed((i / (SHADES - 1f)).pow(0.7f)).toArgb()
            shadesFor = field.setup.wavelength
        }
        val c = cos(phase).toFloat() * GAIN * (SHADES - 1)
        val s = sin(phase).toFloat() * GAIN * (SHADES - 1)
        val re = field.re
        val im = field.im
        for (i in pixels.indices) pixels[i] = shades[(re[i] * c + im[i] * s).toInt().coerceIn(0, SHADES - 1)]
        bitmap.setPixels(pixels, 0, WaveField.SIZE, 0, 0, WaveField.SIZE, WaveField.SIZE)
    }

    private companion object {
        const val SHADES = 256
        const val GAIN = 1.3f
    }
}

private fun Color.dimmed(by: Float) = Color(red * by, green * by, blue * by)

/** Half the height of the part of the screen that is drawn. In the picture and on the screen, the same height is the same direction. */
val SCREEN_HALF: Double = WaveField.y(0) / WaveField.x(WaveField.SIZE - 1) * WaveSetup.SCREEN_DISTANCE

/** What the eye would see on the screen, one pixel wide and top first. */
fun screenStrip(setup: WaveSetup): ImageBitmap {
    val colour = spectralColour(setup.wavelength)
    // About the eye's own response, which makes faint light easier to see.
    val pixels = IntArray(STRIP) { colour.dimmed(setup.brightness(stripHeight(it)).toFloat().pow(1 / 2.2f)).toArgb() }
    return Bitmap.createBitmap(pixels, 1, STRIP, Bitmap.Config.ARGB_8888).asImageBitmap()
}

const val STRIP = 560
fun stripHeight(index: Int): Double = SCREEN_HALF * (1 - 2 * (index + 0.5) / STRIP)
