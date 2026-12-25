package com.photonlab.storage

import com.photonlab.optics.Bench
import com.photonlab.optics.LaserSource
import com.photonlab.optics.Obstacle
import com.photonlab.optics.PlaneMirror
import com.photonlab.optics.Pose
import com.photonlab.optics.Receiver
import com.photonlab.optics.Vec2
import com.photonlab.optics.Wavelength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SceneCodecTest {
    @Test fun `every component survives a round trip exactly`() {
        val bench = Bench(
            width = 0.9,
            height = 0.6,
            components = listOf(
                LaserSource("a", Pose(Vec2(-0.1, 1.0 / 3), 1.234567890123), Wavelength.ofNanometres(632.8), 0.005),
                PlaneMirror("b", Pose(Vec2(0.0, 0.0), 3.0), 0.05, 0.95),
                Receiver("c", Pose(Vec2(0.2, 0.1)), 0.02),
                Obstacle("d", Pose(Vec2(0.2, -0.1)), 0.03, 0.04),
            ),
        )
        assertEquals(bench, SceneCodec.decode(SceneCodec.encode(bench)))
    }

    /** A literal version 1 file. If this breaks, players' saved experiments break: add a migration. */
    @Test fun `version 1 files stay readable`() {
        val text = """{"schemaVersion":1,"width":0.6,"height":0.6,"components":[
            {"type":"laser","id":"laser-1","x":-0.2,"y":0.0,"rotation":0.0,"vacuumWavelength":5.89E-7,"power":0.001},
            {"type":"planeMirror","id":"mirror-1","x":0.1,"y":0.0,"rotation":2.0,"length":0.075,"reflectance":1.0},
            {"type":"receiver","id":"receiver-1","x":0.1,"y":0.2,"rotation":4.0,"aperture":0.025},
            {"type":"obstacle","id":"block-1","x":0.0,"y":0.1,"rotation":0.0,"width":0.05,"height":0.05}]}"""
        val bench = SceneCodec.decode(text)
        assertEquals(listOf("laser-1", "mirror-1", "receiver-1", "block-1"), bench.components.map { it.id })
        assertEquals(PlaneMirror("mirror-1", Pose(Vec2(0.1, 0.0), 2.0)), bench["mirror-1"])
    }

    @Test fun `bad scenes are reported, never guessed at`() {
        val bad = listOf(
            "",
            "not json",
            "[]",
            "{}",
            """{"schemaVersion":99,"width":1,"height":1,"components":[]}""",
            """{"schemaVersion":1,"width":-1,"height":1,"components":[]}""",
            """{"schemaVersion":1,"width":1,"height":1,"components":[{"type":"warpDrive","id":"x"}]}""",
        )
        for (text in bad) assertThrows(text, UnreadableSceneException::class.java) { SceneCodec.decode(text) }
    }
}
