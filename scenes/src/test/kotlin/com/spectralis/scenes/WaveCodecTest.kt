package com.spectralis.scenes

import com.spectralis.optics.Wavelength
import com.spectralis.waves.WaveSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WaveCodecTest {
    private val setup = WaveSetup(Wavelength.ofNanometres(600.0), 3, 1.5e-6, 4e-6)

    @Test fun `a setup survives saving exactly`() = assertEquals(setup, WaveCodec.decode(WaveCodec.encode(setup)))

    @Test fun `the first format stays readable`() = assertEquals(
        WaveSetup(Wavelength(6e-7), 2, 1e-6, 4e-6),
        WaveCodec.decode("""{"wavesVersion":1,"vacuumWavelength":6e-7,"slits":2,"slitWidth":1e-6,"slitSpacing":4e-6}"""),
    )

    @Test fun `bad data is refused`() {
        val good = WaveCodec.encode(setup)
        for (bad in listOf("", "{}", good.replace("\"slits\":3", "\"slits\":9"), good.replace("\"wavesVersion\":1", "\"wavesVersion\":2"))) {
            assertThrows(bad, UnreadableSceneException::class.java) { WaveCodec.decode(bad) }
        }
    }
}
