package com.spectralis.scenes

import com.spectralis.optics.Wavelength
import com.spectralis.waves.WaveSetup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Reads and writes the wave bench as versioned JSON, in SI units. */
object WaveCodec {
    const val VERSION = 1

    fun encode(waves: WaveSetup): String =
        Json.encodeToString(WavesDto(VERSION, waves.wavelength.metres, waves.count, waves.width, waves.spacing))

    /** @throws UnreadableSceneException if [text] is not a valid setup this version understands. */
    fun decode(text: String): WaveSetup = try {
        val dto = Json.decodeFromString<WavesDto>(text)
        if (dto.wavesVersion != VERSION) throw UnreadableSceneException("Unsupported version ${dto.wavesVersion}")
        WaveSetup(Wavelength(dto.vacuumWavelength), dto.slits, dto.slitWidth, dto.slitSpacing)
    } catch (e: IllegalArgumentException) { // includes SerializationException and failed validation
        throw UnreadableSceneException("Damaged wave setup", e)
    }
}

@Serializable
private data class WavesDto(
    val wavesVersion: Int, val vacuumWavelength: Double, val slits: Int, val slitWidth: Double, val slitSpacing: Double,
)
